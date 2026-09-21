"""Rate limiting (Redis), health checks, cabeçalhos, configuração e migrações."""

from __future__ import annotations

from collections.abc import AsyncIterator
from pathlib import Path

import httpx
import pytest
import pytest_asyncio
from alembic.autogenerate import compare_metadata
from alembic.migration import MigrationContext
from fastapi import FastAPI
from pydantic import ValidationError
from redis.exceptions import ConnectionError as RedisConnectionError
from sqlalchemy.ext.asyncio import create_async_engine
from sqlalchemy.pool import NullPool

import app.models  # noqa: F401
from app.core.config import DEFAULT_SECRET, Settings, parse_rate
from app.db.base import Base
from app.main import create_app
from tests.conftest import make_settings
from tests.helpers import register_and_login


@pytest_asyncio.fixture
async def limited_client(tmp_path: Path) -> AsyncIterator[httpx.AsyncClient]:
    """API com limites baixos: 5 logins/min e 8 requisições/min no total."""
    settings = make_settings(tmp_path, rate_limit_login="5/minute", rate_limit_default="8/minute")
    application = create_app(settings)
    async with application.router.lifespan_context(application):
        transport = httpx.ASGITransport(app=application)
        async with httpx.AsyncClient(transport=transport, base_url="http://test") as http:
            yield http


class TestRateLimit:
    async def test_login_is_limited_to_5_per_minute(self, limited_client: httpx.AsyncClient) -> None:
        creds = {"username": "ninguem", "password": "errada"}
        statuses = [(await limited_client.post("/auth/login", json=creds)).status_code for _ in range(5)]
        assert statuses == [401] * 5
        blocked = await limited_client.post("/auth/login", json=creds)
        assert blocked.status_code == 429
        assert blocked.json()["detail"] == "Rate limit exceeded: 5 per 1 minute"
        assert 1 <= int(blocked.headers["retry-after"]) <= 60

    async def test_default_limit_applies_to_api_routes_but_not_to_health(
        self, limited_client: httpx.AsyncClient
    ) -> None:
        statuses = [(await limited_client.get("/jobs/")).status_code for _ in range(10)]
        assert statuses[:8] == [200] * 8
        assert statuses[8:] == [429, 429]
        assert (await limited_client.get("/health")).status_code == 200  # liveness nunca é limitado

    async def test_limit_is_shared_state_in_redis_not_per_process(self, tmp_path: Path) -> None:
        """Duas instâncias da API compartilham o mesmo contador (o limitador antigo era em memória)."""
        settings = make_settings(tmp_path, rate_limit_default="4/minute")
        first, second = create_app(settings), create_app(settings)
        async with (
            first.router.lifespan_context(first),
            second.router.lifespan_context(second),
            httpx.AsyncClient(transport=httpx.ASGITransport(app=first), base_url="http://test") as a,
            httpx.AsyncClient(transport=httpx.ASGITransport(app=second), base_url="http://test") as b,
        ):
            assert [(await a.get("/jobs/")).status_code for _ in range(3)] == [200] * 3
            assert (await b.get("/jobs/")).status_code == 200  # 4ª requisição no total
            assert (await b.get("/jobs/")).status_code == 429
            assert (await a.get("/jobs/")).status_code == 429

    async def test_fails_open_when_redis_is_down(self, app: FastAPI, client: httpx.AsyncClient) -> None:
        async def broken(*_: object, **__: object) -> None:
            raise RedisConnectionError("redis fora do ar")

        app.state.rate_limiter.hit = broken
        assert (await client.get("/jobs/")).status_code == 200


