.PHONY: help infra dev-api dev-web migrate seed test test-api test-web lint up down

help:            ## lista os comandos
	@grep -E '^[a-z-]+:.*##' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  %-10s %s\n", $$1, $$2}'

infra:           ## sobe só PostgreSQL e Redis (para desenvolvimento local)
	docker compose up -d db redis

migrate:         ## aplica as migrações do banco
	cd backend && uv run alembic upgrade head

seed:            ## popula dados de demonstração (recrutador/123456 e adan/123456)
	cd backend && uv run python -m app.seed

dev-api:         ## API com reload em http://localhost:8000
	cd backend && uv run uvicorn app.main:app --reload

dev-web:         ## frontend em http://localhost:3000
	cd frontend && npm run dev

test-api:        ## testes do backend (precisa de PostgreSQL e Redis; ver README)
	cd backend && uv run pytest

test-web:        ## testes do frontend
	cd frontend && npm test

test: test-api test-web

lint:            ## ruff + mypy + eslint + tsc
	cd backend && uv run ruff check . && uv run mypy app
	cd frontend && npm run lint && npm run typecheck

up:              ## stack completa em containers
	docker compose up --build

down:
	docker compose down
