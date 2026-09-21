from __future__ import annotations

from datetime import datetime
from typing import Annotated, Literal

from pydantic import BaseModel, StringConstraints

from app.schemas.common import EntityId, ORMModel

MessageText = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=5000)]


class StartConversationIn(BaseModel):
    candidate_id: EntityId | None = None


class StartConversationOut(BaseModel):
    conversation_id: int
    message: str


class ConversationOut(BaseModel):
    id: int
    job_id: int
    job_title: str | None
    candidate_id: int
    candidate_name: str | None
    recruiter_id: int
    recruiter_name: str | None
    last_message: str | None
    last_message_time: datetime | None
    unread_count: int
    created_at: datetime


class MessageIn(BaseModel):
    message: MessageText


class MessageOut(ORMModel):
    id: int
    conversation_id: int
    sender_id: int
    message: str
    is_read: bool
    created_at: datetime


# --- WebSocket ---------------------------------------------------------------------------------


class WsSendMessage(BaseModel):
    type: Literal["send_message"]
    conversation_id: EntityId
    message: MessageText
    request_id: str | None = None
