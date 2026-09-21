"""Hash de senhas (bcrypt) e tokens JWT.

bcrypt gera/valida hashes ``$2a$/$2b$`` — compatíveis com os da versão anterior da API
(bcryptjs/passlib), então senhas já cadastradas continuam válidas.
"""

from __future__ import annotations

import asyncio
from datetime import UTC, datetime, timedelta
from functools import cache
from typing import Any

import bcrypt
import jwt

from app.core.config import Settings

# bcrypt só considera os primeiros 72 bytes da senha.
MAX_PASSWORD_BYTES = 72


def hash_password_sync(plain: str, rounds: int) -> str:
    return bcrypt.hashpw(plain.encode(), bcrypt.gensalt(rounds=rounds)).decode()


def verify_password_sync(plain: str, hashed: str) -> bool:
    try:
        return bcrypt.checkpw(plain.encode(), hashed.encode())
    except ValueError:  # hash malformado ou senha > 72 bytes
        return False


# bcrypt é CPU-bound: roda em thread para não bloquear o event loop.
async def hash_password(plain: str, settings: Settings) -> str:
    return await asyncio.to_thread(hash_password_sync, plain, settings.bcrypt_rounds)


async def verify_password(plain: str, hashed: str) -> bool:
    return await asyncio.to_thread(verify_password_sync, plain, hashed)


@cache
def _dummy_hash(rounds: int) -> str:
    return hash_password_sync("dummy-password", rounds)


async def burn_password_check(settings: Settings, plain: str) -> None:
    """Gasta o mesmo tempo de uma verificação real (evita revelar se o usuário existe)."""
    await verify_password(plain, _dummy_hash(settings.bcrypt_rounds))


def create_access_token(subject: str, settings: Settings, expires_minutes: int | None = None) -> str:
    now = datetime.now(UTC)
    minutes = settings.access_token_expire_minutes if expires_minutes is None else expires_minutes
    payload: dict[str, Any] = {"sub": subject, "iat": now, "exp": now + timedelta(minutes=minutes)}
    return jwt.encode(payload, settings.secret_key, algorithm=settings.jwt_algorithm)


def decode_token(token: str, settings: Settings) -> dict[str, Any] | None:
    """Retorna as claims do token, ou ``None`` se for inválido/expirado."""
    try:
        claims = jwt.decode(token, settings.secret_key, algorithms=[settings.jwt_algorithm])
    except jwt.PyJWTError:
        return None
    return claims if isinstance(claims.get("sub"), str) else None
