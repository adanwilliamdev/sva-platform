from __future__ import annotations

from typing import Annotated

from fastapi import APIRouter, BackgroundTasks, Depends, HTTPException, Path
from sqlalchemy import select

from app.api.deps import CurrentUser, DbSession, SettingsDep, require_role
from app.models import Application, Interview, InterviewStatus, Job, User, UserType
from app.schemas.common import PG_MAX_INT, MessageResponse
from app.schemas.interview import InterviewCreate, InterviewOut, InterviewUpdate
from app.services import notifications

router = APIRouter(prefix="/interviews", tags=["interviews"])

InterviewId = Annotated[int, Path(gt=0, le=PG_MAX_INT)]


def _to_out(interview: Interview, job_title: str | None, candidate_name: str | None) -> InterviewOut:
    out = InterviewOut.model_validate(interview)
    return out.model_copy(update={"job_title": job_title, "candidate_name": candidate_name})


async def _load_out(db: DbSession, interview: Interview) -> InterviewOut:
    job_title = await db.scalar(select(Job.title).where(Job.id == interview.job_id))
    candidate_name = await db.scalar(select(User.full_name).where(User.id == interview.candidate_id))
    return _to_out(interview, job_title, candidate_name)


@router.post("/", response_model=InterviewOut)
async def schedule_interview(
    data: InterviewCreate,
    db: DbSession,
    settings: SettingsDep,
    background: BackgroundTasks,
    recruiter: Annotated[
        User, Depends(require_role(UserType.RECRUITER, "Only recruiters can schedule interviews"))
    ],
) -> InterviewOut:
    application = await db.get(Application, data.application_id)
    if application is None:
        raise HTTPException(404, "Application not found")

    job = await db.get(Job, application.job_id)
    if job is None or job.recruiter_id != recruiter.id:
        raise HTTPException(403, "Not authorized for this application")

    interview = Interview(
        application_id=application.id,
        job_id=job.id,
        candidate_id=application.candidate_id,
        recruiter_id=recruiter.id,
        scheduled_at=data.scheduled_at,
        location=data.location,
        notes=data.notes,
        status=InterviewStatus.SCHEDULED,
    )
    db.add(interview)
    await db.commit()

    candidate = await db.get(User, application.candidate_id)
    if candidate:
        background.add_task(
            notifications.notify_interview_scheduled,
            settings,
            candidate.email,
            job.title,
            data.scheduled_at,
            data.location,
        )
    return _to_out(interview, job.title, candidate.full_name if candidate else None)


@router.get("/my", response_model=list[InterviewOut])
async def my_interviews(db: DbSession, user: CurrentUser) -> list[InterviewOut]:
    """Entrevistas do usuário logado (como candidato ou como recrutador)."""
    owner = Interview.recruiter_id if user.user_type == UserType.RECRUITER else Interview.candidate_id
    rows = await db.execute(
        select(Interview, Job.title, User.full_name)
        .join(Job, Job.id == Interview.job_id)
        .join(User, User.id == Interview.candidate_id)
        .where(owner == user.id)
        .order_by(Interview.id)
    )
    return [_to_out(interview, title, name) for interview, title, name in rows.all()]


@router.put("/{interview_id}", response_model=InterviewOut)
async def update_interview(
    interview_id: InterviewId, body: InterviewUpdate, db: DbSession, user: CurrentUser
) -> InterviewOut:
    interview = await db.get(Interview, interview_id)
    if interview is None:
        raise HTTPException(404, "Interview not found")
    if interview.recruiter_id != user.id:
        raise HTTPException(403, "Not authorized")

    # Só atualiza os campos enviados; um `null` explícito em location/notes limpa o campo.
    for field, value in body.model_dump(exclude_unset=True).items():
        setattr(interview, field, value)
    await db.commit()
    return await _load_out(db, interview)


@router.delete("/{interview_id}", response_model=MessageResponse)
async def cancel_interview(interview_id: InterviewId, db: DbSession, user: CurrentUser) -> MessageResponse:
    interview = await db.get(Interview, interview_id)
    if interview is None:
        raise HTTPException(404, "Interview not found")
    if interview.recruiter_id != user.id:
        raise HTTPException(403, "Not authorized")

    interview.status = InterviewStatus.CANCELLED
    await db.commit()
    return MessageResponse(message="Interview cancelled")
