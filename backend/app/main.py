"""FastAPI service. The phone talks only to this process."""

from __future__ import annotations

import logging
import os
from collections.abc import Callable
from datetime import datetime
from typing import Any

import uvicorn
from fastapi import FastAPI, Request
from fastapi.responses import JSONResponse

from .config import Settings
from .ha import HaClient, HaUpstreamError, TokenMissing
from .mapping import SHANGHAI, build_detail, build_summary, build_trips, map_latest_detail, map_track
from .schemas import Summary, Track, TripDetail, TripList
from .snapshot import FixtureSource, Snapshot, load_snapshot


class TripNotFound(Exception):
    """The requested id is not on the exposed recent-trip list."""


def create_app(
    source: Any | None = None,
    clock: Callable[[], datetime] | None = None,
) -> FastAPI:
    settings = Settings.from_env()
    if source is None:
        fixture = os.environ.get("HA_FIXTURE_FILE", "").strip()
        if fixture:
            snapshot, fixture_now = load_snapshot(fixture)
            source = FixtureSource(snapshot)
            if clock is None and fixture_now is not None:
                frozen_now = fixture_now
                clock = lambda: frozen_now  # noqa: E731 — bind the fixture clock
        else:
            source = HaClient(settings)

    app = FastAPI(title="零跑行程", version="0.1.0")
    app.state.source = source
    app.state.clock = clock or (lambda: datetime.now(SHANGHAI))

    @app.exception_handler(TokenMissing)
    async def missing_token(_request: Request, _exc: TokenMissing) -> JSONResponse:
        return JSONResponse(status_code=503, content={"detail": "后端没有配置 HA_LONG_LIVED_TOKEN"})

    @app.exception_handler(HaUpstreamError)
    async def upstream(_request: Request, exc: HaUpstreamError) -> JSONResponse:
        return JSONResponse(status_code=exc.status_code, content={"detail": exc.message})

    @app.exception_handler(TripNotFound)
    async def missing_trip(_request: Request, _exc: TripNotFound) -> JSONResponse:
        return JSONResponse(status_code=404, content={"detail": "这段行程不在最近列表里"})

    @app.get("/")
    def root() -> dict[str, str]:
        return {
            "service": "零跑行程",
            "health": "/api/health",
            "summary": "/api/summary",
            "trips": "/api/trips",
            "latest": "/api/trips/latest",
            "track": "/api/trips/latest/track",
        }

    @app.get("/api/health")
    def health() -> dict[str, Any]:
        return {"ok": True, "service": "零跑行程"}

    async def _load(refresh: bool) -> Snapshot:
        return await app.state.source.load(refresh=refresh)

    @app.get("/api/summary", response_model=Summary)
    async def summary(refresh: bool = False) -> Summary:
        snapshot = await _load(refresh)
        return build_summary(snapshot, app.state.clock())

    @app.get("/api/trips", response_model=TripList)
    async def trips(refresh: bool = False) -> TripList:
        return build_trips(await _load(refresh))

    @app.get("/api/trips/latest", response_model=TripDetail)
    async def latest(refresh: bool = False) -> TripDetail:
        detail = map_latest_detail(await _load(refresh))
        if detail is None:
            raise TripNotFound()
        return detail

    @app.get("/api/trips/latest/track", response_model=Track)
    async def latest_track(refresh: bool = False) -> Track:
        return map_track(await _load(refresh))

    @app.get("/api/trips/{trip_id}", response_model=TripDetail)
    async def trip_detail(trip_id: str, refresh: bool = False) -> TripDetail:
        try:
            return build_detail(await _load(refresh), trip_id)
        except KeyError:
            raise TripNotFound() from None

    return app


app = create_app()


def run() -> None:
    settings = Settings.from_env()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    logging.getLogger("lingpao").info(
        "监听 %s:%s，Home Assistant %s",
        settings.bind_host,
        settings.bind_port,
        settings.base_url,
    )
    uvicorn.run(
        "app.main:app",
        host=settings.bind_host,
        port=settings.bind_port,
        factory=False,
    )


if __name__ == "__main__":
    run()
