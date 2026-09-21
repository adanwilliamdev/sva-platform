from __future__ import annotations

import httpx
import pytest
from sqlalchemy import update
from sqlalchemy.ext.asyncio import create_async_engine
from sqlalchemy.pool import NullPool

from app.core.config import Settings
from app.models import User
from tests.helpers import bearer, register_and_login

PAYLOAD = {
    "email": "novo@teste.com",
    "username": "novo",
    "password": "senha123",
    "full_name": "Novo Usuario",
    "user_type": "candidate",
}


async def test_register_does_not_expose_password(client: httpx.AsyncClient) -> None:
    res = await client.post("/auth/register", json=PAYLOAD)
    assert res.status_code == 200
    body = res.json()
    assert body["username"] == "novo"
    assert body["is_active"] is True
    assert "hashed_password" not in body
    assert "password" not in body


async def test_register_rejects_duplicate_username(client: httpx.AsyncClient) -> None:
    await client.post("/auth/register", json=PAYLOAD)
    res = await client.post("/auth/register", json={**PAYLOAD, "email": "outro@teste.com"})
    assert res.status_code == 400
    assert res.json()["detail"] == "Email or username already registered"


async def test_register_rejects_duplicate_email_case_insensitively(client: httpx.AsyncClient) -> None:
    await client.post("/auth/register", json=PAYLOAD)
    res = await client.post(
        "/auth/register", json={**PAYLOAD, "username": "outro", "email": "NOVO@Teste.com"}
    )
    assert res.status_code == 400


@pytest.mark.parametrize(
    "bad",
    [
        {"user_type": "admin"},
        {"email": "x"},
        {"password": "123"},
        {"password": "é" * 40},  # 80 bytes: acima do limite do bcrypt (72)
        {"username": "   "},
    ],
)
async def test_register_validation_returns_422_with_string_detail(
    client: httpx.AsyncClient, bad: dict
) -> None:
    res = await client.post("/auth/register", json={**PAYLOAD, **bad})
    assert res.status_code == 422
    body = res.json()
    assert isinstance(body["detail"], str)
    assert "Value error" not in body["detail"]
    assert body["errors"]  # lista estruturada continua disponível


async def test_login_with_json_and_oauth2_form(client: httpx.AsyncClient) -> None:
    await client.post("/auth/register", json=PAYLOAD)
    creds = {"username": "novo", "password": "senha123"}
    as_json = await client.post("/auth/login", json=creds)
    as_form = await client.post("/auth/token", data=creds)  # formato OAuth2 (botão Authorize do Swagger)
    for res in (as_json, as_form):
        assert res.status_code == 200
        assert res.json()["token_type"] == "bearer"
        assert res.json()["access_token"]


async def test_wrong_password_and_unknown_user_are_indistinguishable(client: httpx.AsyncClient) -> None:
    await client.post("/auth/register", json=PAYLOAD)
    wrong = await client.post("/auth/login", json={"username": "novo", "password": "errada"})
    unknown = await client.post("/auth/login", json={"username": "fantasma", "password": "errada"})
    assert wrong.status_code == unknown.status_code == 401
    assert wrong.json() == unknown.json() == {"detail": "Incorrect username or password"}


async def test_very_long_password_on_login_is_401_not_500(client: httpx.AsyncClient) -> None:
    await client.post("/auth/register", json=PAYLOAD)
    res = await client.post("/auth/login", json={"username": "novo", "password": "x" * 500})
    assert res.status_code == 401


async def test_me_requires_valid_token(client: httpx.AsyncClient) -> None:
    missing = await client.get("/auth/me")
    assert missing.status_code == 401
    assert missing.json()["detail"] == "Not authenticated"
    invalid = await client.get("/auth/me", headers=bearer("lixo"))
    assert invalid.status_code == 401
    assert invalid.json()["detail"] == "Invalid authentication credentials"


async def test_me_with_valid_token(client: httpx.AsyncClient) -> None:
    token = await register_and_login(client, "meuser", "recruiter")
    res = await client.get("/auth/me", headers=bearer(token))
    assert res.status_code == 200
    assert res.json()["username"] == "meuser"


async def test_expired_token_is_rejected(client: httpx.AsyncClient, settings: Settings) -> None:
    from app.core.security import create_access_token

    await register_and_login(client, "quem", "candidate")
    expired = create_access_token("quem", settings, expires_minutes=-1)
    assert (await client.get("/auth/me", headers=bearer(expired))).status_code == 401


async def test_token_signed_with_another_key_is_rejected(
    client: httpx.AsyncClient, settings: Settings
) -> None:
    from app.core.security import create_access_token

    await register_and_login(client, "quem", "candidate")
    forged = create_access_token(
        "quem", settings.model_copy(update={"secret_key": "outra-chave-" + "x" * 30})
    )
    assert (await client.get("/auth/me", headers=bearer(forged))).status_code == 401


async def test_accepts_bcrypt_hash_generated_by_passlib(
    client: httpx.AsyncClient, settings: Settings
) -> None:
    """Hash de "123456" gerado com passlib 1.7.4 + bcrypt 4.0.1 (a stack da API antiga em Python)."""
    passlib_hash = "$2b$12$Tl7biGO1sTOWyN3Jidkq4eREd.7pWO40Q2cFOfPePDMLH7kTH.ER."
    await client.post("/auth/register", json={**PAYLOAD, "username": "legacy", "email": "legacy@teste.com"})
    engine = create_async_engine(settings.database_url, poolclass=NullPool)
    async with engine.begin() as conn:
        await conn.execute(update(User).where(User.username == "legacy").values(hashed_password=passlib_hash))
    await engine.dispose()

    ok = await client.post("/auth/login", json={"username": "legacy", "password": "123456"})
    bad = await client.post("/auth/login", json={"username": "legacy", "password": "outra"})
    assert ok.status_code == 200
    assert bad.status_code == 401


async def test_inactive_user_cannot_login_or_use_existing_token(
    client: httpx.AsyncClient, settings: Settings
) -> None:
    token = await register_and_login(client, "banido", "candidate")
    engine = create_async_engine(settings.database_url, poolclass=NullPool)
    async with engine.begin() as conn:
        await conn.execute(update(User).where(User.username == "banido").values(is_active=False))
    await engine.dispose()

    assert (await client.get("/auth/me", headers=bearer(token))).status_code == 401
    login = await client.post("/auth/login", json={"username": "banido", "password": "senha123"})
    assert login.status_code == 401
