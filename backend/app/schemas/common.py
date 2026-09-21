from __future__ import annotations

from typing import Annotated

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

# Limite do INTEGER do PostgreSQL: ids maiores estourariam no driver (500) em vez de virar 404/422.
PG_MAX_INT = 2_147_483_647
EntityId = Annotated[int, Field(gt=0, le=PG_MAX_INT)]

# Texto obrigatório, sem espaços nas pontas.
RequiredText = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1)]


class ORMModel(BaseModel):
    """Base para respostas construídas a partir de objetos SQLAlchemy."""

    model_config = ConfigDict(from_attributes=True)


class MessageResponse(BaseModel):
    message: str
