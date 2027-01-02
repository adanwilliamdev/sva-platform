import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api, Job, LABELS, Match, Resume, When } from '../shared';
import { SessionService } from '../session/session.service';

interface JobPage {
  items: Job[];
  total: number;
  page: number;
  pages: number;
  applied: number[];
  owned: number[];
}

@Component({
  selector: 'app-jobs',
  imports: [FormsModule, RouterLink, When],
  template: `
    <main class="container">
      <h1>Vagas Disponíveis</h1>
      <form class="card toolbar" role="search" (ngSubmit)="load(1)">
        <input
          name="q"
          [(ngModel)]="filters.q"
          placeholder="Cargo, empresa ou habilidade"
          aria-label="Buscar"
        />
        <input
          name="location"
          [(ngModel)]="filters.location"
          placeholder="Local"
          aria-label="Local"
        />
        <select name="salary" [(ngModel)]="filters.salary" aria-label="Faixa salarial">
          <option value="">Qualquer salário</option>
          <option value="5000">A partir de R$ 5 mil</option>
          <option value="10000">A partir de R$ 10 mil</option>
          <option value="15000">A partir de R$ 15 mil</option>
        </select>
        @if (session.user()?.type === 'candidate') {
          <select name="sort" [(ngModel)]="filters.sort" aria-label="Ordenar por">
            <option value="">Mais recentes</option>
            <option value="match">Maior compatibilidade</option>
          </select>
        }
        <button class="btn" type="submit">Buscar</button>
      </form>
      @if (result(); as r) {
        <p class="result-count">{{ r.total }} vaga(s)</p>
        <div class="grid grid-cards">
          @for (job of r.items; track job.id) {
            <article class="card">
              <h2 class="card-title">
                <a [routerLink]="['/jobs', job.id]">{{ job.title }}</a>
              </h2>
              <p class="card-sub">{{ job.company }}</p>
              <p class="muted small">
                {{ job.location }} · {{ job.salaryRange }} · {{ job.createdAt | when }}
              </p>
              <ul class="chips">
                @for (s of job.skills; track s) {
                  <li>
                    <span class="badge b-muted">{{ s }}</span>
                  </li>
                }
              </ul>
              <div class="card-foot">
                <a class="btn outline sm" [routerLink]="['/jobs', job.id]">Ver detalhes</a>
                @if (r.applied.includes(job.id)) {
                  <span class="badge b-success">Candidatura enviada</span>
                }
                @if (r.owned.includes(job.id)) {
                  <a
                    class="btn secondary sm"
                    routerLink="/received"
                    [queryParams]="{ jobId: job.id }"
                    >Ver candidaturas</a
                  >
                }
              </div>
            </article>
          } @empty {
            <p class="card empty">Nenhuma vaga encontrada.</p>
          }
        </div>
        <nav class="pager">
          <button
            class="btn outline sm"
            type="button"
            [disabled]="r.page <= 1"
            (click)="load(r.page - 1)"
          >
            Anterior
          </button>
          <span class="muted small">Página {{ r.page }} de {{ r.pages }}</span>
          <button
            class="btn outline sm"
            type="button"
            [disabled]="r.page >= r.pages"
            (click)="load(r.page + 1)"
          >
            Próxima
          </button>
        </nav>
      }
    </main>
  `,
})
export class Jobs {
  protected readonly session = inject(SessionService);
  private readonly api = inject(Api);
  readonly result = signal<JobPage | null>(null);
  filters = { q: '', location: '', salary: '', sort: '' };

  constructor() {
    void this.load(1);
  }

  async load(page: number): Promise<void> {
    this.result.set(await this.api.get<JobPage>('/api/jobs', { ...this.filters, page }));
  }
}

interface Detail {
  job: Job;
  owner: boolean;
  appliedStatus: string | null;
  preview: Match | null;
}

