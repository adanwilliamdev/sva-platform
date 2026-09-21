from __future__ import annotations

from pathlib import Path

import httpx

from app.core.config import Settings
from app.services.file_processor import extract_text_sync
from tests.helpers import apply, bearer, create_job, create_resume, register_and_login

FIXTURES = Path(__file__).parent / "fixtures"


def fixture(name: str) -> bytes:
    return (FIXTURES / name).read_bytes()


async def test_without_file_raw_text_comes_from_skills(client: httpx.AsyncClient) -> None:
    cand = await register_and_login(client, "c1", "candidate")
    res = await client.post(
        "/resumes/", headers=bearer(cand), data={"title": "CV", "skills": '["Python","Django"]'}
    )
    assert res.status_code == 200
    assert res.json()["raw_text"] == "Python Django"


async def test_pdf_upload_extracts_text(client: httpx.AsyncClient) -> None:
    cand = await register_and_login(client, "c2", "candidate")
    res = await client.post(
        "/resumes/",
        headers=bearer(cand),
        data={"title": "CV PDF"},
        files={"file": ("curriculo.pdf", fixture("curriculo.pdf"), "application/pdf")},
    )
    assert res.status_code == 200
    assert "Django" in res.json()["raw_text"]
    assert res.json()["file_name"] == "curriculo.pdf"
    assert "file_url" not in res.json()  # caminho interno do servidor não é exposto


async def test_docx_upload_extracts_text(client: httpx.AsyncClient) -> None:
    cand = await register_and_login(client, "c3", "candidate")
    res = await client.post(
        "/resumes/",
        headers=bearer(cand),
        data={"title": "CV DOCX"},
        files={"file": ("curriculo.docx", fixture("curriculo.docx"), "application/octet-stream")},
    )
    assert res.status_code == 200
    assert "Spark" in res.json()["raw_text"]


async def test_upload_is_saved_on_disk_with_server_generated_name(
    client: httpx.AsyncClient, settings: Settings
) -> None:
    cand = await register_and_login(client, "c2", "candidate")
    await client.post(
        "/resumes/",
        headers=bearer(cand),
        data={"title": "CV"},
        files={"file": ("../../etc/passwd.pdf", fixture("curriculo.pdf"), "application/pdf")},
    )
    saved = list((settings.upload_dir / "resumes").glob("resume_*.pdf"))
    assert saved, "arquivo deveria ter sido salvo"
    assert all(".." not in p.name for p in saved)


async def test_rejects_invalid_extension_empty_and_large_files(client: httpx.AsyncClient) -> None:
    cand = await register_and_login(client, "c4", "candidate")

    async def post(name: str, content: bytes) -> httpx.Response:
        return await client.post(
            "/resumes/", headers=bearer(cand), data={"title": "CV"}, files={"file": (name, content)}
        )

    assert (await post("virus.exe", b"x")).status_code == 400
    assert (await post("vazio.pdf", b"")).status_code == 400
    big = await post("grande.pdf", b"\x01" * (6 * 1024 * 1024))
    assert big.status_code == 400
    assert "muito grande" in big.json()["detail"]


async def test_recruiter_cannot_create_resume(client: httpx.AsyncClient) -> None:
    rec = await register_and_login(client, "r1", "recruiter")
    res = await client.post("/resumes/", headers=bearer(rec), data={"title": "CV"})
    assert res.status_code == 403


async def test_title_is_required(client: httpx.AsyncClient) -> None:
    cand = await register_and_login(client, "c1", "candidate")
    assert (await client.post("/resumes/", headers=bearer(cand), data={"title": "   "})).status_code == 422
    assert (await client.post("/resumes/", headers=bearer(cand), data={"skills": "x"})).status_code == 422


async def test_read_access_control(client: httpx.AsyncClient) -> None:
    rec = await register_and_login(client, "r2", "recruiter")
    outsider = await register_and_login(client, "r3", "recruiter")
    cand = await register_and_login(client, "c5", "candidate")
    stranger = await register_and_login(client, "c6", "candidate")
    job = await create_job(client, rec)
    resume = await create_resume(client, cand)

    async def get(token: str) -> int:
        return (await client.get(f"/resumes/{resume['id']}", headers=bearer(token))).status_code

    assert await get(cand) == 200
    assert await get(stranger) == 403
    assert await get(rec) == 403  # ainda não se candidatou a uma vaga dele
    await apply(client, cand, job["id"], resume["id"])
    assert await get(rec) == 200
    assert await get(outsider) == 403


async def test_delete_unless_used_in_application(client: httpx.AsyncClient, settings: Settings) -> None:
    rec = await register_and_login(client, "r4", "recruiter")
    cand = await register_and_login(client, "c7", "candidate")
    job = await create_job(client, rec)
    used = await create_resume(client, cand)
    free = (
        await client.post(
            "/resumes/",
            headers=bearer(cand),
            data={"title": "livre"},
            files={"file": ("a.pdf", fixture("curriculo.pdf"))},
        )
    ).json()
    await apply(client, cand, job["id"], used["id"])
    files_before = list((settings.upload_dir / "resumes").glob("*"))

    assert (await client.delete(f"/resumes/{used['id']}", headers=bearer(cand))).status_code == 409
    assert (await client.delete(f"/resumes/{free['id']}", headers=bearer(cand))).status_code == 200
    assert len((await client.get("/resumes/", headers=bearer(cand))).json()) == 1
    assert (
        len(list((settings.upload_dir / "resumes").glob("*"))) == len(files_before) - 1
    )  # arquivo removido do disco


def test_extracted_text_never_contains_nul_bytes() -> None:
    """PostgreSQL rejeita \\x00 em colunas de texto; a extração precisa removê-lo."""
    text = extract_text_sync("curriculo.pdf", fixture("curriculo.pdf"))
    assert text
    assert "\x00" not in text


def test_corrupt_files_do_not_crash_extraction() -> None:
    assert extract_text_sync("quebrado.pdf", b"isto nao e um pdf") == ""
    assert extract_text_sync("quebrado.docx", b"isto nao e um docx") == ""
