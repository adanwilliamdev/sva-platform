import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api } from '../shared';
import { SessionService } from '../session/session.service';

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  template: `
    <main class="container">
      <section class="hero">
        <div>
          <h1>Sua Vaga Aqui, <mark>com precisão</mark></h1>
          <p class="hero-lead">
            Conectamos candidatos e recrutadores com um matching que mostra o porquê de cada score.
          </p>
          <div class="cluster">
            @if (session.user()) {
              <a class="btn lg" routerLink="/dashboard">Ir para o Dashboard</a>
            } @else {
              <a class="btn lg" routerLink="/register">Começar agora</a>
              <a class="btn outline lg" routerLink="/jobs">Ver vagas</a>
            }
          </div>
        </div>
      </section>
      @if (stats(); as s) {
        <section class="grid grid-stats">
          <div class="card stat">
            <span class="stat-value">{{ s.activeJobs }}</span><span class="stat-label"
              >vagas ativas</span
            >
          </div>
          <div class="card stat">
            <span class="stat-value">{{ s.candidates }}</span><span class="stat-label"
              >candidatos</span
            >
          </div>
          <div class="card stat">
            <span class="stat-value">{{ s.recruiters }}</span><span class="stat-label"
              >recrutadores</span
            >
          </div>
          <div class="card stat">
            <span class="stat-value">{{ s.applications }}</span><span class="stat-label"
              >candidaturas</span
            >
          </div>
        </section>
      }
      <section class="grid grid-features">
        <div class="card">
          <h2>Compatibilidade explicável</h2>
          <p class="muted small">Mostra o que casa e o que falta.</p>
        </div>
        <div class="card">
          <h2>Ranking de candidatos</h2>
          <p class="muted small">Candidaturas ordenadas por compatibilidade.</p>
        </div>
        <div class="card">
          <h2>Processo completo</h2>
          <p class="muted small">Candidatura, entrevista e chat no mesmo lugar.</p>
        </div>
      </section>
    </main>
  `,
})
export class Home {
  protected readonly session = inject(SessionService);
  readonly stats = signal<{
    activeJobs: number;
    candidates: number;
    recruiters: number;
    applications: number;
  } | null>(null);

  constructor() {
    void inject(Api)
      .get<ReturnType<typeof this.stats>>('/api/stats')
      .then((s) => this.stats.set(s));
  }
}

@Component({
  selector: 'app-register',
  imports: [FormsModule, RouterLink],
  template: `
    <main class="container narrow">
      <div class="card">
        <h1>Crie sua conta</h1>
        <form class="form" (ngSubmit)="submit()">
          <label
            >Nome completo <input name="fullName" [(ngModel)]="form.fullName" required
          /></label>
          <label
            >E-mail <input name="email" type="email" [(ngModel)]="form.email" required
          /></label>
          <label>Usuário <input name="username" [(ngModel)]="form.username" required /></label>
          <label
            >Senha
            <input
              name="password"
              type="password"
              [(ngModel)]="form.password"
              minlength="6"
              required
          /></label>
          <label
            >Eu sou
            <select name="userType" [(ngModel)]="form.userType">
              <option value="candidate">Candidato</option>
              <option value="recruiter">Recrutador</option>
            </select>
          </label>
          <button class="btn lg block" type="submit">Criar conta</button>
        </form>
        <p class="small">Já tem conta? <a routerLink="/login">Entrar</a></p>
      </div>
    </main>
  `,
})
export class Register {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  form = { fullName: '', email: '', username: '', password: '', userType: 'candidate' };

  async submit(): Promise<void> {
    if (await this.api.post('/api/register', this.form)) {
      await this.router.navigateByUrl('/login');
    }
  }
}

@Component({
  selector: 'app-forgot',
  imports: [FormsModule],
  template: `
    <main class="container narrow">
      <div class="card">
        <h1>Recuperar senha</h1>
        <form class="form" (ngSubmit)="submit()">
          <label
            >E-mail da conta <input name="email" type="email" [(ngModel)]="email" required
          /></label>
          <button class="btn lg block" type="submit">Enviar link</button>
        </form>
      </div>
    </main>
  `,
})
export class ForgotPassword {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  email = '';

