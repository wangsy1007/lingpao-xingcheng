"""A frozen copy of the three trip entities."""

from __future__ import annotations

import json
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from typing import Any


@dataclass(frozen=True)
class Snapshot:
    stats: dict[str, Any]
    latest: dict[str, Any]
    track: dict[str, Any]


class FixtureSource:
    """Serves a snapshot and never calls Home Assistant."""

    def __init__(self, snapshot: Snapshot) -> None:
        self.snapshot = snapshot

    async def load(self, refresh: bool = False) -> Snapshot:
        return self.snapshot


def load_snapshot(path: str | Path) -> tuple[Snapshot, datetime | None]:
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    snapshot = Snapshot(
        stats=data["stats"],
        latest=data["latest"],
        track=data["track"],
    )
    raw_now = data.get("now")
    now = datetime.fromisoformat(raw_now) if raw_now else None
    return snapshot, now
