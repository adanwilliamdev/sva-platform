from __future__ import annotations

import asyncio
import json

import httpx

from tests.helpers import apply, bearer, create_job, create_resume, register_and_login


class TestJobs:
    async def test_only_recruiters_create_jobs(self, client: httpx.AsyncClient) -> None:
        token = await register_and_login(client, "cand1", "candidate")
        res = await client.post(
            "/jobs/", headers=bearer(token), json={"title": "X", "company": "Y", "description": "Z"}
        )
        assert res.status_code == 403
        assert res.json()["detail"] == "Only recruiters can post jobs"

    async def test_recruiter_creates_and_public_list_shows_it(self, client: httpx.AsyncClient) -> None:
        token = await register_and_login(client, "rec1", "recruiter")
        job = await create_job(client, token)
        assert job["is_active"] is True
        res = await client.get("/jobs/")  # endpoint público (sem token)
        assert res.status_code == 200
        assert any(j["id"] == job["id"] for j in res.json())

    async def test_job_validation(self, client: httpx.AsyncClient) -> None:
        token = await register_and_login(client, "rec1", "recruiter")
        res = await client.post(
            "/jobs/", headers=bearer(token), json={"title": "  ", "company": "Y", "description": "Z"}
        )
        assert res.status_code == 422

    async def test_closing_removes_from_active_list_and_only_owner_can(
        self, client: httpx.AsyncClient
    ) -> None:
        owner = await register_and_login(client, "own", "recruiter")
        other = await register_and_login(client, "oth", "recruiter")
        job = await create_job(client, owner)

        assert (await client.put(f"/jobs/{job['id']}?is_active=0", headers=bearer(other))).status_code == 403
        closed = await client.put(f"/jobs/{job['id']}?is_active=0", headers=bearer(owner))
        assert closed.json()["message"] == "Vaga encerrada com sucesso"

        assert (await client.get("/jobs/")).json() == []
        assert len((await client.get("/jobs/?active_only=false")).json()) == 1
        assert len((await client.get("/jobs/recruiter", headers=bearer(owner))).json()) == 1

        reopened = await client.put(f"/jobs/{job['id']}?is_active=1", headers=bearer(owner))
        assert reopened.json()["message"] == "Vaga reativada com sucesso"
        assert len((await client.get("/jobs/")).json()) == 1

    async def test_pagination(self, client: httpx.AsyncClient) -> None:
        token = await register_and_login(client, "rec1", "recruiter")
        for i in range(5):
            await create_job(client, token, title=f"Vaga {i}")
        page = await client.get("/jobs/?skip=1&limit=2")
        assert [j["title"] for j in page.json()] == ["Vaga 1", "Vaga 2"]
        assert (await client.get("/jobs/?limit=0")).status_code == 422
        assert (await client.get("/jobs/?limit=501")).status_code == 422

    async def test_invalid_id_is_422_and_missing_is_404(self, client: httpx.AsyncClient) -> None:
        token = await register_and_login(client, "r", "recruiter")
        assert (await client.get("/jobs/abc", headers=bearer(token))).status_code == 422
        assert (await client.get("/jobs/0", headers=bearer(token))).status_code == 422
        assert (await client.get("/jobs/999", headers=bearer(token))).status_code == 404
        # maior que o INTEGER do PostgreSQL: deve ser rejeitado, nunca virar 500
        assert (await client.get("/jobs/99999999999", headers=bearer(token))).status_code == 422

    async def test_get_job_requires_authentication(self, client: httpx.AsyncClient) -> None:
        token = await register_and_login(client, "r", "recruiter")
        job = await create_job(client, token)
        assert (await client.get(f"/jobs/{job['id']}")).status_code == 401


