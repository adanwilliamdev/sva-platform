# 💼 SVA — Sua Vaga Aqui

### Plataforma inteligente de recrutamento

Plataforma de recrutamento que conecta **candidatos e recrutadores**, oferecendo gerenciamento de vagas, currículos, candidaturas, entrevistas, métricas e comunicação em tempo real.

O sistema calcula automaticamente um **score de compatibilidade entre candidatos e vagas**, auxiliando o processo de triagem e seleção.

## ✨ Funcionalidades

* 👤 Autenticação e controle de acesso
* 💼 Criação e gerenciamento de vagas
* 📄 Upload e gerenciamento de currículos
* 🎯 Score de compatibilidade entre currículo e vaga
* 📋 Gerenciamento de candidaturas
* 💬 Chat em tempo real entre candidatos e recrutadores
* 📅 Agendamento de entrevistas
* 📊 Analytics para recrutadores
* 🔔 Comunicação via WebSocket
* 🛡️ Rate limiting distribuído com Redis
* ❤️ Health checks da aplicação e infraestrutura
* 📱 Interface responsiva

## 🛠️ Stack

### Frontend

<p>
  <img src="https://img.shields.io/badge/Next.js%2016-000000?style=for-the-badge&logo=next.js&logoColor=white" />
  <img src="https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white" />
  <img src="https://img.shields.io/badge/Tailwind%20CSS%204-06B6D4?style=for-the-badge&logo=tailwindcss&logoColor=white" />
  <img src="https://img.shields.io/badge/shadcn%2Fui-000000?style=for-the-badge" />
  <img src="https://img.shields.io/badge/TanStack%20Query%20v5-FF4154?style=for-the-badge&logo=reactquery&logoColor=white" />
  <img src="https://img.shields.io/badge/React%20Hook%20Form-EC5990?style=for-the-badge&logo=reacthookform&logoColor=white" />
  <img src="https://img.shields.io/badge/Zod-3E67B1?style=for-the-badge" />
  <img src="https://img.shields.io/badge/Recharts-22B5BF?style=for-the-badge" />
</p>

### Backend

<p>
  <img src="https://img.shields.io/badge/Python%203.12-3776AB?style=for-the-badge&logo=python&logoColor=white" />
  <img src="https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&logo=fastapi&logoColor=white" />
  <img src="https://img.shields.io/badge/Pydantic%20v2-E92063?style=for-the-badge&logo=pydantic&logoColor=white" />
  <img src="https://img.shields.io/badge/SQLAlchemy%202-D71F00?style=for-the-badge&logo=sqlalchemy&logoColor=white" />
  <img src="https://img.shields.io/badge/Alembic-2F2F2F?style=for-the-badge" />
  <img src="https://img.shields.io/badge/PyJWT-3776AB?style=for-the-badge&logo=python&logoColor=white" />
  <img src="https://img.shields.io/badge/bcrypt-338?style=for-the-badge" />
</p>

### Infraestrutura

<p>
  <img src="https://img.shields.io/badge/PostgreSQL%2016-4169E1?style=for-the-badge&logo=postgresql&logoColor=white" />
  <img src="https://img.shields.io/badge/Redis%207-DC382D?style=for-the-badge&logo=redis&logoColor=white" />
  <img src="https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white" />
  <img src="https://img.shields.io/badge/WebSocket-010101?style=for-the-badge&logo=websocket&logoColor=white" />
</p>

## 🏗️ Arquitetura

```text
┌─────────────────────────────────────────────────────┐
│                     Frontend                        │
│ Next.js · TypeScript · Tailwind · shadcn/ui        │
│              TanStack Query · Zod                   │
└────────────────────────┬────────────────────────────┘
                         │
                  REST · JSON · WebSocket
                         │
                         ▼
┌─────────────────────────────────────────────────────┐
│                     Backend                         │
│ Python · FastAPI · Pydantic · SQLAlchemy            │
│              Alembic · WebSocket                    │
└────────────────────┬────────────────┬───────────────┘
                     │                │
                     ▼                ▼
              ┌─────────────┐  ┌─────────────┐
              │ PostgreSQL  │  │    Redis    │
              │    Dados    │  │ Rate Limit  │
              │             │  │  + Pub/Sub  │
              └─────────────┘  └─────────────┘
```

## 🎯 Matching de candidatos

O SVA calcula um score de compatibilidade entre **currículos e vagas**, permitindo identificar a aderência entre os requisitos da oportunidade e as informações apresentadas pelo candidato.

Esse mecanismo integra o fluxo de recrutamento da plataforma e pode ser utilizado como apoio à triagem de candidaturas.

## 💬 Chat em tempo real

A comunicação entre candidatos e recrutadores utiliza **WebSocket nativo**, com Redis Pub/Sub para distribuição de eventos entre múltiplas instâncias da API.

Fluxo simplificado:

