from __future__ import annotations

from datetime import UTC, datetime

from pydantic import BaseModel, field_validator

from app.models.enums import InterviewStatus
from app.schemas.common import EntityId, ORMModel


def _ensure_aware(value: datetime) -> datetime:
    """Datas sem fuso (ex.: ``2026-09-01T14:00:00``) são interpretadas como UTC."""
    return value.replace(tzinfo=UTC) if value.tzinfo is None else value.astimezone(UTC)


class InterviewCreate(BaseModel):
    application_id: EntityId
    scheduled_at: datetime
    location: str | None = None
    notes: str | None = None

    _aware = field_validator("scheduled_at")(_ensure_aware)


class InterviewUpdate(BaseModel):
    """Atualização parcial: só os campos enviados são alterados (``exclude_unset``)."""

    scheduled_at: datetime | None = None
    location: str | None = None
    notes: str | None = None
    status: InterviewStatus | None = None

    @field_validator("scheduled_at", "status", mode="before")
    @classmethod
    def _not_null(cls, value: object) -> object:
        # `location`/`notes` aceitam null (limpar o campo); estes dois são obrigatórios no banco.
        if value is None:
            raise ValueError("não pode ser nulo")
        return value

    @field_validator("scheduled_at")
    @classmethod
    def _aware(cls, value: datetime | None) -> datetime | None:
        return None if value is None else _ensure_aware(value)


class InterviewOut(ORMModel):
    id: int
    application_id: int
    job_id: int
    candidate_id: int
    recruiter_id: int
    scheduled_at: datetime
    location: str | None
    notes: str | None
    status: InterviewStatus
    created_at: datetime
    job_title: str | None = None
    candidate_name: str | None = None
