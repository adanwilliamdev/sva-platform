from __future__ import annotations

from datetime import datetime
from typing import Annotated

from pydantic import BaseModel, EmailStr, StringConstraints, field_validator

from app.core.security import MAX_PASSWORD_BYTES
from app.models.enums import UserType
from app.schemas.common import ORMModel


class UserCreate(BaseModel):
    email: EmailStr
    username: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=64)]
    full_name: Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=200)]
    password: str
    user_type: UserType

    @field_validator("email")
    @classmethod
    def _lowercase_email(cls, value: str) -> str:
        return value.lower()

    @field_validator("password")
    @classmethod
    def _check_password(cls, value: str) -> str:
        if len(value) < 6:
            raise ValueError("a senha deve ter pelo menos 6 caracteres")
        if len(value.encode()) > MAX_PASSWORD_BYTES:  # bcrypt só considera os primeiros 72 bytes
            raise ValueError(f"a senha deve ter no máximo {MAX_PASSWORD_BYTES} bytes")
        return value


class LoginRequest(BaseModel):
    username: Annotated[str, StringConstraints(min_length=1)]
    password: Annotated[str, StringConstraints(min_length=1)]


class Token(BaseModel):
    access_token: str
    token_type: str = "bearer"  # noqa: S105


class UserOut(ORMModel):
    id: int
    email: str
    username: str
    full_name: str
    user_type: UserType
    is_active: bool
    created_at: datetime
