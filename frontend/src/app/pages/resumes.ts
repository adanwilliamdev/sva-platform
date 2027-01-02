import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Api, Resume, When } from '../shared';

@Component({
  selector: 'app-resumes',
  imports: [FormsModule, RouterLink, When],
  template: `
    <main class="container">
      <h1>Meus Currículos</h1>
      <div class="split">
        <section class="card">
          <h2>Novo currículo</h2>
          <form class="form" (ngSubmit)="save()">
            <label>Título <input name="title" [(ngModel)]="form.title" required /></label>
            <label
              >Habilidades (separadas por vírgula) <input name="skills" [(ngModel)]="form.skills"
            /></label>
            <label
              >Experiência (uma por linha)
              <textarea name="experience" rows="4" [(ngModel)]="form.experience"></textarea>
            </label>
            <label
              >Formação (uma por linha)
              <textarea name="education" rows="3" [(ngModel)]="form.education"></textarea>
            </label>
            <label>Arquivo (PDF ou DOCX) <input #file type="file" accept=".pdf,.docx" /></label>
            <button class="btn" type="submit">Salvar currículo</button>
          </form>
        </section>
        <section class="stack">
          @for (r of list(); track r.id) {
            <article class="card">
              <h3 class="card-title">{{ r.title }}</h3>
              <p class="muted small">Criado em {{ r.createdAt | when }} {{ r.fileName }}</p>
              <ul class="chips">
                @for (s of r.skills; track s) {
                  <li>
                    <span class="badge b-muted">{{ s }}</span>
                  </li>
                }
              </ul>
              <div class="card-foot">
                <a class="btn secondary sm" [routerLink]="['/resumes', r.id]">Ver</a>
                <button class="btn danger sm" type="button" (click)="remove(r.id)">Excluir</button>
              </div>
            </article>
          } @empty {
            <p class="card empty">
              Nenhum currículo ainda. Use o formulário para criar o primeiro.
            </p>
          }
        </section>
      </div>
    </main>
  `,
})
export class Resumes {
  private readonly api = inject(Api);
  private readonly file = viewChild.required<ElementRef<HTMLInputElement>>('file');
  readonly list = signal<Resume[]>([]);
  form = { title: '', skills: '', experience: '', education: '' };

  constructor() {
    void this.load();
  }

  async load(): Promise<void> {
    this.list.set((await this.api.get<Resume[]>('/api/resumes')) ?? []);
  }

  async save(): Promise<void> {
    const body = new FormData();
    Object.entries(this.form).forEach(([k, v]) => body.append(k, v));
    const file = this.file().nativeElement.files?.[0];
    if (file) {
      body.append('file', file);
    }
    if (await this.api.post('/api/resumes', body)) {
      this.form = { title: '', skills: '', experience: '', education: '' };
      this.file().nativeElement.value = '';
      await this.load();
    }
  }

  async remove(id: number): Promise<void> {
    if (await this.api.post(`/api/resumes/${id}/delete`)) {
      await this.load();
    }
  }
}

@Component({
  selector: 'app-resume-detail',
  imports: [When],
  template: `
    <main class="container medium">
      <p><button class="btn ghost sm" type="button" (click)="back()">← Voltar</button></p>
      @if (resume(); as r) {
        <article class="card">
          <h1>{{ r.title }}</h1>
          <p class="muted">{{ r.owner }} · Criado em {{ r.createdAt | when }}</p>
          @if (r.fileName) {
            <a class="btn outline sm" [href]="'/api/resumes/' + r.id + '/file'"
              >Baixar {{ r.fileName }}</a
            >
          }
          <ul class="chips">
            @for (s of r.skills; track s) {
              <li>
                <span class="badge b-muted">{{ s }}</span>
              </li>
            }
          </ul>
          @if (r.experience.length) {
            <h2>Experiência</h2>
            <ul class="bullets">
              @for (x of r.experience; track $index) {
                <li>{{ x }}</li>
              }
            </ul>
          }
          @if (r.education.length) {
            <h2>Formação</h2>
            <ul class="bullets">
              @for (x of r.education; track $index) {
                <li>{{ x }}</li>
              }
            </ul>
          }
          @if (r.text) {
            <h2>Texto do currículo</h2>
            <pre class="text">{{ r.text.slice(0, 6000) }}</pre>
          }
        </article>
      }
    </main>
  `,
})
export class ResumeDetail {
  readonly resume = signal<Resume | null>(null);

  constructor() {
    const id = inject(ActivatedRoute).snapshot.paramMap.get('id');
    void inject(Api)
      .get<Resume>(`/api/resumes/${id}`)
      .then((r) => this.resume.set(r));
  }

  back(): void {
    history.back();
  }
}
