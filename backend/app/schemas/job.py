from __future__ import annotations

from datetime import datetime

from pydantic import BaseModel

from app.schemas.common import ORMModel, RequiredText


class JobCreate(BaseModel):
    title: RequiredText
    company: RequiredText
    description: RequiredText
    requirements: str | None = None
    skills_required: str | None = None
    location: str | None = None
    salary_range: str | None = None


class JobOut(ORMModel):
    id: int
    recruiter_id: int
    title: str
    company: str
    description: str
    requirements: str | None
    skills_required: str | None
    location: str | None
    salary_range: str | None
    is_active: bool
    created_at: datetime
