import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, Pipe, PipeTransform, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { errorMessage } from './session/error-message';
import { SessionService } from './session/session.service';

export interface Job {
  id: number;
  title: string;
  company: string;
  description: string;
  requirements: string[];
  skills: string[];
  location: string | null;
  salaryRange: string | null;
  active: boolean;
  createdAt: string;
}

export interface Match {
  score: number;
  feedback: string;
  total: number;
  matched: string[];
  missing: string[];
}

export interface Interview {
  id: number;
  applicationId: number;
  jobTitle: string;
  candidateName: string;
  scheduledAt: string;
  location: string | null;
  status: string;
}

export interface Resume {
  id: number;
  title: string;
  skills: string[];
  experience: string[];
  education: string[];
  text: string | null;
  fileName: string | null;
  createdAt: string;
  owner: string | null;
}

export const LABELS: Record<string, string> = {
  '': 'Todas',
  pending: 'Pendente',
  reviewed: 'Em análise',
  interview: 'Entrevista',
  accepted: 'Aprovada',
  rejected: 'Recusada',
  scheduled: 'Agendada',
  completed: 'Realizada',
  cancelled: 'Cancelada',
};

export const STATUS_BADGE: Record<string, string> = {
  pending: 'b-warning',
  reviewed: 'b-info',
  interview: 'b-interview',
  accepted: 'b-success',
  rejected: 'b-danger',
  scheduled: 'b-interview',
  completed: 'b-success',
  cancelled: 'b-muted',
};

export function scoreLevel(score: number): 'high' | 'mid' | 'low' {
  return score >= 70 ? 'high' : score >= 40 ? 'mid' : 'low';
}

/** Chamadas à API com os avisos de sucesso e erro. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly session = inject(SessionService);

  readonly notice = signal<{ type: 'ok' | 'error'; text: string } | null>(null);

  async get<T>(url: string, params: Record<string, string | number> = {}): Promise<T | null> {
    try {
      return await firstValueFrom(this.http.get<T>(url, { params }));
    } catch (e) {
      this.fail(e);
      return null;
    }
  }

  /** Devolve a resposta, ou null se falhou (o aviso já foi mostrado). */
  async post<T = { message?: string }>(url: string, body: unknown = {}): Promise<T | null> {
    this.notice.set(null);
    try {
      await this.session.ensureLoaded();
      const result = await firstValueFrom(this.http.post<T>(url, body));
      const message = (result as { message?: string }).message;
      if (message) {
        this.notice.set({ type: 'ok', text: message });
      }
      return result;
    } catch (e) {
      this.fail(e);
      // um 403 costuma ser token vencido: recarrega para a próxima tentativa
      await this.session.load().catch(() => undefined);
      return null;
    }
  }

  private fail(error: unknown): void {
    this.notice.set({ type: 'error', text: errorMessage(error) });
    if (error instanceof HttpErrorResponse && error.status === 401) {
      this.session.user.set(null);
      void this.router.navigateByUrl('/login');
    }
  }
}

/** Data no fuso configurado no servidor. Use `| when:true` para incluir a hora. */
@Pipe({ name: 'when' })
export class When implements PipeTransform {
  private readonly session = inject(SessionService);

  transform(value: string | null, time = false): string {
    if (!value) {
      return '';
    }
    return new Intl.DateTimeFormat('pt-BR', {
      timeZone: this.session.timeZone,
      dateStyle: 'short',
      ...(time ? { timeStyle: 'short' } : {}),
    }).format(new Date(value));
  }
}
