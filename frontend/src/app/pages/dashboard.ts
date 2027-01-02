import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, Interview, LABELS, STATUS_BADGE, When, scoreLevel } from '../shared';
import { SessionService } from '../session/session.service';

interface Analytics {
  totalJobs: number;
  activeJobs: number;
  totalApplications: number;
  approvalRate: number;
  avgScore: number;
  status: Record<'pending' | 'reviewed' | 'accepted' | 'rejected', number>;
  trend7d: { date: string; count: number }[];
  topJobs: {
    jobId: number;
    title: string;
    company: string;
    applications: number;
    avgScore: number;
  }[];
  topCandidates: {
    applicationId: number;
    candidateName: string;
    jobTitle: string;
    score: number;
    status: string;
  }[];
}

interface Data {
  resumes: number;
  applications: { id: number; title: string; score: number; status: string; appliedAt: string }[];
  analytics: Analytics | null;
  interviews: Interview[];
}

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, When],
  template: `
    <main class="container">
      <h1>Olá, {{ session.user()?.fullName }}</h1>
      @if (data(); as d) {
        @if (d.analytics; as a) {
          <div class="cluster">
            <a class="btn" routerLink="/post-job">Publicar vaga</a>
            <a class="btn outline" routerLink="/received">Candidaturas</a>
          </div>
          <section class="grid grid-stats">
            <div class="card stat">
              <span class="stat-label">Vagas</span><span class="stat-value">{{ a.totalJobs }}</span
              ><span class="stat-sub">{{ a.activeJobs }} ativas</span>
            </div>
            <div class="card stat">
              <span class="stat-label">Candidaturas</span
              ><span class="stat-value">{{ a.totalApplications }}</span>
            </div>
            <div class="card stat">
              <span class="stat-label">Aprovação</span
              ><span class="stat-value">{{ a.approvalRate.toFixed(0) }}%</span>
            </div>
            <div class="card stat">
              <span class="stat-label">Score médio</span
              ><span class="stat-value">{{ a.avgScore.toFixed(0) }}%</span>
            </div>
          </section>
          <div class="grid grid-panels">
            <section class="card">
              <h2>Candidaturas nos últimos 7 dias</h2>
              <div>
                @for (p of a.trend7d; track p.date) {
                  <div class="bar-row">
                    <span>{{ p.date.slice(8) }}/{{ p.date.slice(5, 7) }}</span>
                    <meter min="0" [max]="peak(a)" [value]="p.count"></meter>
                    <span>{{ p.count }}</span>
                  </div>
                }
              </div>
            </section>
            <section class="card">
              <h2>Distribuição de status</h2>
              <div>
                @for (s of statuses; track s) {
                  <div class="bar-row">
                    <span>{{ labels[s] }}</span>
                    <meter min="0" [max]="a.totalApplications || 1" [value]="a.status[s]"></meter>
                    <span>{{ a.status[s] }}</span>
                  </div>
                }
              </div>
            </section>
            <section class="card">
              <h2>Top 3 vagas</h2>
              <ul class="list">
                @for (j of a.topJobs.slice(0, 3); track j.jobId) {
                  <li class="item">
                    <div class="item-main">
                      <a
                        class="item-title"
                        routerLink="/received"
                        [queryParams]="{ jobId: j.jobId }"
                        >{{ j.title }}</a
                      >
                      <span class="item-sub">{{ j.applications }} candidatura(s)</span>
                    </div>
                    <span class="score" [class]="level(j.avgScore)"
                      >{{ j.avgScore.toFixed(0) }}%</span
                    >
                  </li>
                } @empty {
                  <li class="muted">Você ainda não publicou vagas.</li>
                }
              </ul>
            </section>
            <section class="card">
              <h2>Melhores candidatos</h2>
              <ul class="list">
                @for (c of a.topCandidates; track c.applicationId) {
                  <li class="item">
                    <div class="item-main">
                      <span class="item-title">{{ c.candidateName }}</span>
                      <span class="item-sub">{{ c.jobTitle }}</span>
                    </div>
                    <div class="item-end">
                      <span class="score" [class]="level(c.score)">{{ c.score.toFixed(0) }}%</span>
                      <span class="badge" [class]="badge[c.status]">{{ labels[c.status] }}</span>
                    </div>
                  </li>
                } @empty {
                  <li class="muted">Nenhuma candidatura ainda.</li>
                }
              </ul>
            </section>
          </div>
        } @else {
          <div class="cluster">
            <a class="btn" routerLink="/jobs">Buscar vagas</a>
            <a class="btn outline" routerLink="/resume">Atualizar currículo</a>
          </div>
          <section class="grid grid-stats">
            <div class="card stat">
              <span class="stat-label">Currículos</span
              ><span class="stat-value">{{ d.resumes }}</span>
            </div>
            <div class="card stat">
              <span class="stat-label">Candidaturas</span
              ><span class="stat-value">{{ d.applications.length }}</span>
            </div>
            <div class="card stat">
              <span class="stat-label">Score médio</span
              ><span class="stat-value">{{ average(d).toFixed(0) }}%</span>
            </div>
            <div class="card stat">
              <span class="stat-label">Melhor score</span
              ><span class="stat-value">{{ best(d).toFixed(0) }}%</span>
            </div>
          </section>
          <section class="card">
            <h2>Últimas candidaturas</h2>
            <ul class="list">
              @for (x of d.applications.slice(0, 5); track x.id) {
                <li class="item">
                  <div class="item-main">
                    <span class="item-title">{{ x.title }}</span>
                    <span class="item-sub">Enviada em {{ x.appliedAt | when }}</span>
                  </div>
                  <div class="item-end">
                    <span class="score" [class]="level(x.score)">{{ x.score.toFixed(0) }}%</span>
                    <span class="badge" [class]="badge[x.status]">{{ labels[x.status] }}</span>
                  </div>
                </li>
              } @empty {
                <li class="muted">Nenhuma candidatura ainda.</li>
              }
            </ul>
            <a routerLink="/applications">Ver todas</a>
          </section>
        }
        @if (upcoming(d).length) {
          <section class="card">
            <h2>Próximas entrevistas</h2>
            <ul class="list">
              @for (i of upcoming(d); track i.id) {
                <li class="item">
                  {{ d.analytics ? i.candidateName + ' — ' : '' }}{{ i.jobTitle }} ·
                  {{ i.scheduledAt | when: true }} {{ i.location }}
                  @if (d.analytics) {
                    <button class="btn secondary sm" type="button" (click)="act(i.id, 'complete')">
                      Realizada
                    </button>
                    <button class="btn outline sm" type="button" (click)="act(i.id, 'cancel')">
                      Cancelar
                    </button>
                  }
                </li>
              }
            </ul>
          </section>
        }
      }
    </main>
  `,
})
export class Dashboard {
  protected readonly session = inject(SessionService);
  protected readonly labels = LABELS;
  protected readonly badge = STATUS_BADGE;
  protected readonly level = scoreLevel;
  protected readonly statuses = ['pending', 'reviewed', 'accepted', 'rejected'] as const;
  private readonly api = inject(Api);
  readonly data = signal<Data | null>(null);

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    this.data.set(await this.api.get<Data>('/api/dashboard'));
  }

  peak(a: Analytics): number {
    return Math.max(1, ...a.trend7d.map((p) => p.count));
  }

  average(d: Data): number {
    return d.applications.reduce((sum, a) => sum + a.score, 0) / (d.applications.length || 1);
  }

  best(d: Data): number {
    return Math.max(0, ...d.applications.map((a) => a.score));
  }

  upcoming(d: Data): Interview[] {
    return d.interviews
      .filter((i) => i.status === 'scheduled')
      .sort((a, b) => a.scheduledAt.localeCompare(b.scheduledAt));
  }

  async act(id: number, action: 'complete' | 'cancel'): Promise<void> {
    if (await this.api.post(`/api/interviews/${id}/${action}`)) {
      await this.load();
    }
  }
}
