import nodemailer, { type Transporter } from 'nodemailer';
import { config } from '../config.js';

/**
 * Notificações por e-mail (nova candidatura, mudança de status, entrevista agendada).
 * Sem SMTP_HOST os e-mails são apenas logados no console, então o projeto roda 100% local
 * sem servidor de e-mail; para produção basta preencher as variáveis SMTP_*.
 * Falhas de envio nunca derrubam o fluxo principal da API.
 */

let transporter: Transporter | null = null;

function getTransporter(): Transporter {
  transporter ??= nodemailer.createTransport({
    host: config.smtp.host,
    port: config.smtp.port,
    secure: config.smtp.port === 465,
    requireTLS: config.smtp.port !== 465,
    auth: config.smtp.user && config.smtp.password ? { user: config.smtp.user, pass: config.smtp.password } : undefined,
  });
  return transporter;
}

async function send(to: string, subject: string, body: string): Promise<boolean> {
  if (!config.notificationsEnabled) return false;

  if (!config.smtp.host) {
    console.log(`📧 [notificação simulada] Para: ${to} | Assunto: ${subject}\n${body}\n`);
    return true;
  }

  try {
    await getTransporter().sendMail({ from: config.smtp.from, to, subject, text: body });
    return true;
  } catch (err) {
    console.error(`⚠️ Falha ao enviar e-mail para ${to}:`, err);
    return false;
  }
}

export function notifyNewApplication(recruiterEmail: string, candidateName: string, jobTitle: string, score: number) {
  return send(
    recruiterEmail,
    `Nova candidatura para ${jobTitle}`,
    `Olá!\n\n${candidateName} se candidatou para a vaga "${jobTitle}".\n` +
      `Score de compatibilidade: ${score.toFixed(0)}%.\n\n` +
      `Acesse a plataforma para revisar o currículo.`,
  );
}

const STATUS_LABELS: Record<string, string> = {
  pending: 'pendente',
  reviewed: 'em análise',
  accepted: 'aprovada',
  rejected: 'rejeitada',
};

export function notifyApplicationStatusChange(candidateEmail: string, jobTitle: string, status: string) {
  return send(
    candidateEmail,
    `Atualização da sua candidatura - ${jobTitle}`,
    `Olá!\n\nO status da sua candidatura para "${jobTitle}" mudou para: ${STATUS_LABELS[status] ?? status}.\n\n` +
      `Acesse a plataforma para mais detalhes.`,
  );
}

/** Formata a data no fuso configurado (padrão America/Sao_Paulo): 01/09/2026 14:00 */
export function formatInterviewDate(date: Date): string {
  const parts = new Intl.DateTimeFormat('pt-BR', {
    timeZone: config.notificationTimezone,
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).formatToParts(date);
  const get = (type: string) => parts.find((p) => p.type === type)?.value ?? '';
  return `${get('day')}/${get('month')}/${get('year')} ${get('hour')}:${get('minute')}`;
}

export function notifyInterviewScheduled(
  candidateEmail: string,
  jobTitle: string,
  scheduledAt: Date,
  location?: string | null,
) {
  return send(
    candidateEmail,
    `Entrevista agendada - ${jobTitle}`,
    `Olá!\n\nSua entrevista para a vaga "${jobTitle}" foi agendada para ${formatInterviewDate(scheduledAt)}.\n` +
      `Local/Link: ${location || 'a definir (verifique a plataforma)'}\n\nBoa sorte!`,
  );
}
