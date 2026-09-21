"""Handlers de erro: mantêm o contrato ``{"detail": "<mensagem>"}`` da API."""

from __future__ import annotations

import logging
from typing import Any

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

logger = logging.getLogger(__name__)

_LOCATION_PREFIXES = {"body", "query", "path", "form", "header", "cookie"}


def _format_error(error: dict[str, Any]) -> str:
    loc = [str(p) for p in error.get("loc", ()) if p != "__root__"]
    if loc and loc[0] in _LOCATION_PREFIXES:
        loc = loc[1:]
    message = str(error.get("msg", "invalid"))
    message = message.removeprefix("Value error, ")  # prefixo que o pydantic adiciona a ValueError
    return f"{'.'.join(loc)}: {message}" if loc else message


async def validation_error_handler(_: Request, exc: RequestValidationError) -> JSONResponse:
    """422 com ``detail`` em *string* (e não lista), para o frontend exibir direto num toast.

    A lista estruturada continua disponível em ``errors`` (útil para erros por campo).
    """
    errors = [
        {"loc": [str(p) for p in e.get("loc", ())], "msg": _format_error(e), "type": e.get("type", "")}
        for e in exc.errors()
    ]
    detail = "; ".join(_format_error(e) for e in exc.errors())
    return JSONResponse(status_code=422, content={"detail": detail, "errors": errors})


async def unhandled_error_handler(request: Request, exc: Exception) -> JSONResponse:
    logger.exception("Erro não tratado em %s %s", request.method, request.url.path, exc_info=exc)
    return JSONResponse(status_code=500, content={"detail": "Internal Server Error"})


def register_error_handlers(app: FastAPI) -> None:
    app.add_exception_handler(RequestValidationError, validation_error_handler)  # type: ignore[arg-type]
    app.add_exception_handler(Exception, unhandled_error_handler)
