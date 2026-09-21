from __future__ import annotations

from typing import Annotated

from fastapi import APIRouter, BackgroundTasks, Depends, HTTPException, Path
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError

from app.api.deps import CurrentUser, DbSession, SettingsDep, require_role
from app.models import Application, ApplicationStatus, Job, Resume, User, UserType
from app.schemas.application import (
    ApplicationCreate,
    ApplicationOut,
    JobApplicationOut,
    MyApplicationOut,
)
from app.schemas.common import PG_MAX_INT, MessageResponse
from app.services import notifications
from app.services.ai_matcher import JobData, ResumeData, calculate_compatibility

router = APIRouter(prefix="/applications", tags=["applications"])

EntityPath = Annotated[int, Path(gt=0, le=PG_MAX_INT)]


@router.post("/", response_model=ApplicationOut)
async def apply_to_job(
    data: ApplicationCreate,
    db: DbSession,
    settings: SettingsDep,
    background: BackgroundTasks,
    candidate: Annotated[User, Depends(require_role(UserType.CANDIDATE, "Only candidates can apply"))],
) -> Application:
    already = await db.scalar(
        select(Application.id).where(
            Application.job_id == data.job_id, Application.candidate_id == candidate.id
        )
    )
    if already is not None:
        raise HTTPException(400, "Already applied")

    # O currículo precisa ser do próprio candidato (evita usar o currículo de outra pessoa).
    resume = await db.scalar(
        select(Resume).where(Resume.id == data.resume_id, Resume.user_id == candidate.id)
    )
    job = await db.get(Job, data.job_id)
    if resume is None or job is None:
        raise HTTPException(404, "Resume or Job not found")
    if not job.is_active:
        raise HTTPException(400, "Job is not accepting applications")

    result = calculate_compatibility(
        ResumeData(resume.skills, resume.experience, resume.education, resume.raw_text),
        JobData(job.title, job.description, job.skills_required, job.requirements),
    )

    application = Application(
        job_id=job.id,
        resume_id=resume.id,
        candidate_id=candidate.id,
        compatibility_score=result.score,
        status=ApplicationStatus.PENDING,
    )
    db.add(application)
    try:
        await db.commit()
    except IntegrityError as exc:  # candidaturas simultâneas: a constraint única decide
        await db.rollback()
        raise HTTPException(400, "Already applied") from exc

    recruiter_email = await db.scalar(select(User.email).where(User.id == job.recruiter_id))
    if recruiter_email:
        background.add_task(
            notifications.notify_new_application,
            settings,
            recruiter_email,
            candidate.full_name,
            job.title,
            result.score,
        )
    return application


@router.get("/my", response_model=list[MyApplicationOut])
async def my_applications(db: DbSession, user: CurrentUser) -> list[MyApplicationOut]:
    """Candidaturas do usuário logado, já com título/empresa/local da vaga."""
    rows = await db.execute(
        select(Application, Job.title, Job.company, Job.location)
        .join(Job, Job.id == Application.job_id)
        .where(Application.candidate_id == user.id)
        .order_by(Application.id)
    )
    return [
        MyApplicationOut(
            **ApplicationOut.model_validate(app).model_dump(),
            job_title=title,
            job_company=company,
            job_location=location,
        )
        for app, title, company, location in rows.all()
    ]


@router.get("/job/{job_id}", response_model=list[JobApplicationOut])
async def job_applications(job_id: EntityPath, db: DbSession, user: CurrentUser) -> list[JobApplicationOut]:
    job = await db.get(Job, job_id)
    if job is None:
        raise HTTPException(404, "Job not found")
    if job.recruiter_id != user.id:
        raise HTTPException(403, "Not authorized to view these applications")

    rows = await db.execute(
        select(Application, User.full_name)
        .outerjoin(User, User.id == Application.candidate_id)
        .where(Application.job_id == job_id)
        .order_by(Application.id)
    )
    return [
        JobApplicationOut(
            **ApplicationOut.model_validate(app).model_dump(),
            candidate_name=name or f"Candidato #{app.candidate_id}",
        )
        for app, name in rows.all()
    ]


@router.put("/{application_id}/status", response_model=MessageResponse)
async def update_application_status(
    application_id: EntityPath,
    status: ApplicationStatus,
    db: DbSession,
    settings: SettingsDep,
    background: BackgroundTasks,
    user: CurrentUser,
) -> MessageResponse:
    application = await db.get(Application, application_id)
    if application is None:
        raise HTTPException(404, "Application not found")

    job = await db.get(Job, application.job_id)
    if job is None or job.recruiter_id != user.id:
        raise HTTPException(403, "Not authorized")

    application.status = status
    await db.commit()

    candidate_email = await db.scalar(select(User.email).where(User.id == application.candidate_id))
    if candidate_email:
        background.add_task(
            notifications.notify_application_status_change, settings, candidate_email, job.title, status.value
        )
    return MessageResponse(message=f"Application status updated to {status.value}")
