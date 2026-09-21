"""Chat em tempo real: WebSocket + Redis Pub/Sub.

Usa o TestClient síncrono do Starlette (que suporta WebSocket) com Postgres e Redis reais.
Cada TestClient roda a aplicação no próprio event loop, o que também permite simular duas
instâncias da API compartilhando o mesmo Redis.
"""

from __future__ import annotations

import json
import time
from collections.abc import Callable, Iterator
from contextlib import contextmanager
from typing import Any

import jwt
import pytest
from fastapi.testclient import TestClient
from starlette.testclient import WebSocketTestSession
from starlette.websockets import WebSocketDisconnect

from app.core.config import Settings
from app.main import create_app

Frame = dict[str, Any]


def bearer(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


def register_login(http: TestClient, username: str, user_type: str) -> str:
    http.post(
        "/auth/register",
        json={
            "email": f"{username}@teste.com",
            "username": username,
            "password": "senha123",
            "full_name": username,
            "user_type": user_type,
        },
    )
    return str(
        http.post("/auth/login", json={"username": username, "password": "senha123"}).json()["access_token"]
    )


def build_conversation(http: TestClient) -> dict[str, Any]:
    rec = register_login(http, "recWs", "recruiter")
    cand = register_login(http, "candWs", "candidate")
    outsider = register_login(http, "outWs", "candidate")
    job = http.post(
        "/jobs/",
        headers=bearer(rec),
        json={
            "title": "Vaga",
            "company": "Acme",
            "description": "Descrição",
            "skills_required": json.dumps(["Python"]),
        },
    ).json()
    resume = http.post("/resumes/", headers=bearer(cand), data={"title": "CV", "skills": '["Python"]'}).json()
    http.post("/applications/", headers=bearer(cand), json={"job_id": job["id"], "resume_id": resume["id"]})
    conv = http.post(f"/chat/conversations/{job['id']}/start", headers=bearer(rec)).json()["conversation_id"]
    return {"rec": rec, "cand": cand, "outsider": outsider, "conversation_id": conv, "job_id": job["id"]}


class Socket:
    """WebSocket de teste com buffer: frames que chegam fora de ordem não se perdem."""

    def __init__(self, ws: WebSocketTestSession) -> None:
        self.ws = ws
        self._buffer: list[Frame] = []

    def send_json(self, data: Frame) -> None:
        self.ws.send_json(data)

    def send_text(self, data: str) -> None:
        self.ws.send_text(data)

    def receive_json(self) -> Frame:
        return self._buffer.pop(0) if self._buffer else self.ws.receive_json()  # type: ignore[no-any-return]

    def receive_until(self, predicate: Callable[[Frame], bool]) -> Frame:
        """Devolve o primeiro frame que satisfaz `predicate`, guardando os demais para leituras futuras."""
        for index, frame in enumerate(self._buffer):
            if predicate(frame):
                return self._buffer.pop(index)
        for _ in range(10):
            frame = self.ws.receive_json()
            if predicate(frame):
                return frame
            self._buffer.append(frame)
        raise AssertionError("frame esperado não chegou")


@contextmanager
def connected(http: TestClient, token: str) -> Iterator[Socket]:
    with http.websocket_connect("/ws") as ws:
        ws.send_json({"type": "auth", "token": token})
        assert ws.receive_json()["type"] == "ready"
        yield Socket(ws)


def receive_until(sock: Socket, predicate: Callable[[Frame], bool]) -> Frame:
    return sock.receive_until(predicate)


def is_type(kind: str) -> Callable[[Frame], bool]:
    return lambda frame: frame["type"] == kind


def test_message_reaches_both_participants_and_nobody_else(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        ctx = build_conversation(http)
        with (
            connected(http, ctx["rec"]) as rec,
            connected(http, ctx["cand"]) as cand,
            connected(http, ctx["outsider"]) as out,
        ):
            rec.send_json(
                {
                    "type": "send_message",
                    "conversation_id": ctx["conversation_id"],
                    "message": "  via socket ",
                    "request_id": "r1",
                }
            )
            ack = receive_until(rec, is_type("ack"))
            assert ack["request_id"] == "r1"

            received = receive_until(cand, is_type("new_message"))
            assert received["message"] == "via socket"
            assert received["conversation_id"] == ctx["conversation_id"]
            assert received["sender_name"] == "recWs"
            assert received["id"] == ack["id"]
            assert (
                receive_until(rec, is_type("new_message"))["id"] == ack["id"]
            )  # eco para outras abas do remetente

            out.send_json({"type": "ping"})
            assert out.receive_json() == {
                "type": "pong"
            }  # o 1º frame é o pong: nada vazou para quem não participa


def test_rest_messages_are_pushed_over_websocket(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        ctx = build_conversation(http)
        with connected(http, ctx["rec"]) as rec:
            res = http.post(
                f"/chat/conversations/{ctx['conversation_id']}/messages",
                headers=bearer(ctx["cand"]),
                json={"message": "via REST"},
            )
            assert res.status_code == 200
            frame = receive_until(rec, is_type("new_message"))
            assert frame["message"] == "via REST"
            assert frame["sender_id"] == res.json()["sender_id"]


def test_sender_is_taken_from_the_token_not_from_the_client(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        ctx = build_conversation(http)
        with connected(http, ctx["cand"]) as cand:
            cand.send_json(
                {
                    "type": "send_message",
                    "conversation_id": ctx["conversation_id"],
                    "message": "oi",
                    "sender_id": 1,
                }
            )
            frame = receive_until(cand, is_type("new_message"))
            assert frame["sender_name"] == "candWs"
            assert frame["sender_id"] != 1


def test_messages_sent_over_websocket_are_persisted(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        ctx = build_conversation(http)
        with connected(http, ctx["rec"]) as rec:
            rec.send_json(
                {"type": "send_message", "conversation_id": ctx["conversation_id"], "message": "persistida"}
            )
            receive_until(rec, is_type("ack"))
        history = http.get(
            f"/chat/conversations/{ctx['conversation_id']}/messages", headers=bearer(ctx["cand"])
        ).json()
        assert [m["message"] for m in history] == ["persistida"]


def test_non_participant_cannot_send(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        ctx = build_conversation(http)
        with connected(http, ctx["outsider"]) as out:
            out.send_json(
                {
                    "type": "send_message",
                    "conversation_id": ctx["conversation_id"],
                    "message": "intruso",
                    "request_id": "x",
                }
            )
            frame = out.receive_json()
            assert frame == {"type": "error", "detail": "Not authorized", "request_id": "x"}
        assert (
            http.get(
                f"/chat/conversations/{ctx['conversation_id']}/messages", headers=bearer(ctx["rec"])
            ).json()
            == []
        )


def test_invalid_frames_get_errors_and_the_connection_survives(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        ctx = build_conversation(http)
        with connected(http, ctx["rec"]) as rec:
            rec.send_text("isto não é json")
            assert rec.receive_json()["type"] == "error"
            rec.send_json({"type": "coisa-estranha"})
            assert rec.receive_json()["type"] == "error"
            rec.send_json(
                {"type": "send_message", "conversation_id": ctx["conversation_id"], "message": "   "}
            )
            assert rec.receive_json()["detail"] == "Mensagem inválida"
            rec.send_json({"type": "ping"})
            assert rec.receive_json() == {"type": "pong"}


@pytest.mark.parametrize(
    "first_frame", [{"type": "auth", "token": "lixo"}, {"type": "auth"}, {"type": "ping"}]
)
def test_bad_authentication_closes_with_4401(settings: Settings, first_frame: Frame) -> None:
    with TestClient(create_app(settings)) as http, http.websocket_connect("/ws") as ws:
        ws.send_json(first_frame)
        with pytest.raises(WebSocketDisconnect) as closed:
            ws.receive_json()
        assert closed.value.code == 4401


def test_token_in_the_url_is_not_accepted(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        token = register_login(http, "urluser", "candidate")
        with http.websocket_connect(f"/ws?token={token}") as ws:
            ws.send_json({"type": "ping"})  # sem frame de auth
            with pytest.raises(WebSocketDisconnect) as closed:
                ws.receive_json()
            assert closed.value.code == 4401


def test_foreign_origin_is_rejected(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        with (
            pytest.raises(WebSocketDisconnect) as closed,
            http.websocket_connect("/ws", headers={"origin": "https://evil.example"}),
        ):
            pass
        assert closed.value.code == 4403
        with http.websocket_connect(
            "/ws", headers={"origin": settings.allowed_origins[0]}
        ) as ws:  # origem permitida
            ws.send_json({"type": "auth", "token": "lixo"})
            with pytest.raises(WebSocketDisconnect):
                ws.receive_json()


def test_connection_is_closed_when_the_token_expires(settings: Settings) -> None:
    with TestClient(create_app(settings)) as http:
        register_login(http, "shortlived", "candidate")
        short_token = jwt.encode(
            {"sub": "shortlived", "exp": int(time.time()) + 2}, settings.secret_key, algorithm="HS256"
        )
        with connected(http, short_token) as ws, pytest.raises(WebSocketDisconnect) as closed:
            ws.receive_json()  # bloqueia até o servidor fechar por expiração
        assert closed.value.code == 4401


def test_message_crosses_api_instances_through_redis(settings: Settings) -> None:
    """Escrita numa instância, WebSocket em outra: só funciona porque o Pub/Sub é compartilhado."""
    with TestClient(create_app(settings)) as instance_a, TestClient(create_app(settings)) as instance_b:
        ctx = build_conversation(instance_a)
        with connected(instance_b, ctx["cand"]) as cand_on_b:
            res = instance_a.post(
                f"/chat/conversations/{ctx['conversation_id']}/messages",
                headers=bearer(ctx["rec"]),
                json={"message": "de A para B"},
            )
            assert res.status_code == 200
            assert receive_until(cand_on_b, is_type("new_message"))["message"] == "de A para B"


def test_disconnected_sockets_are_cleaned_up(settings: Settings) -> None:
    app = create_app(settings)
    with TestClient(app) as http:
        ctx = build_conversation(http)
        manager = app.state.ws_manager
        with connected(http, ctx["rec"]):
            assert manager.connection_count() == 1
        for _ in range(50):  # o cleanup roda no loop do servidor
            if manager.connection_count() == 0:
                break
            time.sleep(0.05)
        assert manager.connection_count() == 0
