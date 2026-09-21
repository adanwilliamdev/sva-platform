from __future__ import annotations

from pydantic import BaseModel

from app.models.enums import ApplicationStatus


class StatusBreakdown(BaseModel):
    pending: int
    reviewed: int
    accepted: int
    rejected: int


class TrendPoint(BaseModel):
    date: str  # YYYY-MM-DD (UTC)
    count: int


class JobSummary(BaseModel):
    job_id: int
    title: str
    company: str
    is_active: bool
    applications: int
    avg_score: float


class TopCandidate(BaseModel):
    application_id: int
    candidate_name: str
    job_title: str | None
    job_id: int
    status: ApplicationStatus
    compatibility_score: float


class RecruiterAnalytics(BaseModel):
    total_jobs: int
    active_jobs: int
    total_applications: int
    approval_rate: float
    avg_compatibility_score: float
    status_breakdown: StatusBreakdown
    applications_trend_7d: list[TrendPoint]
    top_jobs: list[JobSummary]
    top_candidates: list[TopCandidate]
    jobs: list[JobSummary]
