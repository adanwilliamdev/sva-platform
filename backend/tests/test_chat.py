from __future__ import annotations

import asyncio

import httpx

from tests.helpers import apply, bearer, create_job, create_resume, register_and_login


async def setup(client: httpx.AsyncClient) -> dict:
    rec = await register_and_login(client, "recChat", "recruiter")
    cand = await register_and_login(client, "candChat", "candidate")
    outsider = await register_and_login(client, "outChat", "candidate")
    job = await create_job(client, rec)
    resume = await create_resume(client, cand)
    await apply(client, cand, job["id"], resume["id"])
    return {"rec": rec, "cand": cand, "outsider": outsider, "job": job}


async def start(client: httpx.AsyncClient, ctx: dict, **body: object) -> httpx.Response:
    return await client.post(
        f"/chat/conversations/{ctx['job']['id']}/start", headers=bearer(ctx["rec"]), json=body
    )


async def test_recruiter_starts_conversation_and_it_is_idempotent(client: httpx.AsyncClient) -> None:
    ctx = await setup(client)
    first = await start(client, ctx)
    assert first.status_code == 200
    assert first.json()["message"] == "Conversa iniciada"
    second = await start(client, ctx)
    assert second.json()["message"] == "Conversa já existe"
    assert second.json()["conversation_id"] == first.json()["conversation_id"]


async def test_start_works_without_a_request_body(client: httpx.AsyncClient) -> None:
    ctx = await setup(client)
    res = await client.post(f"/chat/conversations/{ctx['job']['id']}/start", headers=bearer(ctx["rec"]))
    assert res.status_code == 200


async def test_concurrent_starts_create_a_single_conversation(client: httpx.AsyncClient) -> None:
    ctx = await setup(client)
    results = await asyncio.gather(*(start(client, ctx) for _ in range(6)))
    assert {r.status_code for r in results} == {200}
    assert len({r.json()["conversation_id"] for r in results}) == 1


async def test_start_authorization_and_errors(client: httpx.AsyncClient) -> None:
    ctx = await setup(client)
    other_rec = await register_and_login(client, "otherRec", "recruiter")
    job_id = ctx["job"]["id"]

    as_candidate = await client.post(f"/chat/conversations/{job_id}/start", headers=bearer(ctx["cand"]))
    assert as_candidate.status_code == 403
    not_owner = await client.post(f"/chat/conversations/{job_id}/start", headers=bearer(other_rec))
    assert not_owner.status_code == 403
    assert not_owner.json()["detail"] == "You are not the owner of this job"
    assert (await client.post("/chat/conversations/999/start", headers=bearer(ctx["rec"]))).status_code == 404
    unknown_candidate = await start(client, ctx, candidate_id=12345)
    assert unknown_candidate.status_code == 404
    assert unknown_candidate.json()["detail"] == "No candidate found for this job"


async def test_participants_exchange_messages_and_unread_count(client: httpx.AsyncClient) -> None:
    ctx = await setup(client)
    conv_id = (await start(client, ctx)).json()["conversation_id"]
    url = f"/chat/conversations/{conv_id}/messages"

    sent = await client.post(url, headers=bearer(ctx["rec"]), json={"message": "  Olá, tudo bem?  "})
    assert sent.status_code == 200
    assert sent.json()["message"] == "Olá, tudo bem?"  # espaços aparados
    await client.post(url, headers=bearer(ctx["rec"]), json={"message": "Podemos conversar?"})

    listing = (await client.get("/chat/conversations", headers=bearer(ctx["cand"]))).json()
    assert listing[0]["unread_count"] == 2
    assert listing[0]["last_message"] == "Podemos conversar?"
    assert listing[0]["job_title"] == ctx["job"]["title"]
    assert listing[0]["recruiter_name"] == "recChat"
    assert (await client.get("/chat/conversations", headers=bearer(ctx["rec"]))).json()[0][
        "unread_count"
    ] == 0

    messages = (await client.get(url, headers=bearer(ctx["cand"]))).json()  # abrir marca como lidas
    assert [m["message"] for m in messages] == ["Olá, tudo bem?", "Podemos conversar?"]
    assert (await client.get("/chat/conversations", headers=bearer(ctx["cand"]))).json()[0][
        "unread_count"
    ] == 0


async def test_non_participant_is_forbidden_and_unknown_is_404(client: httpx.AsyncClient) -> None:
    ctx = await setup(client)
    conv_id = (await start(client, ctx)).json()["conversation_id"]
    url = f"/chat/conversations/{conv_id}/messages"

    assert (await client.get(url, headers=bearer(ctx["outsider"]))).status_code == 403
    assert (
        await client.post(url, headers=bearer(ctx["outsider"]), json={"message": "oi"})
    ).status_code == 403
    assert (
        await client.get("/chat/conversations/999/messages", headers=bearer(ctx["rec"]))
    ).status_code == 404
    assert (await client.get("/chat/conversations", headers=bearer(ctx["outsider"]))).json() == []


async def test_message_validation(client: httpx.AsyncClient) -> None:
    ctx = await setup(client)
    conv_id = (await start(client, ctx)).json()["conversation_id"]
    url = f"/chat/conversations/{conv_id}/messages"
    for bad in ("", "    ", "x" * 5001):
        res = await client.post(url, headers=bearer(ctx["rec"]), json={"message": bad})
        assert res.status_code == 422


async def test_conversations_are_sorted_by_latest_activity(client: httpx.AsyncClient) -> None:
    rec = await register_and_login(client, "recSort", "recruiter")
    cand = await register_and_login(client, "candSort", "candidate")
    resume = await create_resume(client, cand)
    conversations = []
    for title in ("Primeira", "Segunda"):
        job = await create_job(client, rec, title=title)
        await apply(client, cand, job["id"], resume["id"])
        res = await client.post(f"/chat/conversations/{job['id']}/start", headers=bearer(rec))
        conversations.append(res.json()["conversation_id"])

    order = [c["job_title"] for c in (await client.get("/chat/conversations", headers=bearer(rec))).json()]
    assert order == ["Segunda", "Primeira"]  # mais nova primeiro

    await client.post(
        f"/chat/conversations/{conversations[0]}/messages", headers=bearer(rec), json={"message": "oi"}
    )
    order = [c["job_title"] for c in (await client.get("/chat/conversations", headers=bearer(rec))).json()]
    assert order == ["Primeira", "Segunda"]  # mensagem nova sobe a conversa
