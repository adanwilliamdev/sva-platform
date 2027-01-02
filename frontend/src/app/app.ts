import { Component, inject } from '@angular/core';
import {
  NavigationStart,
  Router,
  RouterLink,
  RouterLinkActive,
  RouterOutlet,
} from '@angular/router';
import { Api } from './shared';
import { SessionService } from './session/session.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="nav">
      <div class="nav-inner">
        <a class="brand" routerLink="/"><span class="dot">S</span><span>SVA</span></a>
        <nav class="nav-links" aria-label="Principal">
          <a routerLink="/jobs" routerLinkActive ariaCurrentWhenActive="page">Vagas</a>
          @if (session.user()) {
            <a routerLink="/dashboard" routerLinkActive ariaCurrentWhenActive="page">Dashboard</a>
            @if (session.user()?.type === 'candidate') {
              <a routerLink="/resume" routerLinkActive ariaCurrentWhenActive="page">Currículos</a>
            }
            <a routerLink="/chat" routerLinkActive ariaCurrentWhenActive="page">
              Mensagens
              @if (session.unread() > 0) {
                <span class="badge b-warning">{{ session.unread() }}</span>
              }
            </a>
          }
        </nav>
        <div class="nav-user">
          @if (session.user(); as user) {
            <a class="who" routerLink="/profile" routerLinkActive ariaCurrentWhenActive="page">{{
              user.fullName
            }}</a>
            <button class="btn ghost sm" type="button" (click)="logout()">Sair</button>
          } @else {
            <a class="btn ghost sm" routerLink="/login">Entrar</a>
            <a class="btn sm" routerLink="/register">Cadastrar</a>
          }
        </div>
      </div>
    </header>
    @if (api.notice(); as n) {
      <div
        class="flash"
        [class.error]="n.type === 'error'"
        [class.ok]="n.type === 'ok'"
        role="status"
      >
        {{ n.text }}
        <button
          class="flash-close"
          type="button"
          aria-label="Fechar aviso"
          (click)="api.notice.set(null)"
        >
          ×
        </button>
      </div>
    }
    @if (session.user()?.type === 'recruiter' && !session.user()?.approved) {
      <div class="flash error">Sua conta de recrutador aguarda aprovação.</div>
    }
    <router-outlet />
  `,
})
export class App {
  protected readonly session = inject(SessionService);
  protected readonly api = inject(Api);
  private readonly router = inject(Router);

  constructor() {
    this.session.load().catch(() => undefined);
    // o aviso vale para a tela onde surgiu e para a seguinte
    let seen: object | null = null;
    this.router.events.subscribe((e) => {
      if (e instanceof NavigationStart) {
        const current = this.api.notice();
        if (current && current === seen) {
          this.api.notice.set(null);
        }
        seen = current;
      }
    });
  }

  async logout(): Promise<void> {
    await this.session.logout().catch(() => undefined);
    await this.router.navigateByUrl('/');
  }
}
