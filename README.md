# 🚀 SVA — Sua Vaga Aqui

Plataforma de recrutamento com **matching inteligente entre candidatos e vagas**, desenvolvida para conectar empresas e profissionais de forma eficiente.

O sistema oferece gerenciamento de vagas, currículos, candidaturas, entrevistas, comunicação em tempo real e análise de compatibilidade entre candidatos e oportunidades.

## 🛠️ Stack

| Camada         | Tecnologia                                               |
| -------------- | -------------------------------------------------------- |
| Frontend       | Next.js 16, React 19, TypeScript, Tailwind CSS, Recharts |
| Backend        | Node.js, Express 5, TypeScript                           |
| Banco de dados | SQLite / PostgreSQL                                      |
| Query Builder  | Kysely                                                   |
| Validação      | Zod                                                      |
| Autenticação   | JWT, jsonwebtoken, bcryptjs                              |
| Tempo real     | Socket.IO                                                |
| Matching       | TF-IDF + SequenceMatcher                                 |
| Testes         | Vitest + Supertest                                       |
| Infraestrutura | Docker + Docker Compose                                  |

## ✨ Funcionalidades

* 👤 Cadastro e autenticação de usuários
* 💼 Criação e gerenciamento de vagas
* 📄 Upload e gerenciamento de currículos
* 🤖 Matching entre candidatos e vagas
* 📊 Score de compatibilidade
* 📝 Gerenciamento de candidaturas
* 💬 Chat em tempo real
* 📅 Agendamento e gerenciamento de entrevistas
* 📈 Dashboard com métricas para recrutadores
* 🔐 Autenticação baseada em JWT
* 🛡️ Rate limiting
* 📎 Suporte a currículos PDF e DOCX
* 🔔 Sistema de notificações
* 🐳 Execução com Docker

## 📁 Estrutura do projeto

```text
sva-platform/
├── backend/
│   ├── src/
│   │   ├── routes/
│   │   │   ├── auth
│   │   │   ├── jobs
│   │   │   ├── resumes
│   │   │   ├── applications
│   │   │   ├── chat
│   │   │   ├── interviews
│   │   │   └── analytics
│   │   ├── services/
│   │   │   ├── aiMatcher
│   │   │   ├── fileProcessor
│   │   │   └── notifications
│   │   ├── middleware/
│   │   │   ├── auth
│   │   │   ├── rateLimit
│   │   │   └── error
│   │   ├── db.ts
│   │   ├── socket.ts
│   │   └── seed.ts
│   └── tests/
│
├── frontend/
│   └── src/
│       ├── app/
│       ├── components/
│       ├── context/
│       ├── services/
│       └── types/
│
└── docker-compose.yml
```

## ⚙️ Requisitos

* **Node.js 20.12+**
* **Node.js 22+ recomendado**
* npm
* Docker e Docker Compose

## 🚀 Como executar

### Desenvolvimento

Instale todas as dependências:

```bash
npm run install:all
```

Configure as variáveis de ambiente:

```bash
cp backend/.env.example backend/.env
cp frontend/.env.example frontend/.env.local
```

Configure principalmente a chave de autenticação:

```env
SECRET_KEY=your-secret-key
```

Inicie backend e frontend:

```bash
npm run dev
```

A aplicação estará disponível em:

```text
http://localhost:3000
```

A API será executada em:

```text
http://localhost:8000
```

### Dados de demonstração

Com `RUN_SEED=true`, o banco será populado automaticamente com dados de demonstração.

**Recrutador**

```text
Usuário: recrutador
Senha: 123456
```

**Candidato**

```text
Usuário: adan
Senha: 123456
```

## 🗄️ Banco de dados

Sem `DATABASE_URL`, a aplicação utiliza SQLite:

```text
backend/data/sva.db
```

Para utilizar PostgreSQL, configure:

```env
DATABASE_URL=postgresql://user:senha@host:5432/db
```

As tabelas são criadas automaticamente durante a inicialização.

## 🐳 Docker

Para executar a aplicação completa com Docker:

```bash
echo "SECRET_KEY=$(openssl rand -hex 32)" > .env
docker compose up --build
```

O ambiente inclui:

* Frontend Next.js
* API Node.js
* PostgreSQL

## 🏗️ Produção

Gerar os builds:

```bash
npm run build
```

Iniciar a API:

```bash
npm --prefix backend start
```

Iniciar o frontend:

```bash
npm --prefix frontend start
```

Configure as variáveis de ambiente de produção:

```env
NEXT_PUBLIC_API_URL=https://api.example.com
ALLOWED_ORIGINS=https://app.example.com
TRUST_PROXY=1
```

> `NEXT_PUBLIC_API_URL` é incorporada ao bundle do frontend durante o processo de build.

## 🔐 Variáveis de ambiente

### Backend

```env
PORT
SECRET_KEY
ACCESS_TOKEN_EXPIRE_MINUTES
ALLOWED_ORIGINS
DATABASE_URL
RUN_SEED
UPLOAD_DIR
MAX_UPLOAD_SIZE_MB
ALLOWED_RESUME_EXTENSIONS
RATE_LIMIT_LOGIN
RATE_LIMIT_DEFAULT
TRUST_PROXY
NOTIFICATIONS_ENABLED
NOTIFICATION_TIMEZONE
SMTP_HOST
SMTP_PORT
SMTP_USER
SMTP_PASSWORD
```

### Frontend

```env
NEXT_PUBLIC_API_URL=http://localhost:8000
```

Em produção, utilize uma `SECRET_KEY` segura e mantenha credenciais fora do controle de versão.

## 🔌 API

### Autenticação

