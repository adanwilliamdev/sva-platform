.PHONY: help infra dev-api dev-web seed test test-api test-web lint up down

help:            ## lista os comandos
	@grep -E '^[a-z-]+:.*##' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  %-10s %s\n", $$1, $$2}'

infra:           ## sobe só PostgreSQL e Redis (para desenvolvimento local)
	docker compose up -d db redis

seed:            ## sobe a API uma vez com dados de demonstração (recrutador/123456 e adan/123456)
	cd backend && RUN_SEED=true mvn spring-boot:run

dev-api:         ## API em http://localhost:8000 (Swagger em /docs); migrações automáticas (Flyway)
	cd backend && mvn spring-boot:run

dev-web:         ## frontend em http://localhost:3000
	cd frontend && npm run dev

test-api:        ## testes do backend (integração usa Testcontainers: precisa de Docker)
	cd backend && mvn test

test-web:        ## testes do frontend
	cd frontend && npm test

test: test-api test-web

lint:            ## compilação com -Xlint + eslint + tsc
	cd backend && mvn -q compile
	cd frontend && npm run lint && npm run typecheck

up:              ## stack completa em containers
	docker compose up --build

down:
	docker compose down
