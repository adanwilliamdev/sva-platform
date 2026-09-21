#!/bin/sh
# Executado uma vez antes de subir a API (serviço "migrate" do docker compose):
# aplica as migrações do Alembic e, se RUN_SEED=true, popula os dados de demonstração.
set -e

echo "▶ alembic upgrade head"
alembic upgrade head

case "$(echo "${RUN_SEED:-false}" | tr '[:upper:]' '[:lower:]')" in
  1|true|yes|on)
    echo "▶ seed"
    python -m app.seed
    ;;
esac