| Método | Endpoint         | Descrição           |
| ------ | ---------------- | ------------------- |
| `POST` | `/auth/register` | Cadastro            |
| `POST` | `/auth/login`    | Login               |
| `GET`  | `/auth/me`       | Usuário autenticado |

### Vagas

| Método | Endpoint          | Descrição                 |
| ------ | ----------------- | ------------------------- |
| `GET`  | `/jobs/`          | Lista vagas               |
| `POST` | `/jobs/`          | Cria uma vaga             |
| `GET`  | `/jobs/recruiter` | Lista vagas do recrutador |
| `GET`  | `/jobs/:id`       | Detalhes da vaga          |
| `PUT`  | `/jobs/:id`       | Atualiza status da vaga   |

### Currículos

| Método   | Endpoint       | Descrição          |
| -------- | -------------- | ------------------ |
| `POST`   | `/resumes/`    | Envia currículo    |
| `GET`    | `/resumes/:id` | Consulta currículo |
| `DELETE` | `/resumes/:id` | Remove currículo   |

Formatos suportados:

```text
PDF
DOCX
```

### Candidaturas

| Método | Endpoint                   | Descrição                 |
| ------ | -------------------------- | ------------------------- |
| `POST` | `/applications/`           | Cria candidatura          |
| `GET`  | `/applications/my`         | Candidaturas do candidato |
| `GET`  | `/applications/job/:id`    | Candidatos de uma vaga    |
| `PUT`  | `/applications/:id/status` | Atualiza status           |

Status disponíveis:

```text
pending
reviewed
accepted
rejected
```

### Chat

| Método | Endpoint                           | Descrição       |
| ------ | ---------------------------------- | --------------- |
| `POST` | `/chat/conversations/:jobId/start` | Inicia conversa |
| `GET`  | `/chat/conversations`              | Lista conversas |
| `GET`  | `/chat/conversations/:id/messages` | Histórico       |
| `POST` | `/chat/conversations/:id/messages` | Envia mensagem  |

### Entrevistas

| Método   | Endpoint          | Descrição           |
| -------- | ----------------- | ------------------- |
| `POST`   | `/interviews/`    | Cria entrevista     |
| `GET`    | `/interviews/my`  | Lista entrevistas   |
| `GET`    | `/interviews/:id` | Consulta entrevista |
| `PUT`    | `/interviews/:id` | Atualiza entrevista |
| `DELETE` | `/interviews/:id` | Remove entrevista   |

### Analytics

```text
GET /analytics/recruiter
```

Retorna métricas utilizadas no dashboard do recrutador.

### Health Check

```text
GET /health
```

Retorna o estado da API.

## 🤖 Matching inteligente

O sistema calcula a compatibilidade entre candidatos e vagas utilizando:

* TF-IDF
* Similaridade textual
* Comparação de competências
* Informações profissionais
* Descrição da vaga
* Experiência e qualificações

O resultado é apresentado como um **score de compatibilidade**, auxiliando o recrutador na análise dos candidatos.

## 💬 Comunicação em tempo real

O chat utiliza **Socket.IO** para comunicação em tempo real.

Endpoint:

```text
/socket.io/
```

Autenticação:

```javascript
{
  auth: {
    token: "JWT_TOKEN"
  }
}
```

Principais eventos:

```text
join_room
send_message
new_message
```

## 🔒 Segurança

O sistema implementa:

* Autenticação JWT
* Hash de senhas com bcrypt
* Autorização por tipo de usuário
* Proteção de rotas privadas
* Rate limiting
* Validação de dados com Zod
* Controle de acesso a currículos
* Controle de acesso às conversas
* Proteção contra candidaturas duplicadas
* Restrição de candidaturas para vagas encerradas
* Validação de uploads
* Controle de tamanho dos arquivos

## 🧪 Testes

Executar todos os testes:

```bash
npm test
```

Os testes utilizam SQLite em memória.

Para executar os testes utilizando PostgreSQL:

```bash
TEST_DATABASE_URL=postgresql://... npm --prefix backend run test:pg
```

A suíte cobre:

* Autenticação
* Usuários
* Vagas
* Currículos
* Candidaturas
* Matching
* Chat
* Entrevistas
* Analytics
* Validações
* Controle de acesso
* Cenários de segurança

## 📱 Frontend

O frontend utiliza **Next.js App Router** e possui páginas para:

```text
/
├── login
├── register
├── dashboard
├── jobs
├── post-job
├── resume
└── applications
```

A aplicação possui componentes reutilizáveis para:

* Navegação
* Autenticação
* Dashboards
* Chat
* Formulários
* Listagens
* Notificações

## ⚠️ Considerações

### JWT

O token de autenticação é armazenado no `localStorage`.

Para ambientes que exigem maior nível de segurança, uma evolução possível é utilizar cookies `httpOnly` com proteção adequada contra CSRF.

### Rate Limiting

O rate limiting utiliza armazenamento em memória.

Em ambientes com múltiplas instâncias, recomenda-se utilizar um armazenamento compartilhado, como Redis.

### Uploads

Os currículos são armazenados localmente através de `UPLOAD_DIR`.

Em ambientes sem armazenamento persistente, recomenda-se utilizar um volume persistente ou serviço de armazenamento de objetos.

## 📌 Status

🚧 **Em desenvolvimento**

Projeto desenvolvido para demonstrar conhecimentos em:

* Next.js
* React
* TypeScript
* Node.js
* Express
* PostgreSQL
* SQLite
* REST APIs
* JWT
* Socket.IO
* Algoritmos de matching
* Upload e processamento de arquivos
* Docker
* Testes automatizados
* Segurança de aplicações web
* Arquitetura full stack