class TestApplications:
    async def test_candidate_applies_and_score_is_computed(self, client: httpx.AsyncClient) -> None:
        rec = await register_and_login(client, "rec2", "recruiter")
        cand = await register_and_login(client, "cand2", "candidate")
        job = await create_job(client, rec)
        resume = await create_resume(client, cand, ["Python", "Django", "SQL"])

        res = await apply(client, cand, job["id"], resume["id"])
        assert res.status_code == 200
        assert res.json()["compatibility_score"] > 0
        assert res.json()["status"] == "pending"

    async def test_rejects_duplicate_application(self, client: httpx.AsyncClient) -> None:
        rec = await register_and_login(client, "rec3", "recruiter")
        cand = await register_and_login(client, "cand3", "candidate")
        job = await create_job(client, rec)
        resume = await create_resume(client, cand)
        await apply(client, cand, job["id"], resume["id"])
        res = await apply(client, cand, job["id"], resume["id"])
        assert res.status_code == 400
        assert res.json()["detail"] == "Already applied"

    async def test_concurrent_applications_create_exactly_one(self, client: httpx.AsyncClient) -> None:
        rec = await register_and_login(client, "rec3", "recruiter")
        cand = await register_and_login(client, "cand3", "candidate")
        job = await create_job(client, rec)
        resume = await create_resume(client, cand)

        results = await asyncio.gather(*(apply(client, cand, job["id"], resume["id"]) for _ in range(6)))
        assert sorted(r.status_code for r in results) == [200, 400, 400, 400, 400, 400]
        mine = await client.get("/applications/my", headers=bearer(cand))
        assert len(mine.json()) == 1

    async def test_recruiter_cannot_apply_and_resume_must_be_own_and_job_open(
        self, client: httpx.AsyncClient
    ) -> None:
        rec = await register_and_login(client, "rec4", "recruiter")
        a = await register_and_login(client, "candA", "candidate")
        b = await register_and_login(client, "candB", "candidate")
        job = await create_job(client, rec)
        resume_a = await create_resume(client, a)
        resume_b = await create_resume(client, b)

        assert (await apply(client, rec, job["id"], resume_a["id"])).status_code == 403
        assert (
            await apply(client, b, job["id"], resume_a["id"])
        ).status_code == 404  # currículo de outra pessoa
        await client.put(f"/jobs/{job['id']}?is_active=0", headers=bearer(rec))
        closed = await apply(client, b, job["id"], resume_b["id"])
        assert closed.status_code == 400
        assert closed.json()["detail"] == "Job is not accepting applications"

    async def test_ids_out_of_range_are_422(self, client: httpx.AsyncClient) -> None:
        cand = await register_and_login(client, "cand", "candidate")
        res = await apply(client, cand, 99999999999, 1)
        assert res.status_code == 422

    async def test_visibility_per_role(self, client: httpx.AsyncClient) -> None:
        rec_a = await register_and_login(client, "recA", "recruiter")
        rec_b = await register_and_login(client, "recB", "recruiter")
        cand = await register_and_login(client, "candX", "candidate")
        job = await create_job(client, rec_a, title="Vaga A")
        resume = await create_resume(client, cand)
        await apply(client, cand, job["id"], resume["id"])

        assert (await client.get(f"/applications/job/{job['id']}", headers=bearer(rec_b))).status_code == 403
        ok = await client.get(f"/applications/job/{job['id']}", headers=bearer(rec_a))
        assert len(ok.json()) == 1
        assert ok.json()[0]["candidate_name"] == "candX"

        mine = await client.get("/applications/my", headers=bearer(cand))
        assert mine.json()[0]["job_title"] == "Vaga A"
        assert mine.json()[0]["job_company"] == "TechCorp"

    async def test_status_update(self, client: httpx.AsyncClient) -> None:
        rec = await register_and_login(client, "rec5", "recruiter")
        other = await register_and_login(client, "rec6", "recruiter")
        cand = await register_and_login(client, "cand5", "candidate")
        job = await create_job(client, rec)
        resume = await create_resume(client, cand)
        application = (await apply(client, cand, job["id"], resume["id"])).json()
        url = f"/applications/{application['id']}/status"

        assert (await client.put(f"{url}?status=accepted", headers=bearer(other))).status_code == 403
        assert (await client.put(f"{url}?status=foo", headers=bearer(rec))).status_code == 422
        assert (
            await client.put("/applications/999/status?status=accepted", headers=bearer(rec))
        ).status_code == 404
        ok = await client.put(f"{url}?status=accepted", headers=bearer(rec))
        assert ok.json()["message"] == "Application status updated to accepted"
        mine = await client.get("/applications/my", headers=bearer(cand))
        assert mine.json()[0]["status"] == "accepted"


