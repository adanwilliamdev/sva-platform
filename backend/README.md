# SVA — API

FastAPI + SQLAlchemy 2 (async) + Alembic, sobre PostgreSQL e Redis. Veja o [README principal](../README.md) para visão geral, API e variáveis de ambiente.

```bash
uv sync                                  # instala dependências (inclui as de desenvolvimento)
uv run alembic upgrade head              # migrações
uv run python -m app.seed                # dados de demonstração
uv run uvicorn app.main:app --reload     # http://localhost:8000/docs
uv run pytest                            # precisa de PostgreSQL (banco sva_test) e Redis
uv run ruff check . && uv run mypy app
```

Nova migração após alterar um modelo: `uv run alembic revision --autogenerate -m "descrição"`
(o teste `test_models_match_migrations` falha se você esquecer).

## Organização

| Pasta | Conteúdo |
|---|---|
| `app/api/routes` | Endpoints (um arquivo por recurso) e `deps.py` (sessão, usuário atual, papéis) |
| `app/core` | Configuração, JWT/bcrypt, rate limit (Redis), handlers de erro, middlewares |
| `app/models` / `app/schemas` | Tabelas SQLAlchemy / contratos Pydantic |
| `app/services` | Matching (TF-IDF + cosseno + fuzzy), arquivos, e-mail, regras do chat |
| `app/realtime` | WebSockets locais + Redis Pub/Sub |
