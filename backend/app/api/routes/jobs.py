from __future__ import annotations

from typing import Annotated

from fastapi import APIRouter, Depends, HTTPException, Path, Query
from sqlalchemy import select

from app.api.deps import CurrentUser, DbSession, require_role
from app.models import Job, User, UserType
from app.schemas.common import PG_MAX_INT, MessageResponse
from app.schemas.job import JobCreate, JobOut

router = APIRouter(prefix="/jobs", tags=["jobs"])

JobId = Annotated[int, Path(gt=0, le=PG_MAX_INT)]


@router.post("/", response_model=JobOut)
async def create_job(
    data: JobCreate,
    db: DbSession,
    recruiter: Annotated[User, Depends(require_role(UserType.RECRUITER, "Only recruiters can post jobs"))],
) -> Job:
    job = Job(**data.model_dump(), recruiter_id=recruiter.id, is_active=True)
    db.add(job)
    await db.commit()
    return job


@router.get("/", response_model=list[JobOut])
async def list_jobs(
    db: DbSession,
    skip: Annotated[int, Query(ge=0)] = 0,
    limit: Annotated[int, Query(ge=1, le=500)] = 100,
    active_only: bool = True,
) -> list[Job]:
    """Listagem pública de vagas."""
    stmt = select(Job).order_by(Job.id).offset(skip).limit(limit)
    if active_only:
        stmt = stmt.where(Job.is_active.is_(True))
    return list((await db.scalars(stmt)).all())


# Precisa vir antes de "/{job_id}"
@router.get("/recruiter", response_model=list[JobOut])
async def list_recruiter_jobs(
    db: DbSession,
    recruiter: Annotated[User, Depends(require_role(UserType.RECRUITER, "Only recruiters can access"))],
) -> list[Job]:
    return list(
        (await db.scalars(select(Job).where(Job.recruiter_id == recruiter.id).order_by(Job.id))).all()
    )


@router.get("/{job_id}", response_model=JobOut)
async def get_job(job_id: JobId, db: DbSession, _: CurrentUser) -> Job:
    job = await db.get(Job, job_id)
    if job is None:
        raise HTTPException(404, "Job not found")
    return job


@router.put("/{job_id}", response_model=MessageResponse)
async def set_job_status(job_id: JobId, is_active: bool, db: DbSession, user: CurrentUser) -> MessageResponse:
    """Encerra (``is_active=0``) ou reabre (``is_active=1``) uma vaga."""
    job = await db.get(Job, job_id)
    if job is None:
        raise HTTPException(404, "Job not found")
    if job.recruiter_id != user.id:
        raise HTTPException(403, "Not authorized")

    job.is_active = is_active
    await db.commit()
    return MessageResponse(message=f"Vaga {'reativada' if is_active else 'encerrada'} com sucesso")
