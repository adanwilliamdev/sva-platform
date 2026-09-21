"""Fixtures: PostgreSQL e Redis reais (nada de mocks) + schema criado pelas migrações do Alembic.

Variáveis (com padrões para o ambiente local/CI):
    TEST_DATABASE_URL  postgresql+asyncpg://postgres:postgres@127.0.0.1:5432/sva_test
    TEST_REDIS_URL     redis://127.0.0.1:6379/15
O banco de teste é APAGADO a cada execução; por segurança o nome precisa conter "test".
"""

from __future__ import annotations

import asyncio
import os
from collections.abc import AsyncIterator, Coroutine
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from typing import Any

import httpx
import pytest
import pytest_asyncio
from alembic.config import Config
from fastapi import FastAPI
from redis.asyncio import Redis
from sqlalchemy import text
from sqlalchemy.ext.asyncio import create_async_engine
from sqlalchemy.pool import NullPool

from alembic import command
from app.core.config import Settings
from app.main import create_app

BACKEND_DIR = Path(__file__).resolve().parents[1]
TEST_DATABASE_URL = os.environ.get(
    "TEST_DATABASE_URL", "postgresql+asyncpg://postgres:postgres@127.0.0.1:5432/sva_test"
)
TEST_REDIS_URL = os.environ.get("TEST_REDIS_URL", "redis://127.0.0.1:6379/15")

TABLES = "users, jobs, resumes, applications, conversations, messages, interviews"


def run_sync(coro: Coroutine[Any, Any, Any]) -> Any:
    """Executa uma corrotina num event loop próprio (numa thread), fora do loop do pytest."""
    with ThreadPoolExecutor(max_workers=1) as pool:
        return pool.submit(asyncio.run, coro).result()


def make_settings(upload_dir: Path, **overrides: Any) -> Settings:
    values: dict[str, Any] = {
        "environment": "test",
        "secret_key": "test-secret-key-with-at-least-32-bytes-ok",
        "bcrypt_rounds": 4,  # testes rápidos
        "database_url": TEST_DATABASE_URL,
        "redis_url": TEST_REDIS_URL,
        "db_null_pool": True,  # cada requisição abre a própria conexão: sem estado preso a um loop
        "upload_dir": upload_dir,
        "notifications_enabled": False,
        "rate_limit_login": "1000/minute",  # os testes fazem muitos logins; o limite tem teste próprio
        "rate_limit_default": "100000/minute",
        "_env_file": None,  # ignora o .env local
    }
    values.update(overrides)
    return Settings(**values)


@pytest.fixture(scope="session")
def settings(tmp_path_factory: pytest.TempPathFactory) -> Settings:
    return make_settings(tmp_path_factory.mktemp("uploads"))


@pytest.fixture(scope="session", autouse=True)
def migrated_database(settings: Settings) -> None:
    """Recria o schema e o aplica com `alembic upgrade head` (exercita as migrações de verdade)."""
    assert "test" in settings.database_url.rsplit("/", 1)[-1], "recuso apagar um banco que não é de teste"

    async def reset() -> None:
        engine = create_async_engine(settings.database_url, poolclass=NullPool)
        async with engine.begin() as conn:
            await conn.execute(text("DROP SCHEMA public CASCADE"))
            await conn.execute(text("CREATE SCHEMA public"))
        await engine.dispose()

    run_sync(reset())
    cfg = Config(str(BACKEND_DIR / "alembic.ini"))
    cfg.set_main_option("sqlalchemy.url", settings.database_url)
    command.upgrade(cfg, "head")


@pytest.fixture(autouse=True)
def clean_state(settings: Settings, migrated_database: None) -> None:
    """Zera tabelas (com ids reiniciando em 1) e o Redis antes de cada teste."""

    async def clean() -> None:
        engine = create_async_engine(settings.database_url, poolclass=NullPool)
        async with engine.begin() as conn:
            await conn.execute(text(f"TRUNCATE {TABLES} RESTART IDENTITY CASCADE"))
        await engine.dispose()
        redis = Redis.from_url(settings.redis_url)
        await redis.flushdb()
        await redis.aclose()

    run_sync(clean())


@pytest_asyncio.fixture
async def app(settings: Settings) -> AsyncIterator[FastAPI]:
    application = create_app(settings)
    async with application.router.lifespan_context(application):
        yield application


@pytest_asyncio.fixture
async def client(app: FastAPI) -> AsyncIterator[httpx.AsyncClient]:
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://test") as http:
        yield http
