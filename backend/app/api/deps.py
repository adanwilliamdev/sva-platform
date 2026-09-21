from __future__ import annotations

from collections.abc import AsyncIterator, Awaitable, Callable
from typing import Annotated

from fastapi import Depends, HTTPException, Request
from fastapi.security import OAuth2PasswordBearer
from redis.asyncio import Redis
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import Settings
from app.core.security import decode_token
from app.models import User, UserType

# auto_error=False: as mensagens 401 são geradas aqui (mesmo texto da API original).
oauth2_scheme = OAuth2PasswordBearer(tokenUrl="auth/token", auto_error=False)


def get_settings(request: Request) -> Settings:
    settings: Settings = request.app.state.settings
    return settings


def get_redis(request: Request) -> Redis:
    redis: Redis = request.app.state.redis
    return redis


async def get_db(request: Request) -> AsyncIterator[AsyncSession]:
    async with request.app.state.sessionmaker() as session:
        yield session


SettingsDep = Annotated[Settings, Depends(get_settings)]
RedisDep = Annotated[Redis, Depends(get_redis)]
DbSession = Annotated[AsyncSession, Depends(get_db)]


def _unauthorized(detail: str) -> HTTPException:
    return HTTPException(401, detail, headers={"WWW-Authenticate": "Bearer"})


async def user_from_token(db: AsyncSession, settings: Settings, token: str | None) -> User | None:
    """Resolve o usuário ativo a partir de um JWT (ou ``None``). Usado por REST e WebSocket."""
    if not token:
        return None
    claims = decode_token(token, settings)
    if claims is None:
        return None
    user = await db.scalar(select(User).where(User.username == claims["sub"]))
    return user if user is not None and user.is_active else None


async def get_current_user(
    db: DbSession, settings: SettingsDep, token: Annotated[str | None, Depends(oauth2_scheme)]
) -> User:
    if not token:
        raise _unauthorized("Not authenticated")
    claims = decode_token(token, settings)
    if claims is None:
        raise _unauthorized("Invalid authentication credentials")
    user = await db.scalar(select(User).where(User.username == claims["sub"]))
    if user is None:
        raise _unauthorized("User not found")
    if not user.is_active:
        raise _unauthorized("Inactive user")
    return user


CurrentUser = Annotated[User, Depends(get_current_user)]


def require_role(role: UserType, message: str) -> Callable[[User], Awaitable[User]]:
    """Exige um tipo de usuário (recruiter/candidate); 403 com a mensagem informada."""

    async def dependency(user: CurrentUser) -> User:
        if user.user_type != role:
            raise HTTPException(403, message)
        return user

    return dependency
