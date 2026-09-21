"""Aplicação FastAPI: montagem, ciclo de vida (banco, Redis, WebSocket) e roteamento."""

from __future__ import annotations

import logging
from collections.abc import AsyncIterator
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.api.routes import analytics, applications, auth, chat, health, interviews, jobs, resumes, ws
from app.core.config import Settings, get_settings
from app.core.errors import register_error_handlers
from app.core.middleware import SecurityHeadersMiddleware
from app.core.rate_limit import RateLimiter, default_rate_limit
from app.core.redis import create_redis
from app.db.session import create_engine, create_sessionmaker
from app.realtime.manager import ConnectionManager

logger = logging.getLogger("sva")


@asynccontextmanager
async def lifespan(app: FastAPI) -> AsyncIterator[None]:
    settings: Settings = app.state.settings
    settings.upload_dir.mkdir(parents=True, exist_ok=True)

    engine = create_engine(settings)
    redis = create_redis(settings)
    manager = ConnectionManager()

    app.state.engine = engine
    app.state.sessionmaker = create_sessionmaker(engine)
    app.state.redis = redis
    app.state.rate_limiter = RateLimiter(redis)
    app.state.ws_manager = manager

    manager.start(redis)
    logger.info("SVA API pronta (%s)", settings.environment)
    try:
        yield
    finally:
        await manager.stop()
        await redis.aclose()
        await engine.dispose()


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or get_settings()
    app = FastAPI(
        title="SVA - Sua Vaga Aqui",
        description="API da plataforma de recrutamento com matching inteligente entre candidatos e vagas.",
        version="3.0.0",
        lifespan=lifespan,
    )
    app.state.settings = settings

    app.add_middleware(SecurityHeadersMiddleware)
    app.add_middleware(
        CORSMiddleware,
        allow_origins=settings.allowed_origins,
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )
    register_error_handlers(app)

    app.include_router(health.router)
    for router in (
        auth.router,
        resumes.router,
        jobs.router,
        applications.router,
        chat.router,
        interviews.router,
        analytics.router,
    ):
        app.include_router(router, dependencies=[Depends(default_rate_limit)])
    app.include_router(ws.router)
    return app


app = create_app()