```text
Cliente
   │
   │ WebSocket
   ▼
API Instance A
   │
   │ Redis Pub/Sub
   ▼
Redis
   │
   ▼
API Instance B
   │
   │ WebSocket
   ▼
Cliente
```

### Protocolo

A primeira mensagem enviada pelo cliente deve autenticar a conexão:

```json
{
  "type": "auth",
  "token": "<jwt>"
}
```

Resposta:

```json
{
  "type": "ready",
  "user_id": 1
}
```

Envio de mensagem:

```json
{
  "type": "send_message",
  "conversation_id": 7,
  "message": "Olá",
  "request_id": "x"
}
```

Confirmação:

```json
{
  "type": "ack",
  "request_id": "x",
  "id": 42
}
```

Novo evento:

```json
{
  "type": "new_message",
  "id": 42,
  "conversation_id": 7,
  "sender_id": 1,
  "sender_name": "...",
  "message": "Olá"
}
```

Também são suportados:

```json
{
  "type": "ping"
}
```

```json
{
  "type": "pong"
}
```

Códigos de encerramento:

| Código | Descrição                                  |
| ------ | ------------------------------------------ |
| `4401` | Token inválido ou expirado                 |
| `4403` | Origem não permitida                       |
| `4408` | Autenticação não realizada dentro do prazo |

Se o WebSocket estiver indisponível, o frontend retorna ao polling periódico para manter as mensagens atualizadas.

## 🚀 Como executar

### Docker Compose

Configure o ambiente:

```bash
cp .env.example .env
```

Suba a aplicação:

```bash
docker compose up --build
```

O serviço de migration executa automaticamente:

```bash
alembic upgrade head
```

### Acessos

| Serviço  | URL                        |
| -------- | -------------------------- |
| Frontend | http://localhost:3000      |
| API      | http://localhost:8000      |
| Swagger  | http://localhost:8000/docs |

### Usuários de demonstração

Com `RUN_SEED=true`, são criadas contas para demonstração:

```text
Recrutador
E-mail: recrutador
Senha: 123456

Candidato
E-mail: adan
Senha: 123456
```

## 💻 Desenvolvimento local

### Requisitos

