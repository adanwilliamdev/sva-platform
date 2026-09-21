from __future__ import annotations

from datetime import datetime

from pydantic import BaseModel

from app.models.enums import ApplicationStatus
from app.schemas.common import EntityId, ORMModel


class ApplicationCreate(BaseModel):
    job_id: EntityId
    resume_id: EntityId


class ApplicationOut(ORMModel):
    id: int
    job_id: int
    resume_id: int
    candidate_id: int
    status: ApplicationStatus
    compatibility_score: float | None
    applied_at: datetime


class MyApplicationOut(ApplicationOut):
    """Candidatura do candidato logado, já com os dados da vaga (evita N+1 no frontend)."""

    job_title: str
    job_company: str
    job_location: str | None


class JobApplicationOut(ApplicationOut):
    """Candidatura vista pelo recrutador dono da vaga."""

    candidate_name: str
