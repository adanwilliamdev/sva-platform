# SVA - Sua Vaga Aqui 🚀

Plataforma de recrutamento com matching inteligente entre candidatos e vagas.
Esta é a versão **React + Next.js + TypeScript + Node.js** do projeto (antes FastAPI + React/CRA).

## Stack

| Camada | Antes | Agora |
|---|---|---|
| Frontend | React 18 (CRA), React Router, JS | **Next.js 16 (App Router)**, React 19, **TypeScript**, Tailwind 3, Recharts |
| Backend | Python, FastAPI | **Node.js 20+**, **Express 5**, **TypeScript** |
| Banco | SQLAlchemy (SQLite / PostgreSQL) | **Kysely** (SQLite / PostgreSQL) |
| Validação | Pydantic | **Zod** |
| Auth | JWT + passlib | JWT (`jsonwebtoken`) + `bcryptjs` |
| Tempo real | python-socketio | **Socket.IO** (agora autenticado) |
| Matching | scikit-learn (TF-IDF) + difflib | TF-IDF e SequenceMatcher portados para TS (mesmos resultados) |
| Testes | pytest | **Vitest + Supertest** (75 testes) |

## Estrutura

```
sva-platform/
├── backend/            API Node.js/Express
│   ├── src/
│   │   ├── routes/         auth, jobs, resumes, applications, chat, interviews, analytics
│   │   ├── services/       aiMatcher (TF-IDF + fuzzy), fileProcessor (PDF/DOCX), notifications
│   │   ├── middleware/     auth (JWT), rateLimit, error
│   │   ├── db.ts           tipos das tabelas + criação do schema (SQLite/Postgres)
│   │   ├── socket.ts       chat em tempo real
│   │   └── seed.ts         dados de demonstração
│   └── tests/
├── frontend/           Next.js (App Router)
│   └── src/
│       ├── app/            páginas (/, /login, /register, /dashboard, /jobs, /post-job, /resume, /applications)
│       ├── components/     Navbar, PrivateRoute, ChatWidget, dashboards
│       ├── context/        AuthContext
│       ├── services/       clientes da API tipados (axios + socket.io)
│       └── types/          tipos compartilhados do contrato da API
└── docker-compose.yml
```

## Como rodar (desenvolvimento)

Requisitos: **Node.js 20.12+** (recomendado 22).

```bash
# 1) dependências
npm run install:all
npm install                      # (raiz: só o "concurrently")

# 2) variáveis de ambiente
cp backend/.env.example backend/.env       # ajuste SECRET_KEY
cp frontend/.env.example frontend/.env.local

# 3) sobe API (:8000) e frontend (:3000) juntos
npm run dev
```

Abra http://localhost:3000. Com `RUN_SEED=true` (padrão do `.env.example`) o banco é populado na primeira execução:

- 👔 Recrutador: `recrutador` / `123456`
- 👨‍💼 Candidato: `adan` / `123456`

Sem `DATABASE_URL`, a API usa **SQLite** em `backend/data/sva.db` (zero configuração). Para PostgreSQL basta definir
`DATABASE_URL=postgresql://user:senha@host:5432/db`; as tabelas são criadas automaticamente na inicialização.

### Produção

```bash
npm run build
npm --prefix backend start     # node dist/server.js
npm --prefix frontend start
```

Ou com Docker (API + frontend + PostgreSQL):

```bash
echo "SECRET_KEY=$(openssl rand -hex 32)" > .env
docker compose up --build
```

> `NEXT_PUBLIC_API_URL` é embutida no bundle do frontend **em tempo de build**. Em produção, ajuste também
> `ALLOWED_ORIGINS` no backend para a URL pública do frontend. Com a API atrás de proxy/load balancer, use `TRUST_PROXY=1`.

## Variáveis de ambiente

**Backend** (`backend/.env`, veja `.env.example`): `PORT`, `SECRET_KEY`, `ACCESS_TOKEN_EXPIRE_MINUTES`, `ALLOWED_ORIGINS`,
`DATABASE_URL`, `RUN_SEED`, `UPLOAD_DIR`, `MAX_UPLOAD_SIZE_MB`, `ALLOWED_RESUME_EXTENSIONS`, `RATE_LIMIT_LOGIN`,
`RATE_LIMIT_DEFAULT`, `TRUST_PROXY`, `NOTIFICATIONS_ENABLED`, `NOTIFICATION_TIMEZONE`, `SMTP_*`.

Em `NODE_ENV=production` a API **não sobe** com a `SECRET_KEY` padrão.

**Frontend** (`frontend/.env.local`): `NEXT_PUBLIC_API_URL` (padrão `http://localhost:8000`).

## API

O contrato JSON (snake_case, erros em `{ "detail": "..." }`) foi mantido, então clientes existentes continuam funcionando.

