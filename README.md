# SVA — Sua Vaga Aqui (Java puro)

Plataforma de recrutamento com score de compatibilidade entre currículo e vaga.
Agora **100% Java, backend e frontend na mesma aplicação**: servidor HTTP do próprio JDK
(`com.sun.net.httpserver`), JDBC direto no PostgreSQL e HTML renderizado no servidor — **sem Spring, sem Node/React, sem JavaScript**.

```bash
docker compose up --build            # http://localhost:8080   (RUN_SEED=true popula dados de demonstração)

# ou, local (Java 21 + Maven + PostgreSQL):
export DB_URL=jdbc:postgresql://localhost:5432/sva_db DB_USER=sva_user DB_PASSWORD=sva_password RUN_SEED=true
mvn package && java -jar target/sva.jar
mvn test                             # matcher (paridade com a referência), segurança, HTTP, views, arquivos
```

Demo (`RUN_SEED=true`): `recrutador` / `123456` (recrutador) e `adan` / `123456` (candidato).

## Dependências (só duas, mais JUnit nos testes)

| Lib | Para quê |
|---|---|
| `org.postgresql:postgresql` | driver JDBC |
| `org.apache.pdfbox:pdfbox` | texto de currículos em PDF (DOCX é lido só com `java.util.zip` + XML do JDK) |

## Organização

| Pacote | Conteúdo |
|---|---|
| `sva.web` | `Server` (HttpServer, CSRF por origem, cabeçalhos/CSP, rate limit), `Router`, `Multipart`, `App` (rotas) |
| `sva.view` | `Views` (todas as páginas em HTML, com escape), `Format` |
| `sva.service` | regras de negócio, upload/extração, notificações (SMTP mínimo próprio) |
| `sva.db` | `Db` (pool JDBC próprio), `Store` (todo o SQL), `Model` (records) |
| `sva.security` | `Passwords` (PBKDF2-SHA256), `Jwt` (HS256 com `javax.crypto`) |
| `sva.matcher` | motor de compatibilidade (TF-IDF + cosseno + fuzzy) — **idêntico ao original** |
| `resources/schema.sql` | schema (mesmas tabelas; `CREATE ... IF NOT EXISTS`, aplicado ao iniciar) |

## Melhorias da v4.1

* **Busca e paginação de vagas** (`/jobs?q=&location=&page=`): título, empresa, descrição, habilidades e local; curingas do `LIKE` são escapados.
* **Detalhe da vaga** (`/jobs/{id}`) com **pré-visualização de compatibilidade**: o candidato escolhe o currículo, vê o score, o feedback, as habilidades que casam (✓) e as que faltam (✗) *antes* de se candidatar.
* **Recrutador** vê a mesma explicação em cada candidatura (habilidades cobertas × faltantes).
* **Retirar candidatura** (bloqueado se aprovada ou se já há entrevista).
* **CSRF de verdade**: token double-submit (`sva_csrf` + campo `_csrf` injetado em todo formulário POST), além da checagem de `Origin`.
* **Sessão deslizante**: o token é renovado quando passa da metade da validade; quem está usando não é deslogado.
* **Regras mais rígidas**: status só avança (`pending → reviewed → accepted/rejected`; aprovado/recusado são finais); entrevista só para candidaturas em análise/aprovadas e com data futura.
* **Menu** mostra o número de mensagens não lidas; **log de acesso** por requisição (método, caminho, status, ms, IP).

## O que mudou em relação à versão Spring + Next.js

* **Sessão**: JWT em cookie `HttpOnly; SameSite=Lax` (+ checagem de `Origin`/`Referer` nos POSTs).
* **Senhas**: PBKDF2-HMAC-SHA256 (JDK). Hashes bcrypt antigos **não** são reconhecidos: recrie os usuários, rode o seed ou redefina as senhas.
* **Redis removido**: rate limit passou a ser em memória (por instância).
* **Chat**: sem WebSocket/JS; a conversa recarrega sozinha a cada 5 s (`meta refresh` num iframe) e abre no fim.
* **API REST/Swagger removidos**: a aplicação é uma só. Resta `GET /health`.
* **Gráficos** do dashboard viram SVG gerado no servidor.
* **Migrações**: sem Flyway; `schema.sql` idempotente (bancos existentes continuam válidos).
