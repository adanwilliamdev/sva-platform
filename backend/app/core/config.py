"""Configuração da aplicação, lida de variáveis de ambiente (e de um .env opcional)."""

from __future__ import annotations

import re
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path
from typing import Annotated, Literal

from pydantic import field_validator, model_validator
from pydantic_settings import BaseSettings, NoDecode, SettingsConfigDict

DEFAULT_SECRET = "troque_por_um_segredo_forte_e_unico"  # noqa: S105

_RATE_RE = re.compile(r"^\s*(\d+)\s*/\s*(second|minute|hour|day)s?\s*$", re.IGNORECASE)
_UNIT_SECONDS = {"second": 1, "minute": 60, "hour": 3600, "day": 86_400}


@dataclass(frozen=True, slots=True)
class RateLimit:
    """Limite de requisições por janela fixa (ex.: ``5/minute``)."""

    limit: int
    window_seconds: int
    spec: str

    @property
    def description(self) -> str:
        """Texto usado na mensagem de erro 429 (ex.: ``5 per 1 minute``)."""
        return self.spec.replace("/", " per 1 ")


def parse_rate(spec: str) -> RateLimit:
    """Converte ``"5/minute"`` em :class:`RateLimit`."""
    match = _RATE_RE.match(spec)
    if not match:
        raise ValueError(f'Formato de rate limit inválido: "{spec}" (use ex.: 5/minute)')
    unit = match.group(2).lower()
    return RateLimit(int(match.group(1)), _UNIT_SECONDS[unit], f"{match.group(1)}/{unit}")


def _split_csv(value: object) -> object:
    if isinstance(value, str):
        return [item.strip() for item in value.split(",") if item.strip()]
    return value


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
        env_ignore_empty=True,
    )

    environment: Literal["development", "test", "production"] = "development"

    # --- Segurança / Auth ---
    secret_key: str = DEFAULT_SECRET
    jwt_algorithm: Literal["HS256"] = "HS256"
    access_token_expire_minutes: int = 30
    bcrypt_rounds: int = 12
    allowed_origins: Annotated[list[str], NoDecode] = [
        "http://localhost:3000",
        "http://127.0.0.1:3000",
    ]

    # --- Infra ---
    database_url: str = "postgresql+asyncpg://sva_user:sva_password@localhost:5432/sva_db"
    db_pool_size: int = 10
    db_max_overflow: int = 10
    db_null_pool: bool = False  # usado nos testes (evita compartilhar conexões entre event loops)
    redis_url: str = "redis://localhost:6379/0"

    # --- Upload de currículos ---
    upload_dir: Path = Path("./uploads")
    max_upload_size_mb: int = 5
    allowed_resume_extensions: Annotated[list[str], NoDecode] = [".pdf", ".docx"]

    # --- Rate limiting (formato "N/second|minute|hour|day") ---
    rate_limit_login: str = "5/minute"
    rate_limit_default: str = "100/minute"

    # --- Notificações por e-mail ---
    notifications_enabled: bool = True
    notification_timezone: str = "America/Sao_Paulo"
    smtp_host: str | None = None
    smtp_port: int = 587
    smtp_user: str | None = None
    smtp_password: str | None = None
    smtp_from: str = "no-reply@sva-platform.local"

    # --- Seed (usado pelo script de pré-início / `python -m app.seed`) ---
    run_seed: bool = False

    @field_validator("allowed_origins", mode="before")
    @classmethod
    def _parse_origins(cls, value: object) -> object:
        return _split_csv(value)

    @field_validator("allowed_resume_extensions", mode="before")
    @classmethod
    def _parse_extensions(cls, value: object) -> object:
        items = _split_csv(value)
        if isinstance(items, list):
            return [
                str(e).strip().lower() if str(e).strip().startswith(".") else f".{str(e).strip().lower()}"
                for e in items
            ]
        return items

    @field_validator("database_url")
    @classmethod
    def _normalize_database_url(cls, value: str) -> str:
        # Plataformas de deploy costumam entregar "postgres://" ou "postgresql://".
        return re.sub(r"^postgres(ql)?://", "postgresql+asyncpg://", value)

    @field_validator("rate_limit_login", "rate_limit_default")
    @classmethod
    def _validate_rate(cls, value: str) -> str:
        parse_rate(value)
        return value

    @model_validator(mode="after")
    def _assert_production_safe(self) -> Settings:
        """Recusa subir em produção com a chave JWT padrão (que é pública no repositório)."""
        if self.environment == "production" and self.secret_key == DEFAULT_SECRET:
            raise ValueError("SECRET_KEY padrão detectada em produção. Defina um SECRET_KEY forte e único.")
        return self

    @property
    def login_limit(self) -> RateLimit:
        return parse_rate(self.rate_limit_login)

    @property
    def default_limit(self) -> RateLimit:
        return parse_rate(self.rate_limit_default)

    @property
    def max_upload_bytes(self) -> int:
        return self.max_upload_size_mb * 1024 * 1024


@lru_cache
def get_settings() -> Settings:
    return Settings()
