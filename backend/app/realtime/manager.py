"""Chat em tempo real: WebSockets locais + Redis Pub/Sub para escalar em várias instâncias.

Cada usuário tem um canal ``sva:user:<id>``. Quando uma mensagem é criada (por REST ou por
WebSocket) ela é publicada no canal dos dois participantes; cada processo da API assina
``sva:user:*`` e entrega o evento aos WebSockets desse usuário que estiverem conectados *nele*.
Assim não importa em qual instância o remetente ou o destinatário caiu.

Como o canal é do usuário (e não da conversa), não existe "entrar na sala": quem só recebe o
que é seu, e conversas novas passam a chegar sem nenhuma inscrição extra.
"""

from __future__ import annotations

import asyncio
import contextlib
import json
import logging
from collections import defaultdict
from collections.abc import Iterable
from typing import Any

from fastapi import WebSocket
from redis.asyncio import Redis
from redis.exceptions import RedisError

logger = logging.getLogger(__name__)

CHANNEL_PREFIX = "sva:user:"
SEND_TIMEOUT_SECONDS = 5
RECONNECT_MAX_DELAY_SECONDS = 10


def user_channel(user_id: int) -> str:
    return f"{CHANNEL_PREFIX}{user_id}"


async def publish_to_users(redis: Redis, user_ids: Iterable[int], event: dict[str, Any]) -> None:
    """Publica ``event`` para todos os ``user_ids``. Falhas do Redis são logadas, nunca propagadas."""
    payload = json.dumps(event, default=str)
    try:
        for user_id in set(user_ids):
            await redis.publish(user_channel(user_id), payload)
    except RedisError:
        logger.warning("Não foi possível publicar evento em tempo real (Redis indisponível)", exc_info=True)


class ConnectionManager:
    def __init__(self) -> None:
        self._connections: dict[int, set[WebSocket]] = defaultdict(set)
        self._task: asyncio.Task[None] | None = None

    # --- conexões locais -------------------------------------------------------------------------

    def connect(self, user_id: int, websocket: WebSocket) -> None:
        self._connections[user_id].add(websocket)

    def disconnect(self, user_id: int, websocket: WebSocket) -> None:
        sockets = self._connections.get(user_id)
        if sockets is None:
            return
        sockets.discard(websocket)
        if not sockets:
            del self._connections[user_id]

    def connection_count(self, user_id: int | None = None) -> int:
        if user_id is not None:
            return len(self._connections.get(user_id, ()))
        return sum(len(s) for s in self._connections.values())

    async def _deliver(self, user_id: int, data: str) -> None:
        sockets = list(self._connections.get(user_id, ()))

        async def send(ws: WebSocket) -> None:
            try:
                await asyncio.wait_for(ws.send_text(data), timeout=SEND_TIMEOUT_SECONDS)
            except Exception:  # cliente lento/desconectado: descarta (ele se reconecta sozinho)
                self.disconnect(user_id, ws)
                with contextlib.suppress(Exception):
                    await ws.close()

        await asyncio.gather(*(send(ws) for ws in sockets))

    # --- assinatura do Redis ---------------------------------------------------------------------

    def start(self, redis: Redis) -> None:
        """Inicia (em background) a assinatura de ``sva:user:*``. Não falha se o Redis estiver fora."""
        self._task = asyncio.create_task(self._run(redis), name="ws-redis-subscriber")

    async def stop(self) -> None:
        if self._task is None:
            return
        self._task.cancel()
        with contextlib.suppress(asyncio.CancelledError):
            await self._task
        self._task = None

    async def _run(self, redis: Redis) -> None:
        delay = 0.5
        while True:
            pubsub = redis.pubsub()
            try:
                await pubsub.psubscribe(f"{CHANNEL_PREFIX}*")
                delay = 0.5
                logger.info("Assinatura de eventos em tempo real ativa")
                async for message in pubsub.listen():
                    if message["type"] != "pmessage":
                        continue
                    channel = message["channel"]
                    if not isinstance(channel, str):
                        channel = channel.decode()
                    try:
                        user_id = int(channel.removeprefix(CHANNEL_PREFIX))
                    except ValueError:
                        continue
                    if user_id in self._connections:
                        await self._deliver(user_id, message["data"])
            except asyncio.CancelledError:
                raise
            except (RedisError, OSError):
                logger.warning("Assinatura do Redis caiu; tentando novamente em %.1fs", delay, exc_info=True)
            finally:
                with contextlib.suppress(Exception):
                    await pubsub.aclose()  # type: ignore[no-untyped-call]
            await asyncio.sleep(delay)
            delay = min(delay * 2, RECONNECT_MAX_DELAY_SECONDS)
