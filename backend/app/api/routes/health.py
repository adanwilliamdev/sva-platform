from __future__ import annotations

from fastapi import APIRouter, Response
from redis.exceptions import RedisError
from sqlalchemy import text
from sqlalchemy.exc import SQLAlchemyError

from app.api.deps import DbSession, RedisDep

router = APIRouter(tags=["health"])


@router.get("/")
async def root() -> dict[str, str]:
    return {"message": "Welcome to SVA - Sua Vaga Aqui API"}


@router.get("/health")
async def health() -> dict[str, str]:
    """Liveness: o processo está de pé."""
    return {"status": "healthy"}


@router.get("/health/ready")
async def ready(response: Response, db: DbSession, redis: RedisDep) -> dict[str, object]:
    """Readiness: PostgreSQL e Redis respondem."""
    checks: dict[str, str] = {}
    try:
        await db.execute(text("SELECT 1"))
        checks["database"] = "ok"
    except SQLAlchemyError:
        checks["database"] = "error"
    try:
        await redis.ping()
        checks["redis"] = "ok"
    except RedisError:
        checks["redis"] = "error"

    healthy = all(v == "ok" for v in checks.values())
    if not healthy:
        response.status_code = 503
    return {"status": "healthy" if healthy else "unhealthy", "checks": checks}
