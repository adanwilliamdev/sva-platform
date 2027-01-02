import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api, Interview, LABELS, Match, STATUS_BADGE, When, scoreLevel } from '../shared';

interface Mine {
  id: number;
  jobId: number;
  title: string;
  company: string;
  location: string | null;
  status: string;
  score: number;
  appliedAt: string;
  interviewing: boolean;
}

@Component({
  selector: 'app-applications',
  imports: [RouterLink, When],
  template: `
    <main class="container">
      <h1>Minhas Candidaturas</h1>
      @if (result(); as r) {
        <div class="grid grid-cards">
          @for (a of r.items; track a.id) {
            <article class="card">
              <h2 class="card-title">{{ a.title }}</h2>
              <p class="card-sub">{{ a.company }} · {{ a.location }}</p>
              <p>
                <span class="score" [class]="level(a.score)">{{ a.score.toFixed(0) }}%</span>
                <span class="badge" [class]="badge[a.status]">{{ labels[a.status] }}</span>
                @if (a.interviewing) {
                  <span class="badge b-interview">Entrevista</span>
                }
              </p>
              <p class="muted small">Enviada em {{ a.appliedAt | when }}</p>
              <div class="card-foot">
                @if (a.status !== 'accepted') {
                  <button class="btn outline sm" type="button" (click)="withdraw(a.id)">
                    Retirar
                  </button>
                }
                <a class="btn secondary sm" [routerLink]="['/jobs', a.jobId]">Ver vaga</a>
              </div>
            </article>
          } @empty {
            <p class="card empty">
              Nenhuma candidatura ainda. <a routerLink="/jobs">Buscar vagas</a>
            </p>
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
export class Applications {
  protected readonly labels = LABELS;
  protected readonly badge = STATUS_BADGE;
  protected readonly level = scoreLevel;
  private readonly api = inject(Api);
  readonly result = signal<{ items: Mine[]; page: number; pages: number } | null>(null);

  constructor() {
    void this.load(1);
  }

  async load(page: number): Promise<void> {
    this.result.set(await this.api.get('/api/applications', { page }));
  }

  async withdraw(id: number): Promise<void> {
    if (await this.api.post(`/api/applications/${id}/withdraw`)) {
      await this.load(this.result()?.page ?? 1);
    }
  }
}

interface JobRef {
  id: number;
  title: string;
  active: boolean;
}

interface Candidacy {
  id: number;
  jobId: number;
  candidateId: number;
  resumeId: number;
  candidateName: string;
  status: string;
  score: number;
  appliedAt: string;
  match: Match | null;
  interviews: Interview[];
}

interface ReceivedPage {
  jobs: JobRef[];
  current: JobRef | null;
  counts: Record<string, number>;
  items: Candidacy[];
  page: number;
  pages: number;
}

@Component({
  selector: 'app-received',
  imports: [FormsModule, RouterLink, When],
  template: `
    <main class="container">
      @if (result(); as r) {
        <h1>Candidaturas {{ r.current ? '- ' + r.current.title : '' }}</h1>
        @if (r.current; as job) {
          <div class="cluster">
            <select aria-label="Trocar de vaga" [ngModel]="job.id" (ngModelChange)="pick($event)">
              @for (j of r.jobs; track j.id) {
                <option [ngValue]="j.id">{{ j.title }}{{ j.active ? '' : ' (encerrada)' }}</option>
              }
            </select>
            <button
              class="btn outline"
              type="button"
              (click)="act('/api/jobs/' + job.id + (job.active ? '/close' : '/reopen'))"
            >
              {{ job.active ? 'Encerrar vaga' : 'Reabrir vaga' }}
            </button>
          </div>
        }
        <nav class="tabs">
          @for (s of filters; track s) {
            <button
              class="tab"
              type="button"
              [attr.aria-current]="s === status || null"
              (click)="filter(s)"
            >
              {{ labels[s] }} <span class="tab-count">{{ r.counts[s] }}</span>
            </button>
          }
        </nav>
        <div class="stack">
          @for (a of r.items; track a.id) {
            <article class="card">
              <h2 class="card-title">{{ a.candidateName }}</h2>
              <p class="card-sub">
                Candidatou-se em {{ a.appliedAt | when }} ·
                <span class="score" [class]="level(a.score)">{{ a.score.toFixed(0) }}%</span>
                <span class="badge" [class]="badge[a.status]">{{ labels[a.status] }}</span>
              </p>
              @if (a.match; as m) {
                <ul class="chips">
                  @for (s of m.matched; track s) {
                    <li>
                      <span class="badge b-success">✓ {{ s }}</span>
                    </li>
                  }
                  @for (s of m.missing; track s) {
                    <li>
                      <span class="badge b-warning">✗ {{ s }}</span>
                    </li>
                  }
                </ul>
              }
              @for (i of a.interviews; track i.id) {
                <p class="small">
                  {{ i.scheduledAt | when: true }} {{ i.location }}
                  <span class="badge" [class]="badge[i.status]">{{ labels[i.status] }}</span>
                  @if (i.status === 'scheduled') {
                    <button
                      class="btn secondary sm"
                      type="button"
                      (click)="act('/api/interviews/' + i.id + '/complete')"
                    >
                      Realizada
                    </button>
                    <button
                      class="btn outline sm"
                      type="button"
                      (click)="act('/api/interviews/' + i.id + '/cancel')"
                    >
                      Cancelar
                    </button>
                  }
                </p>
              }
              @if (canSchedule(a)) {
                <details class="disclosure">
                  <summary>Agendar entrevista</summary>
                  <form class="form" #f (submit)="schedule($event, a.id, f)">
                    <label
                      >Data e hora <input type="datetime-local" name="scheduledAt" required
                    /></label>
                    <label>Local ou link <input name="location" maxlength="500" /></label>
                    <label>Observações <textarea name="notes" rows="2"></textarea></label>
                    <button class="btn sm" type="submit">Agendar</button>
                  </form>
                </details>
              }
              <div class="card-foot">
                <a class="btn secondary sm" [routerLink]="['/resumes', a.resumeId]">Currículo</a>
                <button class="btn secondary sm" type="button" (click)="chat(a)">Chat</button>
                @if (a.status === 'pending') {
                  <button class="btn outline sm" type="button" (click)="move(a.id, 'reviewed')">
                    Analisar
                  </button>
                }
                @if (a.status === 'reviewed') {
                  <button class="btn sm" type="button" (click)="move(a.id, 'accepted')">
                    Aprovar
                  </button>
                }
                @if (a.status === 'pending' || a.status === 'reviewed') {
                  <button class="btn danger sm" type="button" (click)="move(a.id, 'rejected')">
                    Recusar
                  </button>
                }
              </div>
            </article>
          } @empty {
            <p class="card empty">
              Nenhuma candidatura encontrada. <a routerLink="/post-job">Publicar vaga</a>
            </p>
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
export class Received {
  protected readonly labels = LABELS;
  protected readonly badge = STATUS_BADGE;
  protected readonly level = scoreLevel;
  protected readonly filters = ['', 'pending', 'reviewed', 'interview', 'accepted', 'rejected'];
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly result = signal<ReceivedPage | null>(null);
  private jobId = inject(ActivatedRoute).snapshot.queryParamMap.get('jobId') ?? '';
  status = '';

  constructor() {
    void this.load(1);
  }

  async load(page: number): Promise<void> {
    const params = { jobId: this.jobId, status: this.status, page };
    this.result.set(await this.api.get<ReceivedPage>('/api/applications/received', params));
  }

  pick(id: number): void {
    this.jobId = String(id);
    void this.load(1);
  }

  filter(status: string): void {
    this.status = status;
    void this.load(1);
  }

  canSchedule(a: Candidacy): boolean {
    return (
      (a.status === 'reviewed' || a.status === 'accepted') &&
      !a.interviews.some((i) => i.status === 'scheduled')
    );
  }

  async act(url: string, body: unknown = {}): Promise<void> {
    if (await this.api.post(url, body)) {
      await this.load(this.result()?.page ?? 1);
    }
  }

  move(id: number, status: string): void {
    void this.act(`/api/applications/${id}/status`, { status });
  }

  schedule(event: Event, applicationId: number, form: HTMLFormElement): void {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(form));
    void this.act('/api/interviews', { ...data, applicationId });
  }

  async chat(a: Candidacy): Promise<void> {
    const started = await this.api.post<{ id: number }>('/api/chat/start', {
      jobId: a.jobId,
      candidateId: a.candidateId,
    });
    if (started) {
      await this.router.navigate(['/chat', started.id]);
    }
  }
}
