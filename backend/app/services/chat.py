"""Regras do chat compartilhadas entre a API REST e o WebSocket."""

from __future__ import annotations

from fastapi import HTTPException
from redis.asyncio import Redis
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.models import Conversation, Message, User
from app.realtime.manager import publish_to_users
from app.schemas.chat import MessageOut


async def get_participant_conversation(db: AsyncSession, conversation_id: int, user_id: int) -> Conversation:
    """Carrega a conversa e garante que o usuário é um dos participantes (404 / 403)."""
    conversation = await db.get(Conversation, conversation_id)
    if conversation is None:
        raise HTTPException(404, "Conversation not found")
    if user_id not in (conversation.candidate_id, conversation.recruiter_id):
        raise HTTPException(403, "Not authorized")
    return conversation


async def send_message(
    db: AsyncSession, redis: Redis, *, conversation: Conversation, sender: User, text: str
) -> Message:
    """Grava a mensagem e a publica em tempo real para os dois participantes."""
    message = Message(conversation_id=conversation.id, sender_id=sender.id, message=text, is_read=False)
    db.add(message)
    await db.commit()

    event = {
        "type": "new_message",
        **MessageOut.model_validate(message).model_dump(mode="json"),
        "sender_name": sender.full_name,
    }
    await publish_to_users(redis, (conversation.candidate_id, conversation.recruiter_id), event)
    return message


async def find_conversation_id(
    db: AsyncSession, *, job_id: int, candidate_id: int, recruiter_id: int
) -> int | None:
    conversation_id: int | None = await db.scalar(
        select(Conversation.id).where(
            Conversation.job_id == job_id,
            Conversation.candidate_id == candidate_id,
            Conversation.recruiter_id == recruiter_id,
        )
    )
    return conversation_id
