"""Rate limiting com Redis (janela fixa, atômico via Lua).

O estado fica no Redis, então o limite vale para todas as instâncias da API — ao contrário do
limitador em memória da versão anterior. Se o Redis estiver fora do ar o limitador falha
"aberto" (registra o erro e deixa a requisição passar) para não derrubar a API inteira.
"""

from __future__ import annotations

import logging
from collections.abc import Awaitable, Callable
from dataclasses import dataclass

from fastapi import HTTPException, Request
from redis.asyncio import Redis
from redis.exceptions import RedisError

from app.core.config import RateLimit, Settings

logger = logging.getLogger(__name__)

_INCR_SCRIPT = """
local current = redis.call('INCR', KEYS[1])
if current == 1 then
  redis.call('EXPIRE', KEYS[1], ARGV[1])
end
return {current, redis.call('TTL', KEYS[1])}
"""


@dataclass(frozen=True, slots=True)
class HitResult:
    allowed: bool
    remaining: int
    retry_after: int


class RateLimiter:
    def __init__(self, redis: Redis, prefix: str = "sva:rl") -> None:
        self._redis = redis
        self._prefix = prefix
        self._script = redis.register_script(_INCR_SCRIPT)

    async def hit(self, scope: str, identifier: str, rate: RateLimit) -> HitResult:
        key = f"{self._prefix}:{scope}:{identifier}"
        current, ttl = await self._script(keys=[key], args=[rate.window_seconds])
        remaining = max(rate.limit - int(current), 0)
        return HitResult(int(current) <= rate.limit, remaining, max(int(ttl), 1))


def client_ip(request: Request) -> str:
    # Atrás de proxy, rode o uvicorn com --proxy-headers/--forwarded-allow-ips para que
    # `request.client` reflita o IP real do cliente.
    return request.client.host if request.client else "unknown"


RateLimitDependency = Callable[[Request], Awaitable[None]]


def rate_limit(scope: str, get_rate: Callable[[Settings], RateLimit]) -> RateLimitDependency:
    """Cria uma dependência FastAPI que aplica o limite ``get_rate(settings)`` por IP."""

    async def dependency(request: Request) -> None:
        settings: Settings = request.app.state.settings
        limiter: RateLimiter = request.app.state.rate_limiter
        rate = get_rate(settings)
        try:
            result = await limiter.hit(scope, client_ip(request), rate)
        except RedisError:
            logger.warning("Redis indisponível: rate limit '%s' ignorado", scope, exc_info=True)
            return
        if not result.allowed:
            raise HTTPException(
                status_code=429,
                detail=f"Rate limit exceeded: {rate.description}",
                headers={"Retry-After": str(result.retry_after)},
            )

    return dependency


default_rate_limit = rate_limit("default", lambda s: s.default_limit)
login_rate_limit = rate_limit("login", lambda s: s.login_limit)
