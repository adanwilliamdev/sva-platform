import { Component, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { errorMessage } from '../session/error-message';
import { SessionService } from '../session/session.service';

@Component({
  selector: 'app-home',
  template: `
    <main class="container narrow">
      <div class="card">
        @if (session.user(); as user) {
          <h1>Olá, {{ user.fullName }}</h1>
          <p class="muted">{{ user.type === 'recruiter' ? 'Recrutador' : 'Candidato' }}</p>
          @if (user.type === 'recruiter' && !user.approved) {
            <p class="flash error">Sua conta de recrutador aguarda aprovação.</p>
          }
        }
        @if (error()) {
          <p class="flash error" role="alert">{{ error() }}</p>
        }
        <!-- páginas ainda renderizadas pelo servidor: links comuns, sem roteador -->
        <p><a href="/dashboard">Painel</a> · <a href="/jobs">Vagas</a> · <a href="/chat">Mensagens</a></p>
        <button class="btn outline" type="button" (click)="logout()">Sair</button>
      </div>
    </main>
  `,
})
export class Home {
  protected readonly session = inject(SessionService);
  private readonly router = inject(Router);
  readonly error = signal('');

  async logout(): Promise<void> {
    try {
      await this.session.logout();
      await this.router.navigateByUrl('/login');
    } catch (e) {
      this.error.set(errorMessage(e));
    }
  }
}
