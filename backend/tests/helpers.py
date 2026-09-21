from __future__ import annotations

import json
from collections.abc import Sequence
from typing import Any

import httpx


def bearer(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


async def register_and_login(client: httpx.AsyncClient, username: str, user_type: str) -> str:
    await client.post(
        "/auth/register",
        json={
            "email": f"{username}@teste.com",
            "username": username,
            "password": "senha123",
            "full_name": username,
            "user_type": user_type,
        },
    )
    res = await client.post("/auth/login", json={"username": username, "password": "senha123"})
    assert res.status_code == 200, res.text
    return str(res.json()["access_token"])


async def create_job(client: httpx.AsyncClient, token: str, **overrides: Any) -> dict[str, Any]:
    payload = {
        "title": "Desenvolvedor Python",
        "company": "TechCorp",
        "description": "Vaga para desenvolvedor Python pleno",
        "requirements": "3 anos de experiencia",
        "skills_required": json.dumps(["Python", "Django", "SQL"]),
        "location": "Remoto",
        "salary_range": "R$ 8.000",
        **overrides,
    }
    res = await client.post("/jobs/", headers=bearer(token), json=payload)
    assert res.status_code == 200, res.text
    return dict(res.json())


async def create_resume(
    client: httpx.AsyncClient, token: str, skills: Sequence[str] = ("Python",)
) -> dict[str, Any]:
    res = await client.post(
        "/resumes/", headers=bearer(token), data={"title": "CV", "skills": json.dumps(list(skills))}
    )
    assert res.status_code == 200, res.text
    return dict(res.json())


async def apply(client: httpx.AsyncClient, token: str, job_id: int, resume_id: int) -> httpx.Response:
    return await client.post(
        "/applications/", headers=bearer(token), json={"job_id": job_id, "resume_id": resume_id}
    )
