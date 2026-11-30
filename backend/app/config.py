"""Runtime configuration. Secrets come only from the environment."""

from __future__ import annotations

import os
from dataclasses import dataclass


@dataclass(frozen=True)
class Settings:
    base_url: str
    token: str
    bind_host: str
    bind_port: int

    @classmethod
    def from_env(cls) -> Settings:
        base = os.environ.get("HA_BASE_URL", "http://47.93.99.2:8123").strip().rstrip("/")
        token = os.environ.get("HA_LONG_LIVED_TOKEN", "")
        host = os.environ.get("BIND_HOST", "0.0.0.0").strip() or "0.0.0.0"
        port = int(os.environ.get("BIND_PORT", "8080"))
        return cls(base_url=base, token=token, bind_host=host, bind_port=port)
