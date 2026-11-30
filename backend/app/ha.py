"""Read trip entities from Home Assistant. The token never leaves this process."""

from __future__ import annotations

import asyncio
import time
from typing import Any

import httpx

from .config import Settings
from .entities import LATEST, STATS, TRACK
from .snapshot import Snapshot


class TokenMissing(Exception):
    """HA_LONG_LIVED_TOKEN is empty."""


class HaUpstreamError(Exception):
    def __init__(self, status_code: int, message: str) -> None:
        super().__init__(message)
        self.status_code = status_code
        self.message = message


class HaClient:
    def __init__(
        self,
        settings: Settings,
        transport: httpx.BaseTransport | None = None,
        ttl: float = 15.0,
    ) -> None:
        self.settings = settings
        self._transport = transport
        self._ttl = ttl
        self._lock = asyncio.Lock()
        self._cache: tuple[float, Snapshot] | None = None

    async def load(self, refresh: bool = False) -> Snapshot:
        if not self.settings.token:
            raise TokenMissing()
        now = time.monotonic()
        if not refresh and self._cache and now - self._cache[0] < self._ttl:
            return self._cache[1]
        async with self._lock:
            now = time.monotonic()
            if not refresh and self._cache and now - self._cache[0] < self._ttl:
                return self._cache[1]
            snapshot = await self._fetch()
            self._cache = (time.monotonic(), snapshot)
            return snapshot

    async def _fetch(self) -> Snapshot:
        headers = {
            "Authorization": f"Bearer {self.settings.token}",
            "Accept": "application/json",
        }
        ids = (STATS, LATEST, TRACK)

        async def one(client: httpx.AsyncClient, entity_id: str) -> dict[str, Any]:
            url = f"{self.settings.base_url}/api/states/{entity_id}"
            response = await client.get(url, headers=headers)
            if response.status_code == 401:
                raise HaUpstreamError(502, "Home Assistant 拒绝了长期访问令牌")
            if response.status_code == 404:
                raise HaUpstreamError(502, f"Home Assistant 里没有实体 {entity_id}")
            if response.status_code != 200:
                raise HaUpstreamError(502, f"读取 Home Assistant 失败（HTTP {response.status_code}）")
            payload = response.json()
            if not isinstance(payload, dict):
                raise HaUpstreamError(502, "Home Assistant 返回了无法识别的内容")
            return payload

        try:
            async with httpx.AsyncClient(
                transport=self._transport,
                timeout=httpx.Timeout(20.0),
                follow_redirects=False,
            ) as client:
                stats, latest, track = await asyncio.gather(*(one(client, entity_id) for entity_id in ids))
        except HaUpstreamError:
            raise
        except httpx.HTTPError as exc:
            raise HaUpstreamError(502, "连不上 Home Assistant") from exc
        return Snapshot(stats=stats, latest=latest, track=track)
