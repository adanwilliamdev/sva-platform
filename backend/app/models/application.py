from __future__ import annotations

from datetime import datetime

from sqlalchemy import Float, ForeignKey, UniqueConstraint, func
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base, utcnow
from app.models.enums import ApplicationStatus, enum_column


class Application(Base):
    __tablename__ = "applications"
    # Impede candidatura duplicada mesmo em requisições concorrentes.
    __table_args__ = (UniqueConstraint("job_id", "candidate_id", name="uq_applications_job_candidate"),)

    id: Mapped[int] = mapped_column(primary_key=True)
    job_id: Mapped[int] = mapped_column(ForeignKey("jobs.id"))
    candidate_id: Mapped[int] = mapped_column(ForeignKey("users.id"), index=True)
    # RESTRICT: apagar um currículo já usado em candidatura é bloqueado (ver DELETE /resumes/{id}).
    resume_id: Mapped[int] = mapped_column(ForeignKey("resumes.id", ondelete="RESTRICT"), index=True)
    status: Mapped[ApplicationStatus] = mapped_column(
        enum_column(ApplicationStatus, "application_status"),
        default=ApplicationStatus.PENDING,
        server_default=ApplicationStatus.PENDING.value,
    )
    compatibility_score: Mapped[float | None] = mapped_column(Float)
    applied_at: Mapped[datetime] = mapped_column(default=utcnow, server_default=func.now())
