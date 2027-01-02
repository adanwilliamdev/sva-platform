import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { errorMessage } from '../session/error-message';
import { SessionService } from '../session/session.service';

@Component({
  selector: 'app-login',
  imports: [FormsModule, RouterLink],
  template: `
    <main class="container narrow">
      <div class="card">
        <h1>Entrar</h1>
        @if (error()) {
          <p class="flash error" role="alert">{{ error() }}</p>
        }
        <form class="form" (ngSubmit)="submit()">
          <label
            >Usuário
            <input name="username" [(ngModel)]="username" autocomplete="username" required />
          </label>
          <label
            >Senha
            <input
              name="password"
              type="password"
              [(ngModel)]="password"
              autocomplete="current-password"
              required
            />
          </label>
          <button class="btn lg block" type="submit" [disabled]="busy()">Entrar</button>
        </form>
        <p class="small">
          <a routerLink="/register">Criar conta</a> ·
          <a routerLink="/forgot-password">Esqueci a senha</a>
        </p>
      </div>
    </main>
  `,
})
export class Login {
  private readonly session = inject(SessionService);
  private readonly router = inject(Router);

  username = '';
  password = '';
  readonly busy = signal(false);
  readonly error = signal('');

  async submit(): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await this.session.login(this.username, this.password);
      await this.router.navigateByUrl('/dashboard');
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }
}
