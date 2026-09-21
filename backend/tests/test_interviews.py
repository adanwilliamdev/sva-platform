from __future__ import annotations

from datetime import UTC, datetime

import httpx

from app.services.notifications import format_interview_date
from tests.helpers import apply, bearer, create_job, create_resume, register_and_login


async def setup(client: httpx.AsyncClient) -> tuple[str, str, dict]:
    rec = await register_and_login(client, "recInt", "recruiter")
    cand = await register_and_login(client, "candInt", "candidate")
    job = await create_job(client, rec, title="Vaga Teste")
    resume = await create_resume(client, cand)
    application = (await apply(client, cand, job["id"], resume["id"])).json()
    return rec, cand, application


async def test_recruiter_schedules_interview(client: httpx.AsyncClient) -> None:
    rec, _, application = await setup(client)
    res = await client.post(
        "/interviews/",
        headers=bearer(rec),
        json={
            "application_id": application["id"],
            "scheduled_at": "2026-09-01T14:00:00",
            "location": "https://meet.example.com/abc",
            "notes": "Entrevista técnica",
        },
    )
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "scheduled"
    assert body["job_title"] == "Vaga Teste"
    assert body["candidate_name"] == "candInt"


async def test_naive_datetime_is_utc_and_offsets_are_normalized(client: httpx.AsyncClient) -> None:
    rec, _, application = await setup(client)

    async def schedule(value: str) -> str:
        res = await client.post(
            "/interviews/",
            headers=bearer(rec),
            json={"application_id": application["id"], "scheduled_at": value},
        )
        assert res.status_code == 200
        return str(res.json()["scheduled_at"])

    naive = await schedule("2026-09-01T14:00:00")
    with_offset = await schedule("2026-09-01T11:00:00-03:00")
    assert datetime.fromisoformat(naive) == datetime(2026, 9, 1, 14, tzinfo=UTC)
    assert datetime.fromisoformat(with_offset) == datetime(2026, 9, 1, 14, tzinfo=UTC)


async def test_candidate_cannot_schedule(client: httpx.AsyncClient) -> None:
    _, cand, application = await setup(client)
    res = await client.post(
        "/interviews/",
        headers=bearer(cand),
        json={"application_id": application["id"], "scheduled_at": "2026-09-01T14:00:00"},
    )
    assert res.status_code == 403


async def test_recruiter_needs_to_own_the_job(client: httpx.AsyncClient) -> None:
    _, _, application = await setup(client)
    other = await register_and_login(client, "otherRec", "recruiter")
    res = await client.post(
        "/interviews/",
        headers=bearer(other),
        json={"application_id": application["id"], "scheduled_at": "2026-09-01T14:00:00"},
    )
    assert res.status_code == 403
    missing = await client.post(
        "/interviews/",
        headers=bearer(other),
        json={"application_id": 999, "scheduled_at": "2026-09-01T14:00:00"},
    )
    assert missing.status_code == 404


async def test_invalid_date_is_422(client: httpx.AsyncClient) -> None:
    rec, _, application = await setup(client)
    res = await client.post(
        "/interviews/",
        headers=bearer(rec),
        json={"application_id": application["id"], "scheduled_at": "amanhã"},
    )
    assert res.status_code == 422


async def test_candidate_sees_own_interview(client: httpx.AsyncClient) -> None:
    rec, cand, application = await setup(client)
    await client.post(
        "/interviews/",
        headers=bearer(rec),
        json={"application_id": application["id"], "scheduled_at": "2026-09-01T14:00:00"},
    )
    res = await client.get("/interviews/my", headers=bearer(cand))
    assert len(res.json()) == 1
    assert res.json()[0]["job_title"] == "Vaga Teste"


async def test_partial_update_and_cancel(client: httpx.AsyncClient) -> None:
    rec, cand, application = await setup(client)
    created = (
        await client.post(
            "/interviews/",
            headers=bearer(rec),
            json={"application_id": application["id"], "scheduled_at": "2026-09-01T14:00:00", "notes": "n"},
        )
    ).json()
    url = f"/interviews/{created['id']}"

    updated = await client.put(url, headers=bearer(rec), json={"location": "Sala 2"})
    assert updated.json()["location"] == "Sala 2"
    assert updated.json()["notes"] == "n"  # não enviado = preservado

    cleared = await client.put(url, headers=bearer(rec), json={"notes": None})
    assert cleared.json()["notes"] is None  # null explícito limpa o campo

    assert (await client.put(url, headers=bearer(rec), json={"scheduled_at": None})).status_code == 422
    assert (await client.put(url, headers=bearer(rec), json={"status": None})).status_code == 422
    assert (await client.put(url, headers=bearer(cand), json={"location": "x"})).status_code == 403

    assert (await client.delete(url, headers=bearer(rec))).json() == {"message": "Interview cancelled"}
    assert (await client.get("/interviews/my", headers=bearer(rec))).json()[0]["status"] == "cancelled"


def test_notification_date_uses_configured_timezone() -> None:
    utc = datetime(2026, 9, 1, 17, 0, tzinfo=UTC)
    assert format_interview_date(utc, "America/Sao_Paulo") == "01/09/2026 14:00"
    assert format_interview_date(utc, "UTC") == "01/09/2026 17:00"
