import { Component, DestroyRef, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Api, When } from '../shared';
import { SessionService } from '../session/session.service';

interface Conversation {
  id: number;
  jobTitle: string;
  otherName: string;
  lastMessage: string | null;
  lastMessageTime: string | null;
  unread: number;
}

interface Messages {
  messages: { id: number; mine: boolean; message: string; createdAt: string }[];
  olderThan: number;
}

@Component({
  selector: 'app-chat',
  imports: [FormsModule, RouterLink, When],
  template: `
    <main class="container">
      <h1>Mensagens</h1>
      <div class="chat">
        <aside class="card chat-list">
          @for (c of conversations(); track c.id) {
            <a class="conv" [class.active]="c.id === current" [routerLink]="['/chat', c.id]">
              <strong>{{ c.otherName }}</strong>
              @if (c.unread) {
                <span class="badge b-warning">{{ c.unread }}</span>
              }
              <span class="job small muted">{{ c.jobTitle }}</span>
              <span class="last small muted"
                >{{ c.lastMessage?.slice(0, 60) }} {{ c.lastMessageTime | when: true }}</span
              >
            </a>
          } @empty {
            <p class="muted small">Nenhuma conversa ainda.</p>
          }
        </aside>
        @if (current) {
          <section class="card chat-body">
            <div class="scroller">
              <div class="msgs">
                @if (before) {
                  <button class="btn ghost sm" type="button" (click)="history(0)">
                    Voltar às mais recentes
                  </button>
                }
                @if (chat(); as data) {
                  @if (data.olderThan) {
                    <button class="btn ghost sm" type="button" (click)="history(data.olderThan)">
                      Ver mensagens anteriores
                    </button>
                  }
                  @for (m of data.messages; track m.id) {
                    <div class="msg" [class.me]="m.mine">
                      {{ m.message }}<span class="t">{{ m.createdAt | when: true }}</span>
                    </div>
                  } @empty {
                    <p class="muted small center">Nenhuma mensagem ainda. Diga olá!</p>
                  }
                }
              </div>
            </div>
            <form class="cluster nowrap" (ngSubmit)="send()">
              <input
                name="text"
                [(ngModel)]="text"
                maxlength="5000"
                placeholder="Digite sua mensagem"
                autocomplete="off"
                required
              />
              <button class="btn" type="submit">Enviar</button>
            </form>
          </section>
        } @else {
          <section class="card empty"><p class="muted">Selecione uma conversa</p></section>
        }
      </div>
    </main>
  `,
})
export class Chat {
  private readonly api = inject(Api);
  private readonly session = inject(SessionService);
  readonly conversations = signal<Conversation[]>([]);
  readonly chat = signal<Messages | null>(null);
  current = 0;
  before = 0;
  text = '';

  constructor() {
    const sub = inject(ActivatedRoute).paramMap.subscribe((p) => {
      this.current = Number(p.get('id')) || 0;
      this.before = 0;
      this.chat.set(null);
      void this.refresh().then(() => this.session.load().catch(() => undefined));
    });
    // atualiza as mensagens a cada 5 segundos
    const timer = setInterval(() => void this.refresh(), 5000);
    inject(DestroyRef).onDestroy(() => {
      clearInterval(timer);
      sub.unsubscribe();
    });
  }

  async refresh(): Promise<void> {
    const id = this.current;
    if (id) {
      const params: Record<string, number> = this.before ? { before: this.before } : {};
      const data = await this.api.get<Messages>(`/api/chat/${id}/messages`, params);
      if (id === this.current) {
        this.chat.set(data);
      }
    }
    this.conversations.set((await this.api.get<Conversation[]>('/api/chat')) ?? []);
  }

  history(before: number): void {
    this.before = before;
    void this.refresh();
  }

  async send(): Promise<void> {
    if (!this.text.trim()) {
      return;
    }
    if (await this.api.post(`/api/chat/${this.current}/send`, { message: this.text })) {
      this.text = '';
      this.api.notice.set(null);
      this.history(0);
    }
  }
}