| Método | Rota | Descrição |
|---|---|---|
| POST | `/auth/register` · `/auth/login` | cadastro / login (aceita JSON, form-urlencoded e multipart) |
| GET | `/auth/me` | usuário logado |
| GET | `/jobs/` | vagas ativas (público; `skip`, `limit`, `active_only`) |
| POST · GET | `/jobs/` · `/jobs/recruiter` · `/jobs/:id` | criar / minhas vagas / detalhe |
| PUT | `/jobs/:id?is_active=0\|1` | encerrar / reabrir vaga |
| POST · GET · DELETE | `/resumes/` · `/resumes/:id` | currículos (multipart, PDF/DOCX) |
| POST | `/applications/` | candidatar-se (calcula o score de compatibilidade) |
| GET | `/applications/my` · `/applications/job/:id` | do candidato / da vaga (recrutador) |
| PUT | `/applications/:id/status?status=` | `pending`, `reviewed`, `accepted`, `rejected` |
| POST · GET | `/chat/conversations/:jobId/start` · `/chat/conversations` | iniciar / listar |
| GET · POST | `/chat/conversations/:id/messages` | histórico / enviar |
| POST · GET · PUT · DELETE | `/interviews/` · `/interviews/my` · `/interviews/:id` | entrevistas |
| GET | `/analytics/recruiter` | métricas do dashboard do recrutador |
| GET | `/health` | healthcheck |

Socket.IO (mesmo servidor, `path: /socket.io/`): conectar com `auth: { token }`; eventos `join_room`, `send_message`, `new_message`.

## Testes

```bash
npm test                                   # SQLite em memória
TEST_DATABASE_URL=postgresql://... npm --prefix backend run test:pg   # contra um Postgres descartável
```

Inclui testes de **paridade com o Python**: 10 cenários de score e 14 pares de matching difuso cujos valores esperados foram
gerados pelo código original (scikit-learn 1.8 / difflib), e um teste de login com hash bcrypt gerado pelo passlib.

## O que mudou em relação à versão Python

Correções de segurança/bugs encontrados durante a conversão (o contrato da API foi preservado; itens marcados com ➕ são adições compatíveis):

- **Chat (Socket.IO) agora exige JWT.** Antes o cliente informava o próprio `sender_id`/`user_id`, permitindo se passar por outro usuário e entrar em qualquer conversa. Agora o remetente vem do token e só participantes entram na sala.
- **Currículos:** um recrutador só lê o currículo de quem se candidatou a uma vaga dele (o comentário do código original dizia isso, mas não era verificado). O candidato só pode se candidatar com o **próprio** currículo. Currículo vinculado a candidaturas não pode ser excluído (409).
- **Validação:** `user_type` restrito a `candidate`/`recruiter`, status de candidatura validado, senha com 6–72 caracteres, candidatura duplicada impedida também por índice único no banco. Vaga encerrada não recebe candidaturas.
- **Rate limit:** o limite padrão (`RATE_LIMIT_DEFAULT`) agora é de fato aplicado (antes só o login era limitado).
- **Chat:** ➕ `POST /chat/conversations/:jobId/start` aceita `{ "candidate_id" }` (antes iniciava sempre com o 1º candidato). O widget recebe mensagens em tempo real (o Socket.IO existia no backend mas o frontend usava só polling).
- **Datas** agora saem em ISO-8601 UTC com `Z` (antes sem fuso, o que gerava horários errados no navegador). Notificações de entrevista usam `NOTIFICATION_TIMEZONE`.
- ➕ `GET /applications/my` já devolve `job_title`, `job_company`, `job_location` (elimina N+1 no frontend); resumes devolvem `file_name`.
- Frontend: token expirado limpa a sessão; `alert()` viraram toasts; a URL da API não está mais fixa (`localhost:8000`) em `fetch` solto.
- Seed usa transação e o matching textual não é mais contaminado pela palavra "None" quando o campo é nulo.

## Limitações / pontos de atenção

- **Sem `/docs` (Swagger).** O FastAPI gerava a documentação automaticamente; aqui a referência é a tabela acima.
- **Banco existente:** o schema é o mesmo (tabelas e colunas), mas datas antigas do SQLAlchemy (sem fuso) e o formato do SQLite exigem uma migração de dados se você quiser reaproveitar um `sva.db` real. As senhas (bcrypt) continuam válidas. Sem dados a migrar, basta subir com banco novo.
- O token JWT fica em `localStorage` (como no original). Para endurecer, o próximo passo natural é cookie `httpOnly` + middleware do Next.
- Rate limit em memória (um processo). Com várias instâncias, use um store compartilhado (ex.: Redis).
- Uploads ficam no disco local (`UPLOAD_DIR`); em hospedagem sem disco persistente, use volume ou storage de objetos.
- Os arquivos Docker foram escritos e o build standalone do Next foi validado, mas a imagem em si não foi construída no ambiente da conversão.