class TestAnalytics:
    async def test_consolidates_recruiter_metrics(self, client: httpx.AsyncClient) -> None:
        rec = await register_and_login(client, "recAn", "recruiter")
        cand = await register_and_login(client, "candAn", "candidate")
        job = await create_job(client, rec)
        resume = await create_resume(client, cand, ["Python", "Django", "SQL"])
        application = (await apply(client, cand, job["id"], resume["id"])).json()
        await client.put(f"/applications/{application['id']}/status?status=accepted", headers=bearer(rec))

        res = await client.get("/analytics/recruiter", headers=bearer(rec))
        assert res.status_code == 200
        body = res.json()
        assert body["total_jobs"] == 1
        assert body["active_jobs"] == 1
        assert body["total_applications"] == 1
        assert body["approval_rate"] == 100
        assert body["avg_compatibility_score"] > 0
        assert body["status_breakdown"] == {"pending": 0, "reviewed": 0, "accepted": 1, "rejected": 0}
        assert len(body["applications_trend_7d"]) == 7
        assert body["applications_trend_7d"][-1]["count"] == 1
        assert body["top_candidates"][0]["candidate_name"] == "candAn"
        assert body["jobs"][0]["applications"] == 1

    async def test_ranking_and_averages_across_jobs(self, client: httpx.AsyncClient) -> None:
        rec = await register_and_login(client, "recAn", "recruiter")
        other_rec = await register_and_login(client, "recOther", "recruiter")
        c1 = await register_and_login(client, "c1", "candidate")
        c2 = await register_and_login(client, "c2", "candidate")
        popular = await create_job(client, rec, title="Popular")
        quiet = await create_job(client, rec, title="Quieta", skills_required=json.dumps(["Rust"]))
        await create_job(client, rec, title="Vazia")
        foreign = await create_job(client, other_rec, title="De outro recrutador")

        r1, r2 = (
            await create_resume(client, c1, ["Python", "Django", "SQL"]),
            await create_resume(client, c2, ["Marketing"]),
        )
        await apply(client, c1, popular["id"], r1["id"])
        await apply(client, c2, popular["id"], r2["id"])
        await apply(client, c1, quiet["id"], r1["id"])
        await apply(client, c1, foreign["id"], r1["id"])  # não pode contar para `rec`

        body = (await client.get("/analytics/recruiter", headers=bearer(rec))).json()
        assert body["total_jobs"] == 3
        assert body["total_applications"] == 3
        assert [j["title"] for j in body["jobs"]] == [
            "Popular",
            "Quieta",
            "Vazia",
        ]  # por candidaturas, depois id
        assert [j["applications"] for j in body["jobs"]] == [2, 1, 0]
        assert body["jobs"][2]["avg_score"] == 0
        assert (
            body["top_candidates"][0]["compatibility_score"]
            >= body["top_candidates"][-1]["compatibility_score"]
        )
        assert all(c["job_title"] != "De outro recrutador" for c in body["top_candidates"])

    async def test_empty_recruiter(self, client: httpx.AsyncClient) -> None:
        rec = await register_and_login(client, "vazio", "recruiter")
        body = (await client.get("/analytics/recruiter", headers=bearer(rec))).json()
        assert body["total_jobs"] == 0
        assert body["approval_rate"] == 0
        assert body["avg_compatibility_score"] == 0
        assert body["top_jobs"] == [] and body["top_candidates"] == []
        assert len(body["applications_trend_7d"]) == 7

    async def test_candidates_cannot_access(self, client: httpx.AsyncClient) -> None:
        token = await register_and_login(client, "candNo", "candidate")
        assert (await client.get("/analytics/recruiter", headers=bearer(token))).status_code == 403
