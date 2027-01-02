package sva.service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import sva.Config;

/** Notificações por e-mail (assíncronas). Sem SMTP_HOST, apenas registra no log. */
public final class Notifier {
    private static final Logger LOG = Logger.getLogger(Notifier.class.getName());
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Map<String, String> STATUS_LABELS = Map.of(
            "pending", "pendente", "reviewed", "em análise", "accepted", "aprovada", "rejected", "rejeitada");

    private final Config cfg;
    private final Smtp smtp;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public Notifier(Config cfg) {
        this.cfg = cfg;
        this.smtp = cfg.smtp().enabled() ? new Smtp(cfg.smtp()) : null;
    }

    public boolean sendNow(String to, String subject, String body) {
        if (!cfg.notificationsEnabled()) {
            return false;
        }
        return deliver(to, subject, body);
    }

    /** E-mails da conta (confirmação, senha) saem mesmo com as notificações desligadas. */
    private boolean deliver(String to, String subject, String body) {
        if (to == null || to.isBlank()) {
            return false;
        }
        if (smtp == null) {
            LOG.info("📧 [notificação simulada] Para: " + to + " | Assunto: " + subject + "\n" + body + "\n");
            return true;
        }
        try {
            smtp.send(to, subject, body);
            return true;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Falha ao enviar e-mail para " + to, e);
            return false;
        }
    }

    private void async(String to, String subject, String body) {
        executor.submit(() -> sendNow(to, subject, body));
    }

    public void passwordReset(String email, String link) {
        account(email, "Redefinição de senha", "Para criar uma nova senha, acesse (vale por 1 hora):\n" + link
                + "\n\nSe você não pediu, ignore este e-mail.");
    }

    public void emailVerification(String email, String link) {
        account(email, "Confirme seu e-mail", "Para ativar sua conta, acesse (vale por 24 horas):\n" + link
                + "\n\nSe você não se cadastrou, ignore este e-mail.");
    }

    private void account(String email, String subject, String body) {
        if (smtp == null && cfg.production()) { // nunca gravar links secretos no log de produção
            LOG.warning("E-mails de conta indisponíveis: configure SMTP_HOST.");
            return;
        }
        executor.submit(() -> deliver(email, subject, body));
    }

    public void newApplication(String recruiterEmail, String candidateName, String jobTitle, double score) {
        async(recruiterEmail, "Nova candidatura para " + jobTitle,
                "Olá!\n\n" + candidateName + " se candidatou para a vaga \"" + jobTitle + "\".\n"
                        + "Score de compatibilidade: " + Math.round(score) + "%.\n\n"
                        + "Acesse a plataforma para revisar o currículo.");
    }

    public void statusChanged(String candidateEmail, String jobTitle, String status) {
        async(candidateEmail, "Atualização da sua candidatura - " + jobTitle,
                "Olá!\n\nO status da sua candidatura para \"" + jobTitle + "\" mudou para: "
                        + STATUS_LABELS.getOrDefault(status, status) + ".\n\nAcesse a plataforma para mais detalhes.");
    }

    public void interviewScheduled(String candidateEmail, String jobTitle, Instant when, String location) {
        String date = WHEN.format(when.atZone(ZoneId.of(cfg.notificationTz())));
        async(candidateEmail, "Entrevista agendada - " + jobTitle,
                "Olá!\n\nSua entrevista para a vaga \"" + jobTitle + "\" foi agendada para " + date + ".\n"
                        + "Local/Link: " + (location == null || location.isEmpty()
                        ? "a definir (verifique a plataforma)" : location) + "\n\nBoa sorte!");
    }
}
