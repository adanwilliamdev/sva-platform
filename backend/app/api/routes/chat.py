from __future__ import annotations

from typing import Annotated

from fastapi import APIRouter, HTTPException, Path
from sqlalchemy import func, select, update
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import aliased

from app.api.deps import CurrentUser, DbSession, RedisDep
from app.models import Application, Conversation, Job, Message, User, UserType
from app.schemas.chat import (
    ConversationOut,
    MessageIn,
    MessageOut,
    StartConversationIn,
    StartConversationOut,
)
from app.schemas.common import PG_MAX_INT
from app.services import chat as chat_service

router = APIRouter(prefix="/chat", tags=["chat"])

EntityPath = Annotated[int, Path(gt=0, le=PG_MAX_INT)]


@router.post("/conversations/{job_id}/start", response_model=StartConversationOut)
async def start_conversation(
    job_id: EntityPath, db: DbSession, user: CurrentUser, body: StartConversationIn | None = None
) -> StartConversationOut:
    """Inicia (ou reaproveita) a conversa entre o recrutador dono da vaga e um candidato.

    ``candidate_id`` é opcional: sem ele usa o primeiro candidato da vaga.
    """
    job = await db.get(Job, job_id)
    if job is None:
        raise HTTPException(404, "Job not found")
    if user.user_type != UserType.RECRUITER:
        raise HTTPException(403, "Only recruiters can start conversations")
    if user.id != job.recruiter_id:
        raise HTTPException(403, "You are not the owner of this job")

    stmt = (
        select(Application.candidate_id).where(Application.job_id == job_id).order_by(Application.id).limit(1)
    )
    if body and body.candidate_id:
        stmt = stmt.where(Application.candidate_id == body.candidate_id)
    candidate_id = await db.scalar(stmt)
    if candidate_id is None:
        raise HTTPException(404, "No candidate found for this job")

    # Ids primitivos: depois de um rollback os objetos ORM (user, job) ficam expirados e ler
    # atributos deles em código async dispararia um lazy-load (MissingGreenlet).
    recruiter_id = user.id

    async def existing() -> int | None:
        return await chat_service.find_conversation_id(
            db, job_id=job_id, candidate_id=candidate_id, recruiter_id=recruiter_id
        )

    if (conversation_id := await existing()) is not None:
        return StartConversationOut(conversation_id=conversation_id, message="Conversa já existe")

    conversation = Conversation(job_id=job_id, candidate_id=candidate_id, recruiter_id=recruiter_id)
    db.add(conversation)
    try:
        await db.commit()
    except IntegrityError:  # duas requisições simultâneas: a constraint única garante uma só conversa
        await db.rollback()
        conversation_id = await existing()
        if conversation_id is None:
            raise
        return StartConversationOut(conversation_id=conversation_id, message="Conversa já existe")
    return StartConversationOut(conversation_id=conversation.id, message="Conversa iniciada")


@router.get("/conversations", response_model=list[ConversationOut])
async def list_conversations(db: DbSession, user: CurrentUser) -> list[ConversationOut]:
    """Conversas do usuário, da atividade mais recente à mais antiga (com última mensagem e não lidas)."""
    candidate = aliased(User)
    recruiter = aliased(User)

    last_message = (
        select(Message.conversation_id, Message.message, Message.created_at)
        .distinct(Message.conversation_id)
        .order_by(Message.conversation_id, Message.created_at.desc(), Message.id.desc())
        .subquery()
    )
    unread = (
        select(Message.conversation_id, func.count().label("total"))
        .where(Message.sender_id != user.id, Message.is_read.is_(False))
        .group_by(Message.conversation_id)
        .subquery()
    )
    participant_column = (
        Conversation.recruiter_id if user.user_type == UserType.RECRUITER else Conversation.candidate_id
    )

    rows = await db.execute(
        select(
            Conversation,
            Job.title,
            candidate.full_name,
            recruiter.full_name,
            last_message.c.message,
            last_message.c.created_at,
            func.coalesce(unread.c.total, 0),
        )
        .join(Job, Job.id == Conversation.job_id)
        .join(candidate, candidate.id == Conversation.candidate_id)
        .join(recruiter, recruiter.id == Conversation.recruiter_id)
        .outerjoin(last_message, last_message.c.conversation_id == Conversation.id)
        .outerjoin(unread, unread.c.conversation_id == Conversation.id)
        .where(participant_column == user.id)
        .order_by(
            func.coalesce(last_message.c.created_at, Conversation.created_at).desc(), Conversation.id.desc()
        )
    )
    return [
        ConversationOut(
            id=conv.id,
            job_id=conv.job_id,
            job_title=job_title,
            candidate_id=conv.candidate_id,
            candidate_name=candidate_name,
            recruiter_id=conv.recruiter_id,
            recruiter_name=recruiter_name,
            last_message=last_text,
            last_message_time=last_at,
            unread_count=int(unread_count),
            created_at=conv.created_at,
        )
        for conv, job_title, candidate_name, recruiter_name, last_text, last_at, unread_count in rows.all()
    ]


@router.get("/conversations/{conversation_id}/messages", response_model=list[MessageOut])
async def list_messages(conversation_id: EntityPath, db: DbSession, user: CurrentUser) -> list[Message]:
    await chat_service.get_participant_conversation(db, conversation_id, user.id)

    # Abrir a conversa marca as mensagens recebidas como lidas.
    await db.execute(
        update(Message)
        .where(
            Message.conversation_id == conversation_id,
            Message.sender_id != user.id,
            Message.is_read.is_(False),
        )
        .values(is_read=True)
    )
    await db.commit()

    stmt = (
        select(Message)
        .where(Message.conversation_id == conversation_id)
        .order_by(Message.created_at, Message.id)
    )
    return list((await db.scalars(stmt)).all())


@router.post("/conversations/{conversation_id}/messages", response_model=MessageOut)
async def post_message(
    conversation_id: EntityPath, body: MessageIn, db: DbSession, redis: RedisDep, user: CurrentUser
) -> Message:
    conversation = await chat_service.get_participant_conversation(db, conversation_id, user.id)
    return await chat_service.send_message(
        db, redis, conversation=conversation, sender=user, text=body.message
    )
