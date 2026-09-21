from __future__ import annotations

from datetime import datetime

from app.schemas.common import ORMModel


class ResumeOut(ORMModel):
    id: int
    user_id: int
    title: str
    skills: str | None
    experience: str | None
    education: str | None
    raw_text: str | None
    file_name: str | None
    created_at: datetime
