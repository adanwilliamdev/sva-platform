from __future__ import annotations

import json
from typing import Annotated

from fastapi import APIRouter, Depends, File, Form, HTTPException, Path, UploadFile
from sqlalchemy import select

from app.api.deps import CurrentUser, DbSession, SettingsDep, require_role
from app.models import Application, Job, Resume, User, UserType
from app.schemas.common import PG_MAX_INT, MessageResponse
from app.schemas.resume import ResumeOut
from app.services import file_processor

router = APIRouter(prefix="/resumes", tags=["resumes"])

ResumeId = Annotated[int, Path(gt=0, le=PG_MAX_INT)]


def text_from_skills(skills: str) -> str:
    """Sem arquivo enviado: usa as skills como texto base do currículo (lista JSON ou texto livre)."""
    try:
        parsed = json.loads(skills)
    except ValueError:
        return skills
    return " ".join(str(item) for item in parsed) if isinstance(parsed, list) else skills


@router.post("/", response_model=ResumeOut)
async def create_resume(
    db: DbSession,
    settings: SettingsDep,
    candidate: Annotated[
        User, Depends(require_role(UserType.CANDIDATE, "Only candidates can create resumes"))
    ],
    title: Annotated[str, Form(min_length=1)],
    skills: Annotated[str | None, Form()] = None,
    experience: Annotated[str | None, Form()] = None,
    education: Annotated[str | None, Form()] = None,
    file: Annotated[UploadFile | None, File()] = None,
) -> Resume:
    title = title.strip()
    if not title:
        raise HTTPException(422, "title: String should have at least 1 character")

    raw_text = ""
    file_url: str | None = None
    file_name: str | None = None

    if file is not None and file.filename:
        # Lê no máximo limite+1 bytes: detecta "grande demais" sem carregar um upload gigante em memória.
        content = await file.read(settings.max_upload_bytes + 1)
        file_processor.validate_file(file.filename, len(content), settings)
        file_url = await file_processor.save_file(content, candidate.id, file.filename, settings)
        file_name = file.filename
        raw_text = await file_processor.extract_text(file.filename, content)

    if not raw_text and skills:
        raw_text = text_from_skills(skills)

    resume = Resume(
        user_id=candidate.id,
        title=title,
        skills=skills,
        experience=experience,
        education=education,
        raw_text=raw_text.replace("\x00", ""),
        file_url=file_url,
        file_name=file_name,
    )
    db.add(resume)
    await db.commit()
    return resume


@router.get("/", response_model=list[ResumeOut])
async def list_my_resumes(db: DbSession, user: CurrentUser) -> list[Resume]:
    stmt = select(Resume).where(Resume.user_id == user.id).order_by(Resume.id)
    return list((await db.scalars(stmt)).all())


@router.get("/{resume_id}", response_model=ResumeOut)
async def get_resume(resume_id: ResumeId, db: DbSession, user: CurrentUser) -> Resume:
    resume = await db.get(Resume, resume_id)
    if resume is None:
        raise HTTPException(404, "Resume not found")

    if user.user_type == UserType.RECRUITER:
        # Recrutador só vê currículos de candidatos que se candidataram a uma vaga dele.
        has_access = await db.scalar(
            select(Application.id)
            .join(Job, Job.id == Application.job_id)
            .where(Application.resume_id == resume_id, Job.recruiter_id == user.id)
            .limit(1)
        )
        if has_access is None:
            raise HTTPException(403, "Not authorized")
    elif resume.user_id != user.id:
        raise HTTPException(403, "Not authorized")

    return resume


@router.delete("/{resume_id}", response_model=MessageResponse)
async def delete_resume(resume_id: ResumeId, db: DbSession, user: CurrentUser) -> MessageResponse:
    resume = await db.get(Resume, resume_id)
    if resume is None:
        raise HTTPException(404, "Resume not found")
    if resume.user_id != user.id:
        raise HTTPException(403, "Not authorized")

    in_use = await db.scalar(select(Application.id).where(Application.resume_id == resume_id).limit(1))
    if in_use is not None:
        raise HTTPException(409, "Este currículo está vinculado a candidaturas e não pode ser excluído.")

    file_url = resume.file_url
    await db.delete(resume)
    await db.commit()
    if file_url:
        await file_processor.delete_file(file_url)
    return MessageResponse(message="Resume deleted successfully")
