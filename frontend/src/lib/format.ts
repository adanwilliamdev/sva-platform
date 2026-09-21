import type { ApplicationStatus, InterviewStatus } from '@/types';

/** Lê um campo que pode vir como lista JSON (`["a","b"]`) ou CSV/texto livre. */
export function parseList(value: string | null | undefined): string[] {
  if (!value) return [];
  try {
    const parsed: unknown = JSON.parse(value);
    if (Array.isArray(parsed)) return parsed.map(String).filter(Boolean);
    if (typeof parsed === 'string') return parsed ? [parsed] : [];
    return [];
  } catch {
    return value
      .split(',')
      .map((item) => item.trim())
      .filter(Boolean);
  }
}

/** "Python, SQL" → '["Python","SQL"]' (formato que a API espera em skills/requisitos). */
export function toJsonList(value: string): string | undefined {
  const items = value
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
  return items.length ? JSON.stringify(items) : undefined;
}

/** Um item por linha → '["a","b"]' (formato que a API espera em requisitos). */
export function linesToJsonList(value: string): string | undefined {
  const items = value
    .split('\n')
    .map((item) => item.trim())
    .filter(Boolean);
  return items.length ? JSON.stringify(items) : undefined;
}

export function formatDate(value: string): string {
  return new Date(value).toLocaleDateString('pt-BR');
}

export function formatDateTime(value: string): string {
  return new Date(value).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' });
}

export function formatTime(value: string): string {
  return new Date(value).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });
}

export const APPLICATION_STATUS_LABEL: Record<ApplicationStatus, string> = {
  pending: 'Pendente',
  reviewed: 'Em análise',
  accepted: 'Aprovado',
  rejected: 'Rejeitado',
};

export const INTERVIEW_STATUS_LABEL: Record<InterviewStatus, string> = {
  scheduled: 'Agendada',
  completed: 'Realizada',
  cancelled: 'Cancelada',
};

export type Tone = 'success' | 'warning' | 'danger' | 'info' | 'muted';

export const APPLICATION_STATUS_TONE: Record<ApplicationStatus, Tone> = {
  pending: 'warning',
  reviewed: 'info',
  accepted: 'success',
  rejected: 'danger',
};

export const INTERVIEW_STATUS_TONE: Record<InterviewStatus, Tone> = {
  scheduled: 'info',
  completed: 'success',
  cancelled: 'danger',
};

/** Faixa de cor do score de compatibilidade (0–100). */
export function scoreTone(score: number | null | undefined): Tone {
  const value = score ?? 0;
  if (value >= 70) return 'success';
  if (value >= 40) return 'warning';
  return 'danger';
}