@Component({
  selector: 'app-job-detail',
  imports: [FormsModule, RouterLink, When],
  template: `
    <main class="container">
      <p><a routerLink="/jobs">← Todas as vagas</a></p>
      @if (detail(); as d) {
        <div class="detail">
          <article class="card">
            <h1>{{ d.job.title }}</h1>
            <p class="muted">
              {{ d.job.company }} · {{ d.job.location }} · {{ d.job.salaryRange }}
            </p>
            <p class="small">
              <span class="badge" [class.b-success]="d.job.active" [class.b-danger]="!d.job.active">
                {{ d.job.active ? 'Ativa' : 'Encerrada' }}
              </span>
              Publicada em {{ d.job.createdAt | when }}
            </p>
            <h2>Descrição</h2>
            <p class="prose">{{ d.job.description }}</p>
            @if (d.job.requirements.length) {
              <h2>Requisitos</h2>
              <ul class="bullets">
                @for (r of d.job.requirements; track $index) {
                  <li>{{ r }}</li>
                }
              </ul>
            }
            <ul class="chips">
              @for (s of d.job.skills; track s) {
                <li>
                  <span class="badge b-muted">{{ s }}</span>
                </li>
              }
            </ul>
          </article>
          <aside class="card sticky">
            @if (!session.user()) {
              <p>
                Para se candidatar, <a routerLink="/login">entre</a> ou
                <a routerLink="/register">crie sua conta</a>.
              </p>
            } @else if (d.owner) {
              <a class="btn" routerLink="/received" [queryParams]="{ jobId: d.job.id }"
                >Ver candidaturas</a
              >
              <a class="btn outline" [routerLink]="['/jobs', d.job.id, 'edit']">Editar vaga</a>
            } @else if (session.user()?.type === 'recruiter') {
              <p class="muted">Você está logado como recrutador.</p>
            } @else if (d.appliedStatus) {
              <p>
                Você já se candidatou.
                <span class="badge b-info">{{ labels[d.appliedStatus] }}</span>
              </p>
              <a routerLink="/applications">Ver minhas candidaturas</a>
            } @else if (!d.job.active) {
              <p class="muted">Esta vaga não recebe mais candidaturas.</p>
            } @else if (!resumes().length) {
              <p class="muted small">Cadastre um currículo para se candidatar.</p>
              <a class="btn" routerLink="/resume">Cadastrar currículo</a>
            } @else {
              <h2>Sua compatibilidade</h2>
              <label
                >Currículo
                <select [(ngModel)]="resumeId" (ngModelChange)="load()">
                  @for (r of resumes(); track r.id) {
                    <option [ngValue]="r.id">{{ r.title }}</option>
                  }
                </select>
              </label>
              @if (d.preview; as p) {
                <p class="strong">{{ p.score.toFixed(0) }}%</p>
                <p>{{ p.feedback }}</p>
                <ul class="chips">
                  @for (s of p.matched; track s) {
                    <li>
                      <span class="badge b-success">✓ {{ s }}</span>
                    </li>
                  }
                  @for (s of p.missing; track s) {
                    <li>
                      <span class="badge b-warning">✗ {{ s }}</span>
                    </li>
                  }
                </ul>
              }
              <button class="btn block" type="button" (click)="apply(d.job.id)">
                Candidatar-se com este currículo
              </button>
            }
          </aside>
        </div>
      }
    </main>
  `,
})
export class JobDetail {
  protected readonly session = inject(SessionService);
  protected readonly labels = LABELS;
  private readonly api = inject(Api);
  private readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id') ?? '';
  readonly detail = signal<Detail | null>(null);
  readonly resumes = signal<Resume[]>([]);
  resumeId = 0;

  constructor() {
    void this.start();
  }

  private async start(): Promise<void> {
    await this.session.ensureLoaded().catch(() => undefined);
    if (this.session.user()?.type === 'candidate') {
      this.resumes.set((await this.api.get<Resume[]>('/api/resumes')) ?? []);
      this.resumeId = this.resumes()[0]?.id ?? 0;
    }
    await this.load();
  }

  async load(): Promise<void> {
    const params: Record<string, number> = this.resumeId ? { resumeId: this.resumeId } : {};
    this.detail.set(await this.api.get<Detail>(`/api/jobs/${this.id}`, params));
  }

  async apply(jobId: number): Promise<void> {
    if (await this.api.post(`/api/jobs/${jobId}/apply`, { resumeId: this.resumeId })) {
      await this.load();
    }
  }
}

@Component({
  selector: 'app-job-form',
  imports: [FormsModule, RouterLink],
  template: `
    <main class="container medium">
      <div class="card">
        <h1>{{ id ? 'Editar vaga' : 'Publicar nova vaga' }}</h1>
        @if (!id || loaded()) {
          <form class="form" (ngSubmit)="submit()">
            <label>Título <input name="title" [(ngModel)]="form.title" required /></label>
            <label>Empresa <input name="company" [(ngModel)]="form.company" required /></label>
            <label
              >Local
              <input name="location" [(ngModel)]="form.location" placeholder="Remoto, São Paulo…"
            /></label>
            <label
              >Faixa salarial
              <input
                name="salaryRange"
                [(ngModel)]="form.salaryRange"
                placeholder="R$ 8.000 - R$ 12.000"
            /></label>
            <label
              >Descrição
              <textarea
                name="description"
                rows="6"
                [(ngModel)]="form.description"
                required
              ></textarea>
            </label>
            <label
              >Requisitos (um por linha)
              <textarea name="requirements" rows="4" [(ngModel)]="form.requirements"></textarea>
            </label>
            <label
              >Habilidades (separadas por vírgula) <input name="skills" [(ngModel)]="form.skills"
            /></label>
            <div class="form-actions">
              <button class="btn" type="submit">
                {{ id ? 'Salvar alterações' : 'Publicar vaga' }}
              </button>
              <a class="btn outline" routerLink="/dashboard">Cancelar</a>
            </div>
          </form>
        }
      </div>
    </main>
  `,
})
export class JobForm {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly id = inject(ActivatedRoute).snapshot.paramMap.get('id');
  readonly loaded = signal(false);
  form = {
    title: '',
    company: '',
    location: '',
    salaryRange: '',
    description: '',
    requirements: '',
    skills: '',
  };

  constructor() {
    if (this.id) {
      void this.api.get<Detail>(`/api/jobs/${this.id}`).then((d) => {
        if (d) {
          const j = d.job;
          this.form = {
            title: j.title,
            company: j.company,
            location: j.location ?? '',
            salaryRange: j.salaryRange ?? '',
            description: j.description,
            requirements: j.requirements.join('\n'),
            skills: j.skills.join(', '),
          };
          this.loaded.set(true); // dispara a atualização da tela
        }
      });
    }
  }

  async submit(): Promise<void> {
    const url = this.id ? `/api/jobs/${this.id}/edit` : '/api/jobs';
    if (await this.api.post(url, this.form)) {
      await this.router.navigateByUrl(this.id ? `/jobs/${this.id}` : '/dashboard');
    }
  }
}
