package com.sva.service;

import com.sva.config.SvaProperties;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Notificações por e-mail (nova candidatura, mudança de status, entrevista agendada).
 *
 * <p>Sem {@code SMTP_HOST} os e-mails são apenas logados, então o projeto roda 100% local. Os
 * eventos são tratados de forma assíncrona e depois que a transação do fluxo principal terminou;
 * falhas de envio nunca derrubam a requisição.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final DateTimeFormatter INTERVIEW_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Map<String, String> STATUS_LABELS = Map.of(
            "pending", "pendente",
            "reviewed", "em análise",
            "accepted", "aprovada",
            "rejected", "rejeitada");

    public record NewApplicationEvent(String recruiterEmail, String candidateName, String jobTitle, double score) {
    }

    public record ApplicationStatusChangedEvent(String candidateEmail, String jobTitle, String status) {
    }

    public record InterviewScheduledEvent(String candidateEmail, String jobTitle, Instant scheduledAt, String location) {
    }

    private final SvaProperties props;
    private final JavaMailSenderImpl mailSender;

    public NotificationService(SvaProperties props) {
        this.props = props;
        this.mailSender = props.smtp().enabled() ? buildSender(props.smtp()) : null;
    }

    private static JavaMailSenderImpl buildSender(SvaProperties.Smtp smtp) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(smtp.host());
        sender.setPort(smtp.port());
        sender.setDefaultEncoding("UTF-8");
        Properties mail = sender.getJavaMailProperties();
        if (smtp.user() != null && !smtp.user().isBlank()) {
            sender.setUsername(smtp.user());
            sender.setPassword(smtp.password());
            mail.put("mail.smtp.auth", "true");
        }
        if (smtp.port() == 465) {
            mail.put("mail.smtp.ssl.enable", "true");
        } else {
            mail.put("mail.smtp.starttls.enable", "true");
        }
        mail.put("mail.smtp.connectiontimeout", "15000");
        mail.put("mail.smtp.timeout", "15000");
        mail.put("mail.smtp.writetimeout", "15000");
        return sender;
    }

    /** Envia (ou apenas loga, sem SMTP). Devolve {@code true} se enviou/simulou. */
    public boolean sendEmail(String to, String subject, String body) {
        if (!props.notificationsEnabled()) {
            return false;
        }
        if (mailSender == null) {
            log.info("📧 [notificação simulada] Para: {} | Assunto: {}\n{}\n", to, subject, body);
            return true;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(props.smtp().from());
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            return true;
        } catch (RuntimeException e) {
            log.error("⚠️ Falha ao enviar e-mail para {}", to, e);
            return false;
        }
    }

    @Async
    @EventListener
    public void onNewApplication(NewApplicationEvent e) {
        sendEmail(e.recruiterEmail(), "Nova candidatura para " + e.jobTitle(),
                "Olá!\n\n" + e.candidateName() + " se candidatou para a vaga \"" + e.jobTitle() + "\".\n"
                        + "Score de compatibilidade: " + formatScore(e.score()) + "%.\n\n"
                        + "Acesse a plataforma para revisar o currículo.");
    }

    @Async
    @EventListener
    public void onStatusChanged(ApplicationStatusChangedEvent e) {
        sendEmail(e.candidateEmail(), "Atualização da sua candidatura - " + e.jobTitle(),
                "Olá!\n\nO status da sua candidatura para \"" + e.jobTitle() + "\" mudou para: "
                        + STATUS_LABELS.getOrDefault(e.status(), e.status())
                        + ".\n\nAcesse a plataforma para mais detalhes.");
    }

    @Async
    @EventListener
    public void onInterviewScheduled(InterviewScheduledEvent e) {
        String when = formatInterviewDate(e.scheduledAt(), props.notificationTimezone());
        sendEmail(e.candidateEmail(), "Entrevista agendada - " + e.jobTitle(),
                "Olá!\n\nSua entrevista para a vaga \"" + e.jobTitle() + "\" foi agendada para " + when + ".\n"
                        + "Local/Link: " + (e.location() == null || e.location().isEmpty()
                        ? "a definir (verifique a plataforma)" : e.location())
                        + "\n\nBoa sorte!");
    }

    /** Formata a data no fuso configurado (padrão America/Sao_Paulo): 01/09/2026 14:00. */
    public static String formatInterviewDate(Instant value, String timezone) {
        return INTERVIEW_DATE.format(value.atZone(ZoneId.of(timezone)));
    }

    /** {@code 79.05 → "79"}: sem casas decimais e arredondando metade para o par (como o {@code :.0f} do Python). */
    static String formatScore(double score) {
        return new BigDecimal(score).setScale(0, RoundingMode.HALF_EVEN).toPlainString();
    }
}
