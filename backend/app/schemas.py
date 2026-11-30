"""JSON shapes returned to the Android app."""

from __future__ import annotations

from pydantic import BaseModel, Field


class Period(BaseModel):
    key: str
    label: str
    count: int | None = None
    km: float | None = None
    kwh: float | None = None
    kwh_per_100km: float | None = None


class Limits(BaseModel):
    listed_trip_cap: int = 10
    listed_count: int
    stored_trip_count: int | None = None
    older_trips_not_exposed: int | None = None
    track_only_for_latest: bool = True
    street_address_available: bool = False


class Summary(BaseModel):
    today_km: float | None = None
    state: str | None = None
    midnight_rollover: bool = False
    rollover_note: str | None = None
    periods: list[Period]
    reconstructed_count: int | None = None
    gap_count: int | None = None
    latest_trip_id: str | None = None
    limits: Limits
    entities: dict[str, str]
    updated_at: str | None = None
    unavailable: bool = False


class TripRow(BaseModel):
    id: str
    started_at: str | None = None
    ended_at: str | None = None
    distance_km: float | None = None
    duration_min: float | None = None
    energy_kwh: float | None = None
    efficiency_kwh_per_100km: float | None = None
    reconstructed: bool = False
    has_track: bool = False


class TripList(BaseModel):
    trips: list[TripRow]
    latest_trip_id: str | None = None


class TripDetail(BaseModel):
    id: str
    source: str
    started_at: str | None = None
    ended_at: str | None = None
    distance_km: float | None = None
    duration_min: float | None = None
    energy_kwh: float | None = None
    efficiency_kwh_per_100km: float | None = None
    reconstructed: bool = False
    has_track: bool = False
    avg_speed_kmh: float | None = None
    start_soc_percent: float | None = None
    end_soc_percent: float | None = None
    point_count: int | None = None
    track_dropped: bool | None = None
    distance_source: str | None = None
    distance_source_label: str | None = None
    start_lat: float | None = None
    start_lon: float | None = None
    end_lat: float | None = None
    end_lon: float | None = None
    approx_time: bool | None = None
    gap_seconds: float | None = None
    frozen: bool | None = None
    track_note: str | None = None


class TrackPoint(BaseModel):
    lat: float
    lon: float
    speed_kmh: float | None = None
    recorded_at: str | None = None
    soc_percent: float | None = None


class Track(BaseModel):
    trip_id: str | None = None
    coordinate_system: str | None = None
    point_count_full: int | None = None
    points: list[TrackPoint] = Field(default_factory=list)
