from __future__ import annotations

from datetime import UTC, datetime, timedelta
from typing import Annotated

from fastapi import APIRouter, Depends
from sqlalchemy import Date, cast, func, select

from app.api.deps import DbSession, require_role
from app.models import Application, ApplicationStatus, Job, User, UserType
from app.schemas.analytics import (
    JobSummary,
    RecruiterAnalytics,
    StatusBreakdown,
    TopCandidate,
    TrendPoint,
)
from app.services.ai_matcher import round2

router = APIRouter(prefix="/analytics", tags=["analytics"])


@router.get("/recruiter", response_model=RecruiterAnalytics)
async def recruiter_analytics(
    db: DbSession,
    recruiter: Annotated[
        User, Depends(require_role(UserType.RECRUITER, "Only recruiters can access analytics"))
    ],
) -> RecruiterAnalytics:
    """Dashboard consolidado do recrutador em uma única chamada (agregações feitas no banco)."""
    # --- vagas + contagem/média de candidaturas por vaga ---
    job_rows = (
        await db.execute(
            select(
                Job.id,
                Job.title,
                Job.company,
                Job.is_active,
                func.count(Application.id),
                func.coalesce(func.avg(func.coalesce(Application.compatibility_score, 0)), 0),
            )
            .outerjoin(Application, Application.job_id == Job.id)
            .where(Job.recruiter_id == recruiter.id)
            .group_by(Job.id)
            .order_by(func.count(Application.id).desc(), Job.id)
        )
    ).all()
    jobs = [
        JobSummary(
            job_id=job_id,
            title=title,
            company=company,
            is_active=is_active,
            applications=int(count),
            avg_score=round2(float(avg)),
        )
        for job_id, title, company, is_active, count, avg in job_rows
    ]

    # --- status e score médio ---
    own_jobs = select(Job.id).where(Job.recruiter_id == recruiter.id)
    status_rows = (
        await db.execute(
            select(Application.status, func.count())
            .where(Application.job_id.in_(own_jobs))
            .group_by(Application.status)
        )
    ).all()
    counts = {status: int(n) for status, n in status_rows}
    total_applications = sum(counts.values())
    accepted = counts.get(ApplicationStatus.ACCEPTED, 0)

    avg_score = await db.scalar(
        select(func.avg(Application.compatibility_score)).where(Application.job_id.in_(own_jobs))
    )

    # --- tendência dos últimos 7 dias (datas em UTC) ---
    today = datetime.now(UTC).date()
    first_day = today - timedelta(days=6)
    day_column = cast(func.timezone("UTC", Application.applied_at), Date)
    trend_rows = (
        await db.execute(
            select(day_column, func.count())
            .where(Application.job_id.in_(own_jobs), day_column >= first_day)
            .group_by(day_column)
        )
    ).all()
    per_day = {day: int(n) for day, n in trend_rows}
    trend = [
        TrendPoint(date=(day := first_day + timedelta(days=i)).isoformat(), count=per_day.get(day, 0))
        for i in range(7)
    ]

    # --- melhores candidaturas ---
    top_rows = (
        await db.execute(
            select(Application, User.full_name, Job.title)
            .join(Job, Job.id == Application.job_id)
            .outerjoin(User, User.id == Application.candidate_id)
            .where(Job.recruiter_id == recruiter.id)
            .order_by(func.coalesce(Application.compatibility_score, 0).desc(), Application.id)
            .limit(5)
        )
    ).all()
    top_candidates = [
        TopCandidate(
            application_id=app.id,
            candidate_name=name or f"Candidato #{app.candidate_id}",
            job_title=title,
            job_id=app.job_id,
            status=app.status,
            compatibility_score=app.compatibility_score or 0,
        )
        for app, name, title in top_rows
    ]

    return RecruiterAnalytics(
        total_jobs=len(jobs),
        active_jobs=sum(1 for j in jobs if j.is_active),
        total_applications=total_applications,
        approval_rate=round2(accepted / total_applications * 100) if total_applications else 0,
        avg_compatibility_score=round2(float(avg_score)) if avg_score is not None else 0,
        status_breakdown=StatusBreakdown(
            pending=counts.get(ApplicationStatus.PENDING, 0),
            reviewed=counts.get(ApplicationStatus.REVIEWED, 0),
            accepted=accepted,
            rejected=counts.get(ApplicationStatus.REJECTED, 0),
        ),
        applications_trend_7d=trend,
        top_jobs=jobs[:5],
        top_candidates=top_candidates,
        jobs=jobs,
    )
