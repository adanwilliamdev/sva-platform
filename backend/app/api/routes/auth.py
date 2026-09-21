from __future__ import annotations

from typing import Annotated

from fastapi import APIRouter, Depends, HTTPException
from fastapi.security import OAuth2PasswordRequestForm
from sqlalchemy import or_, select
from sqlalchemy.exc import IntegrityError

from app.api.deps import CurrentUser, DbSession, SettingsDep
from app.core.rate_limit import login_rate_limit
from app.core.security import burn_password_check, create_access_token, hash_password, verify_password
from app.models import User
from app.schemas.user import LoginRequest, Token, UserCreate, UserOut

router = APIRouter(prefix="/auth", tags=["auth"])

DUPLICATE = "Email or username already registered"


@router.post("/register", response_model=UserOut)
async def register(data: UserCreate, db: DbSession, settings: SettingsDep) -> User:
    existing = await db.scalar(
        select(User.id).where(or_(User.email == data.email, User.username == data.username)).limit(1)
    )
    if existing is not None:
        raise HTTPException(400, DUPLICATE)

    user = User(
        email=data.email,
        username=data.username,
        full_name=data.full_name,
        user_type=data.user_type,
        hashed_password=await hash_password(data.password, settings),
    )
    db.add(user)
    try:
        await db.commit()
    except IntegrityError as exc:  # corrida entre duas requisições com o mesmo e-mail/usuário
        await db.rollback()
        raise HTTPException(400, DUPLICATE) from exc
    return user


async def _authenticate(db: DbSession, settings: SettingsDep, username: str, password: str) -> Token:
    user = await db.scalar(select(User).where(User.username == username))
    if user is None:
        await burn_password_check(settings, password)  # mesmo tempo de resposta com/sem usuário
        raise HTTPException(401, "Incorrect username or password")
    if not await verify_password(password, user.hashed_password):
        raise HTTPException(401, "Incorrect username or password")
    if not user.is_active:
        raise HTTPException(401, "Inactive user")
    return Token(access_token=create_access_token(user.username, settings))


@router.post("/login", response_model=Token, dependencies=[Depends(login_rate_limit)])
async def login(data: LoginRequest, db: DbSession, settings: SettingsDep) -> Token:
    """Login com JSON: ``{"username": "...", "password": "..."}``."""
    return await _authenticate(db, settings, data.username, data.password)


@router.post("/token", response_model=Token, dependencies=[Depends(login_rate_limit)], include_in_schema=True)
async def login_form(
    form: Annotated[OAuth2PasswordRequestForm, Depends()], db: DbSession, settings: SettingsDep
) -> Token:
    """Login no formato OAuth2 (form-urlencoded). É o endpoint usado pelo botão *Authorize* do Swagger."""
    return await _authenticate(db, settings, form.username, form.password)


@router.get("/me", response_model=UserOut)
async def me(user: CurrentUser) -> User:
    return user