* Python 3.12+
* Node.js 22+
* [uv](https://docs.astral.sh/uv/)
* Docker

PostgreSQL e Redis são executados via Docker.

### Infraestrutura

```bash
make infra
```

Os serviços ficam disponíveis localmente nas portas:

```text
PostgreSQL → 5432
Redis      → 6379
```

### Backend

Configure o ambiente:

```bash
cp backend/.env.example backend/.env
```

Execute migrations e seed:

```bash
make migrate seed
```

Inicie a API:

```bash
make dev-api
```

API:

```text
http://localhost:8000
```

### Frontend

```bash
cd frontend
cp .env.example .env.local
npm install
```

Inicie o frontend:

```bash
make dev-web
```

Aplicação:

```text
http://localhost:3000
```

## 🧪 Testes

### Backend

```bash
make test-api
```

O backend possui **130 testes**, utilizando PostgreSQL e Redis reais.

### Frontend

```bash
make test-web
```

São executados testes unitários e testes de contrato quando `E2E_API_URL` está configurada.

### Lint e validação

```bash
make lint
```

Inclui:

* Ruff
* Mypy strict
* ESLint
* TypeScript

### Teste de contrato

Com a API em execução:

```bash
E2E_API_URL=http://localhost:8000 npm --prefix frontend test
```

O teste utiliza o cliente HTTP e o `ChatSocket` reais da aplicação.

## 🔌 API

A API utiliza REST com JSON para operações convencionais e WebSocket para comunicação em tempo real.

### Autenticação

| Recurso | Endpoints             |
| ------- | --------------------- |
| Auth    | `POST /auth/register` |
| Auth    | `POST /auth/login`    |
| Auth    | `POST /auth/token`    |
| Auth    | `GET /auth/me`        |

### Vagas

| Recurso | Endpoints             |
| ------- | --------------------- |
| Vagas   | `POST /jobs/`         |
| Vagas   | `GET /jobs/`          |
| Vagas   | `GET /jobs/recruiter` |
| Vagas   | `GET /jobs/{id}`      |
| Vagas   | `PUT /jobs/{id}`      |

### Currículos

| Recurso    | Endpoints              |
| ---------- | ---------------------- |
| Currículos | `POST /resumes/`       |
| Currículos | `GET /resumes/`        |
| Currículos | `GET /resumes/{id}`    |
| Currículos | `DELETE /resumes/{id}` |

Formatos aceitos:

```text
PDF
DOCX
```

### Candidaturas

| Recurso      | Endpoints                       |
| ------------ | ------------------------------- |
| Candidaturas | `POST /applications/`           |
| Candidaturas | `GET /applications/my`          |
| Candidaturas | `GET /applications/job/{id}`    |
| Candidaturas | `PUT /applications/{id}/status` |

### Chat

| Recurso   | Endpoints                                 |
| --------- | ----------------------------------------- |
| Conversas | `POST /chat/conversations/{job_id}/start` |
| Conversas | `GET /chat/conversations`                 |
| Mensagens | `GET /chat/conversations/{id}/messages`   |
| Mensagens | `POST /chat/conversations/{id}/messages`  |

### Entrevistas

| Recurso     | Endpoints                 |
| ----------- | ------------------------- |
| Entrevistas | `POST /interviews/`       |
| Entrevistas | `GET /interviews/my`      |
| Entrevistas | `PUT /interviews/{id}`    |
| Entrevistas | `DELETE /interviews/{id}` |

### Analytics e saúde

```text
GET /analytics/recruiter
GET /health
GET /health/ready
```

O endpoint `/health` verifica a disponibilidade da aplicação.

O endpoint `/health/ready` verifica as dependências de infraestrutura, incluindo PostgreSQL e Redis.

## 🔐 Segurança

* JWT para autenticação
* Hash de senhas com bcrypt
* Rate limiting distribuído com Redis
* Controle de origem para REST e WebSocket
* Usuários inativos não podem autenticar
* Validação de configurações sensíveis em produção
* Constraints únicas para evitar registros duplicados
* Proteção contra duplicidade concorrente de candidaturas
* Uma conversa por combinação de vaga, candidato e recrutador

Em produção, a API recusa inicialização caso `SECRET_KEY` utilize o valor padrão.

## ⚙️ Variáveis de ambiente

### Backend

Arquivo:

```text
backend/.env.example
```

Principais variáveis:

| Variável             | Padrão                     | Descrição                  |
| -------------------- | -------------------------- | -------------------------- |
| `ENVIRONMENT`        | `development`              | Ambiente de execução       |
| `SECRET_KEY`         | —                          | Chave utilizada pelo JWT   |
| `DATABASE_URL`       | PostgreSQL local           | Conexão com PostgreSQL     |
| `REDIS_URL`          | `redis://localhost:6379/0` | Conexão com Redis          |
| `ALLOWED_ORIGINS`    | `localhost:3000`           | CORS e origem do WebSocket |
| `RATE_LIMIT_LOGIN`   | `5/minute`                 | Limite de login por IP     |
| `RATE_LIMIT_DEFAULT` | `100/minute`               | Limite padrão por IP       |
| `SMTP_HOST`          | vazio                      | Servidor SMTP              |

Para gerar uma chave segura:

```bash
openssl rand -hex 32
```

Atrás de um proxy reverso, configure `FORWARDED_ALLOW_IPS` para que o rate limiting consiga identificar corretamente o IP do cliente.

### Frontend

Arquivo:

```text
frontend/.env.example
```

A variável `NEXT_PUBLIC_API_URL` é incorporada ao bundle durante o build e deve apontar para a URL da API acessível pelo navegador.

## 🗄️ Banco de dados

O PostgreSQL armazena:

* Usuários
* Vagas
* Currículos
* Candidaturas
* Conversas
* Mensagens
* Entrevistas
* Métricas

O Alembic gerencia as migrations:

```bash
alembic upgrade head
```

## ⚡ Redis

O Redis é utilizado para:

* Rate limiting distribuído
* Pub/Sub do chat
* Comunicação entre instâncias da API

Cada usuário possui um canal lógico no Redis:

```text
sva:user:<id>
```

Isso permite que eventos publicados por uma instância sejam entregues aos sockets conectados em outras instâncias.

## 📈 Escalabilidade

A arquitetura permite executar múltiplas instâncias da API.

O Redis atua como camada compartilhada para:

```text
                 ┌──────────────┐
                 │    Redis     │
                 │              │
                 │ Rate Limit   │
                 │ Pub/Sub      │
                 └──────┬───────┘
                        │
             ┌──────────┴──────────┐
             ▼                     ▼
      ┌─────────────┐       ┌─────────────┐
      │ API         │       │ API         │
      │ Instance 1  │       │ Instance 2  │
      └─────────────┘       └─────────────┘
```

Mensagens podem ser recebidas por usuários conectados em qualquer instância da aplicação.

## 📁 Estrutura

```text
sva/
├── backend/
│   ├── app/
│   │   ├── api/
│   │   ├── core/
│   │   ├── db/
│   │   ├── models/
│   │   ├── schemas/
│   │   ├── services/
│   │   └── realtime/
│   │
│   ├── alembic/
│   └── tests/
│
├── frontend/
│   ├── src/
│   │   ├── app/
│   │   ├── api/
│   │   ├── components/
│   │   ├── providers/
│   │   ├── lib/
│   │   └── types/
│   │
│   └── tests/
│
├── docker-compose.yml
├── Makefile
└── .github/
    └── workflows/
        └── ci.yml
```

## 📄 Licença

Este projeto foi desenvolvido para fins de estudo, portfólio e demonstração de uma plataforma moderna de recrutamento.
