# SVA — API (Java)

Spring Boot 3.3 · Java 21 · JPA/Hibernate · Flyway · PostgreSQL · Redis · WebSocket nativo.
Porte fiel da API FastAPI original: **mesmos endpoints, JSON, mensagens de erro e protocolo WebSocket**, então o frontend funciona sem alterações.

```bash
mvn spring-boot:run                 # http://localhost:8000  (Swagger em /docs)
mvn test                            # unit + integração (Testcontainers: precisa de Docker)
RUN_SEED=true mvn spring-boot:run   # popula dados de demonstração
```

## Organização

| Pacote | Conteúdo |
|---|---|
| `web` | Controllers (um por recurso), filtros (cabeçalhos, rate limit), tratamento de erros `{"detail": ...}` |
| `security` | JWT (HS256), `@CurrentUser`, verificação de papéis |
| `service` | Regras de negócio, notificações por e-mail (eventos assíncronos), arquivos PDF/DOCX |
| `matcher` | Motor de compatibilidade (TF-IDF + cosseno + fuzzy), sem dependências |
| `realtime` | WebSocket `/ws` + Redis Pub/Sub (`sva:user:<id>`) |
| `domain` / `repository` / `dto` | Entidades JPA, Spring Data, contratos JSON |
| `resources/db/migration` | Migrações Flyway |

## Diferenças em relação à versão Python

* Banco via JDBC: `DB_URL`, `DB_USER`, `DB_PASSWORD` (no lugar de `DATABASE_URL`). Demais variáveis iguais.
* `SECRET_KEY` precisa ter ao menos 32 caracteres (exigência do HS256).
* Migrações pelo Flyway, aplicadas na inicialização. Bancos criados pelo Alembic são reconhecidos (baseline na V1).
* Seed roda dentro da própria API com `RUN_SEED=true` (não há mais serviço `migrate`).