class TestHealth:
    async def test_root_and_liveness(self, client: httpx.AsyncClient) -> None:
        assert (await client.get("/")).json() == {"message": "Welcome to SVA - Sua Vaga Aqui API"}
        assert (await client.get("/health")).json() == {"status": "healthy"}

    async def test_readiness_checks_database_and_redis(self, client: httpx.AsyncClient) -> None:
        res = await client.get("/health/ready")
        assert res.status_code == 200
        assert res.json() == {"status": "healthy", "checks": {"database": "ok", "redis": "ok"}}

    async def test_readiness_reports_503_when_redis_is_down(
        self, app: FastAPI, client: httpx.AsyncClient
    ) -> None:
        async def broken() -> None:
            raise RedisConnectionError("redis fora do ar")

        app.state.redis.ping = broken
        res = await client.get("/health/ready")
        assert res.status_code == 503
        assert res.json()["checks"] == {"database": "ok", "redis": "error"}


async def test_security_headers_and_cors(client: httpx.AsyncClient) -> None:
    res = await client.get("/health")
    assert res.headers["x-content-type-options"] == "nosniff"
    assert res.headers["x-frame-options"] == "DENY"

    preflight = await client.options(
        "/jobs/",
        headers={"Origin": "http://localhost:3000", "Access-Control-Request-Method": "POST"},
    )
    assert preflight.headers["access-control-allow-origin"] == "http://localhost:3000"
    denied = await client.options(
        "/jobs/", headers={"Origin": "https://evil.example", "Access-Control-Request-Method": "POST"}
    )
    assert "access-control-allow-origin" not in denied.headers


async def test_unknown_route_returns_json_404(client: httpx.AsyncClient) -> None:
    res = await client.get("/nao-existe")
    assert res.status_code == 404
    assert res.json() == {"detail": "Not Found"}


async def test_full_flow_reflects_data_across_users(client: httpx.AsyncClient) -> None:
    """Sanidade: dados gravados via uma requisição ficam visíveis em outra (commit efetivo)."""
    token = await register_and_login(client, "persistido", "candidate")
    again = await client.post("/auth/login", json={"username": "persistido", "password": "senha123"})
    assert again.status_code == 200
    assert token


class TestSettings:
    def test_parse_rate(self) -> None:
        rate = parse_rate("5/minute")
        assert (rate.limit, rate.window_seconds) == (5, 60)
        assert parse_rate("100 / hours").window_seconds == 3600
        for bad in ("", "5", "five/minute", "5/decade"):
            with pytest.raises(ValueError, match="rate limit"):
                parse_rate(bad)

    def test_production_refuses_the_default_secret(self) -> None:
        with pytest.raises(ValidationError, match="SECRET_KEY"):
            Settings(_env_file=None, environment="production", secret_key=DEFAULT_SECRET)
        Settings(_env_file=None, environment="production", secret_key="uma-chave-forte-" + "x" * 32)

    def test_database_url_is_normalized_to_asyncpg(self) -> None:
        for url in ("postgres://u:p@h/db", "postgresql://u:p@h/db"):
            assert Settings(_env_file=None, database_url=url).database_url == "postgresql+asyncpg://u:p@h/db"

    def test_comma_separated_lists_from_env(self, monkeypatch: pytest.MonkeyPatch) -> None:
        monkeypatch.setenv("ALLOWED_ORIGINS", "https://a.com, https://b.com")
        monkeypatch.setenv("ALLOWED_RESUME_EXTENSIONS", "pdf, .DOCX")
        settings = Settings(_env_file=None)
        assert settings.allowed_origins == ["https://a.com", "https://b.com"]
        assert settings.allowed_resume_extensions == [".pdf", ".docx"]

    def test_invalid_rate_limit_fails_fast(self) -> None:
        with pytest.raises(ValidationError):
            Settings(_env_file=None, rate_limit_login="muitas")


async def test_models_match_migrations(settings: Settings) -> None:
    """Se alguém alterar um modelo e esquecer a migração, este teste falha."""
    engine = create_async_engine(settings.database_url, poolclass=NullPool)
    try:
        async with engine.connect() as conn:
            diff = await conn.run_sync(
                lambda sync_conn: compare_metadata(
                    MigrationContext.configure(sync_conn, opts={"compare_type": True}), Base.metadata
                )
            )
    finally:
        await engine.dispose()
    assert diff == [], f"modelos e migrações divergem: {diff}"
