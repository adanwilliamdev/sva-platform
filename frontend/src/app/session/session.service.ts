import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export interface CurrentUser {
  id: number;
  username: string;
  fullName: string;
  type: 'candidate' | 'recruiter';
  approved: boolean;
  admin: boolean;
  email: string;
}

interface Session {
  user: CurrentUser | null;
  unread: number;
  timeZone: string;
  csrfHeader: string;
  csrfToken: string;
}

@Injectable({ providedIn: 'root' })
export class SessionService {
  private readonly http = inject(HttpClient);
  private loaded = false;

  readonly user = signal<CurrentUser | null>(null);
  csrf: { header: string; token: string } | null = null;
  readonly unread = signal(0);
  timeZone = 'America/Sao_Paulo';

  /** Busca o usuário e o token CSRF (que muda no login e no logout). */
  async load(): Promise<void> {
    const session = await firstValueFrom(this.http.get<Session>('/api/session'));
    this.csrf = { header: session.csrfHeader, token: session.csrfToken };
    this.user.set(session.user);
    this.unread.set(session.unread);
    this.timeZone = session.timeZone;
    this.loaded = true;
  }

  async ensureLoaded(): Promise<void> {
    if (!this.loaded) {
      await this.load();
    }
  }

  async login(username: string, password: string): Promise<void> {
    await this.post(
      '/api/login',
      new HttpParams().set('username', username).set('password', password),
    );
  }

  async logout(): Promise<void> {
    await this.post('/api/logout', new HttpParams());
  }

  private async post(url: string, body: HttpParams): Promise<void> {
    await this.ensureLoaded();
    try {
      await firstValueFrom(this.http.post(url, body, { responseType: 'text' }));
    } finally {
      // também após erro: um 403 significa token vencido, e a próxima tentativa já usa o novo
      await this.load();
    }
  }
}