  async submit(): Promise<void> {
    if (await this.api.post('/api/forgot-password', { email: this.email })) {
      await this.router.navigateByUrl('/login');
    }
  }
}

@Component({
  selector: 'app-reset',
  imports: [FormsModule],
  template: `
    <main class="container narrow">
      <div class="card">
        <h1>Criar nova senha</h1>
        <form class="form" (ngSubmit)="submit()">
          <label
            >Nova senha
            <input name="password" type="password" [(ngModel)]="password" minlength="6" required
          /></label>
          <button class="btn lg block" type="submit">Salvar senha</button>
        </form>
      </div>
    </main>
  `,
})
export class ResetPassword {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly token = inject(ActivatedRoute).snapshot.queryParamMap.get('token') ?? '';
  password = '';

  async submit(): Promise<void> {
    if (
      await this.api.post('/api/reset-password', { token: this.token, password: this.password })
    ) {
      await this.router.navigateByUrl('/login');
    }
  }
}

@Component({
  selector: 'app-verify',
  template: `
    <main class="container narrow">
      <div class="card">
        <h1>Confirmar e-mail</h1>
        <button class="btn lg block" type="button" (click)="submit()">Confirmar meu e-mail</button>
      </div>
    </main>
  `,
})
export class VerifyEmail {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly token = inject(ActivatedRoute).snapshot.queryParamMap.get('token') ?? '';

  // confirmação por clique: antivírus de e-mail que abrem links não consomem o token
  async submit(): Promise<void> {
    if (await this.api.post('/api/verify-email', { token: this.token })) {
      await this.router.navigateByUrl('/login');
    }
  }
}

@Component({
  selector: 'app-profile',
  imports: [FormsModule, RouterLink],
  template: `
    <main class="container narrow">
      @if (session.user(); as user) {
        <div class="card">
          <h1>Meu perfil</h1>
          <p>
            <strong>{{ user.fullName }}</strong><br />{{ user.email }}<br />Usuário:
            {{ user.username }}
          </p>
        </div>
        @if (user.admin) {
          <div class="card">
            <a class="btn secondary block" routerLink="/admin/recruiters">Aprovar recrutadores</a>
          </div>
        }
        <div class="card">
          <h2>Excluir conta</h2>
          <p class="small muted">
            {{
              user.type === 'recruiter'
                ? 'Remove seus dados pessoais e encerra suas vagas. O histórico dos candidatos é mantido.'
                : 'Apaga de forma definitiva seus dados, currículos, candidaturas e conversas.'
            }}
          </p>
          <form class="form" (ngSubmit)="remove()">
            <label
              >Confirme sua senha
              <input name="password" type="password" [(ngModel)]="password" required
            /></label>
            <button class="btn danger block" type="submit">Excluir minha conta</button>
          </form>
        </div>
      }
    </main>
  `,
})
export class Profile {
  protected readonly session = inject(SessionService);
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  password = '';

  async remove(): Promise<void> {
    if (await this.api.post('/api/account/delete', { password: this.password })) {
      await this.session.load();
      await this.router.navigateByUrl('/');
    }
  }
}

@Component({
  selector: 'app-recruiters',
  template: `
    <main class="container">
      <h1>Recrutadores pendentes</h1>
      @for (u of pending(); track u.id) {
        <article class="card">
          <h2>{{ u.fullName }}</h2>
          <p>{{ u.email }} · {{ u.username }}</p>
          <div class="card-foot">
            <button class="btn sm" type="button" (click)="decide(u.id, 'approve')">Aprovar</button>
            <button class="btn danger sm" type="button" (click)="decide(u.id, 'reject')">
              Recusar
            </button>
          </div>
        </article>
      } @empty {
        <p>Nenhum cadastro pendente.</p>
      }
    </main>
  `,
})
export class Recruiters {
  private readonly api = inject(Api);
  readonly pending = signal<{ id: number; fullName: string; email: string; username: string }[]>(
    [],
  );

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    this.pending.set(
      (await this.api.get<ReturnType<typeof this.pending>>('/api/admin/recruiters')) ?? [],
    );
  }

  async decide(id: number, action: 'approve' | 'reject'): Promise<void> {
    await this.api.post(`/api/admin/recruiters/${id}/${action}`);
    await this.load();
  }
}
