"""WebSocket do chat.

Protocolo (JSON, uma mensagem por frame):

    cliente → servidor   {"type": "auth", "token": "<jwt>"}                      (1ª mensagem, obrigatória)
    servidor → cliente   {"type": "ready", "user_id": 1}
    cliente → servidor   {"type": "send_message", "conversation_id": 7, "message": "Olá", "request_id": "x"}
    servidor → cliente   {"type": "ack", "request_id": "x", "id": 42}
    servidor → cliente   {"type": "new_message", "id": 42, "conversation_id": 7, "sender_id": 1,
                          "sender_name": "...", "message": "Olá", "is_read": false, "created_at": "..."}
    cliente → servidor   {"type": "ping"}      servidor → cliente   {"type": "pong"}
    servidor → cliente   {"type": "error", "detail": "...", "request_id": "x"}

O token vai na primeira mensagem (e não na URL) para não vazar em logs de acesso/proxy. A conexão
é encerrada quando o token expira. Códigos de fechamento: 4401 (não autenticado / token expirado),
4403 (origem não permitida), 4408 (tempo esgotado para autenticar).
"""

from __future__ import annotations

import asyncio
import json
import logging
import time
from collections import deque
from typing import Any

from fastapi import APIRouter, WebSocket, WebSocketDisconnect
from pydantic import ValidationError

from app.api.deps import user_from_token
from app.core.config import Settings
from app.core.security import decode_token
from app.models import Conversation, User
from app.realtime.manager import ConnectionManager
from app.schemas.chat import WsSendMessage
from app.services import chat as chat_service

logger = logging.getLogger(__name__)
router = APIRouter(tags=["chat"])

AUTH_TIMEOUT_SECONDS = 10
MAX_FRAME_BYTES = 16 * 1024
SEND_LIMIT = 30  # mensagens…
SEND_WINDOW_SECONDS = 10  # …por janela deslizante, por conexão

WS_UNAUTHORIZED = 4401
WS_FORBIDDEN_ORIGIN = 4403
WS_AUTH_TIMEOUT = 4408


class _SlidingWindow:
    def __init__(self, limit: int, window: float) -> None:
        self._limit, self._window = limit, window
        self._hits: deque[float] = deque()

    def allow(self) -> bool:
        now = time.monotonic()
        while self._hits and now - self._hits[0] > self._window:
            self._hits.popleft()
        if len(self._hits) >= self._limit:
            return False
        self._hits.append(now)
        return True


async def _receive_json(websocket: WebSocket, wait_seconds: float) -> dict[str, Any] | None:
    """Lê um frame JSON. ``None`` = frame inválido; levanta TimeoutError/WebSocketDisconnect."""
    raw = await asyncio.wait_for(websocket.receive_text(), timeout=wait_seconds)
    if len(raw) > MAX_FRAME_BYTES:
        return None
    try:
        data = json.loads(raw)
    except ValueError:
        return None
    return data if isinstance(data, dict) else None


@router.websocket("/ws")
async def chat_socket(websocket: WebSocket) -> None:
    settings: Settings = websocket.app.state.settings
    manager: ConnectionManager = websocket.app.state.ws_manager

    origin = websocket.headers.get("origin")
    if origin and origin not in settings.allowed_origins:
        await websocket.close(code=WS_FORBIDDEN_ORIGIN)
        return

    await websocket.accept()

    # --- 1) autenticação pela primeira mensagem ---
    try:
        first = await _receive_json(websocket, AUTH_TIMEOUT_SECONDS)
    except TimeoutError:
        await websocket.close(code=WS_AUTH_TIMEOUT)
        return
    except WebSocketDisconnect:
        return

    token = first.get("token") if first and first.get("type") == "auth" else None
    claims = decode_token(token, settings) if isinstance(token, str) else None
    async with websocket.app.state.sessionmaker() as db:
        user = await user_from_token(db, settings, token) if claims else None
    if user is None or claims is None:
        await websocket.close(code=WS_UNAUTHORIZED)
        return

    token_expires_at = float(claims["exp"])
    manager.connect(user.id, websocket)
    limiter = _SlidingWindow(SEND_LIMIT, SEND_WINDOW_SECONDS)

    try:
        await websocket.send_json({"type": "ready", "user_id": user.id})

        # --- 2) loop de mensagens ---
        while True:
            remaining = token_expires_at - time.time()
            if remaining <= 0:
                await websocket.close(code=WS_UNAUTHORIZED, reason="token expired")
                return
            try:
                data = await _receive_json(websocket, remaining)
            except TimeoutError:
                await websocket.close(code=WS_UNAUTHORIZED, reason="token expired")
                return

            if data is None:
                await websocket.send_json({"type": "error", "detail": "Mensagem inválida"})
                continue

            kind = data.get("type")
            if kind == "ping":
                await websocket.send_json({"type": "pong"})
            elif kind == "send_message":
                await _handle_send(websocket, settings, user.id, data, limiter)
            else:
                await websocket.send_json({"type": "error", "detail": "Tipo de mensagem desconhecido"})
    except WebSocketDisconnect:
        pass
    finally:
        manager.disconnect(user.id, websocket)


async def _handle_send(
    websocket: WebSocket, settings: Settings, user_id: int, data: dict[str, Any], limiter: _SlidingWindow
) -> None:
    request_id = data.get("request_id") if isinstance(data.get("request_id"), str) else None

    async def reply_error(detail: str) -> None:
        await websocket.send_json({"type": "error", "detail": detail, "request_id": request_id})

    if not limiter.allow():
        await reply_error("Muitas mensagens em pouco tempo")
        return
    try:
        payload = WsSendMessage.model_validate(data)
    except ValidationError:
        await reply_error("Mensagem inválida")
        return

    try:
        async with websocket.app.state.sessionmaker() as db:
            sender = await db.get(User, user_id)
            if sender is None or not sender.is_active:
                await reply_error("Not authorized")
                return
            conversation = await db.get(Conversation, payload.conversation_id)
            if conversation is None or user_id not in (conversation.candidate_id, conversation.recruiter_id):
                await reply_error("Not authorized")
                return
            message = await chat_service.send_message(
                db, websocket.app.state.redis, conversation=conversation, sender=sender, text=payload.message
            )
    except Exception:
        logger.exception("Erro ao enviar mensagem pelo WebSocket")
        await reply_error("Erro ao enviar mensagem")
        return

    await websocket.send_json({"type": "ack", "request_id": request_id, "id": message.id})
