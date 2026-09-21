from __future__ import annotations

from datetime import datetime

from sqlalchemy import ForeignKey, String, Text, func, true
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, utcnow


class Job(Base):
    __tablename__ = "jobs"

    id: Mapped[int] = mapped_column(primary_key=True)
    recruiter_id: Mapped[int] = mapped_column(ForeignKey("users.id"), index=True)
    title: Mapped[str] = mapped_column(String(255))
    company: Mapped[str] = mapped_column(String(255))
    description: Mapped[str] = mapped_column(Text)
    # Guardados como texto: lista JSON (`["Python", "SQL"]`) ou texto livre/CSV. O matcher aceita ambos.
    requirements: Mapped[str | None] = mapped_column(Text)
    skills_required: Mapped[str | None] = mapped_column(Text)
    location: Mapped[str | None] = mapped_column(String(255))
    salary_range: Mapped[str | None] = mapped_column(String(255))
    is_active: Mapped[bool] = mapped_column(default=True, server_default=true(), index=True)
    created_at: Mapped[datetime] = mapped_column(default=utcnow, server_default=func.now())
