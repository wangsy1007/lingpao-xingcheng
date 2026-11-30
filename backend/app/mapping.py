"""Map 零跑汽车 v0.3.8 trip attributes onto the JSON API.

Chinese attribute names below are the ones Home Assistant actually exposes.
Times are normalized to Asia/Shanghai (+08:00).
"""

from __future__ import annotations

from datetime import datetime
from typing import Any
from zoneinfo import ZoneInfo

from .entities import LATEST, STATS, TRACK
from .schemas import Limits, Period, Summary, Track, TrackPoint, TripDetail, TripList, TripRow
from .snapshot import Snapshot

SHANGHAI = ZoneInfo("Asia/Shanghai")

PERIODS = (
    ("today", "今日"),
    ("days_7", "近7天"),
    ("days_30", "近30天"),
    ("total", "累计"),
)

LIST_CAP = 10
TRACK_NOTE = "只有最近一段行程带有轨迹。这段只保留行程统计列表里的字段。"
ROLLOVER_NOTE = "今日里程已在零点清零，最近一段行程仍是昨天的记录。"
_BLANK_STATES = {"", "unknown", "unavailable", "none", "null"}


def to_iso(value: Any) -> str | None:
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, (int, float)):
        if isinstance(value, float) and value != value:
            return None
        return datetime.fromtimestamp(float(value), tz=SHANGHAI).isoformat(timespec="seconds")
    if isinstance(value, str):
        text = value.strip()
        if not text or text.lower() in _BLANK_STATES:
            return None
        if ":" not in text:
            try:
                return datetime.fromtimestamp(float(text), tz=SHANGHAI).isoformat(timespec="seconds")
            except ValueError:
                return None
        try:
            parsed = datetime.fromisoformat(text)
        except ValueError:
            return None
        if parsed.tzinfo is None:
            parsed = parsed.replace(tzinfo=SHANGHAI)
        return parsed.astimezone(SHANGHAI).isoformat(timespec="seconds")
    return None


def _num(value: Any) -> float | None:
    if value is None or isinstance(value, bool):
        return None
    if isinstance(value, (int, float)):
        if isinstance(value, float) and value != value:
            return None
        return float(value)
    if isinstance(value, str):
        try:
            return float(value.strip())
        except ValueError:
            return None
    return None


def _opt_num(obj: dict[str, Any], key: str) -> float | None:
    if key not in obj:
        return None
    return _num(obj.get(key))


def _opt_int(obj: dict[str, Any], key: str) -> int | None:
    number = _opt_num(obj, key)
    if number is None:
        return None
    return int(number)


def _attrs(entity: dict[str, Any] | None) -> dict[str, Any]:
    if not isinstance(entity, dict):
        return {}
    raw = entity.get("attributes")
    return raw if isinstance(raw, dict) else {}


def _state_text(entity: dict[str, Any] | None) -> str | None:
    if not isinstance(entity, dict) or entity.get("state") is None:
        return None
    return str(entity.get("state"))


def parse_point(raw: Any) -> TrackPoint | None:
    """Track points are [lat, lon, speed_kmh, unix_ts, soc]. Shorter history is accepted."""
    if not isinstance(raw, (list, tuple)) or len(raw) < 2:
        return None
    lat = _num(raw[0])
    lon = _num(raw[1])
    if lat is None or lon is None:
        return None
    return TrackPoint(
        lat=lat,
        lon=lon,
        speed_kmh=_num(raw[2]) if len(raw) > 2 else None,
        recorded_at=to_iso(raw[3]) if len(raw) > 3 else None,
        soc_percent=_num(raw[4]) if len(raw) > 4 else None,
    )


def map_track(snapshot: Snapshot) -> Track:
    attrs = _attrs(snapshot.track)
    points: list[TrackPoint] = []
    raw_points = attrs.get("points") or []
    if isinstance(raw_points, list):
        for item in raw_points:
            point = parse_point(item)
            if point is not None:
                points.append(point)
    trip_id = attrs.get("trip_id")
    trip_id_text = str(trip_id) if trip_id else None
    full = _opt_int(attrs, "point_count_full")
    coordinate_system = attrs.get("coordinate_system")
    return Track(
        trip_id=trip_id_text,
        coordinate_system=str(coordinate_system) if coordinate_system else None,
        point_count_full=full if full is not None else (len(points) or None),
        points=points,
    )


def _has_track(trip_id: str, track: Track) -> bool:
    return bool(track.trip_id) and track.trip_id == trip_id and len(track.points) > 0


def _distance_source(label: Any) -> str | None:
    if not isinstance(label, str) or not label.strip():
        return None
    if label.startswith("总里程"):
        return "odo"
    if "GPS" in label.upper():
        return "gps"
    return None


def _pair(value: Any) -> tuple[float | None, float | None]:
    if isinstance(value, (list, tuple)) and len(value) >= 2:
        return _num(value[0]), _num(value[1])
    return None, None


def list_rows(snapshot: Snapshot) -> list[TripRow]:
    track = map_track(snapshot)
    raw = _attrs(snapshot.stats).get("最近行程") or []
    rows: list[TripRow] = []
    if not isinstance(raw, list):
        return rows
    for item in raw:
        if not isinstance(item, dict) or not item.get("id"):
            continue
        trip_id = str(item["id"])
        rows.append(
            TripRow(
                id=trip_id,
                started_at=to_iso(item.get("started_at")),
                ended_at=to_iso(item.get("ended_at")),
                distance_km=_opt_num(item, "distance_km"),
                duration_min=_opt_num(item, "duration_min"),
                energy_kwh=_opt_num(item, "energy_kwh"),
                efficiency_kwh_per_100km=_opt_num(item, "efficiency"),
                reconstructed=bool(item.get("reconstructed")),
                has_track=_has_track(trip_id, track),
            )
        )
    return rows


def map_latest_detail(snapshot: Snapshot) -> TripDetail | None:
    attrs = _attrs(snapshot.latest)
    if not attrs.get("id"):
        return None
    track = map_track(snapshot)
    trip_id = str(attrs["id"])
    start_lat, start_lon = _pair(attrs.get("起点"))
    end_lat, end_lon = _pair(attrs.get("终点"))
    label = attrs.get("里程口径")
    has_track = _has_track(trip_id, track)
    return TripDetail(
        id=trip_id,
        source="latest",
        started_at=to_iso(attrs.get("开始")),
        ended_at=to_iso(attrs.get("结束")),
        distance_km=_opt_num(attrs, "里程_km"),
        duration_min=_opt_num(attrs, "时长_分钟"),
        energy_kwh=_opt_num(attrs, "耗电_kwh"),
        efficiency_kwh_per_100km=_opt_num(attrs, "百公里能耗_kwh"),
        reconstructed=bool(attrs.get("靠里程跳变补记")),
        has_track=has_track,
        avg_speed_kmh=_opt_num(attrs, "平均速度_kmh"),
        start_soc_percent=_opt_num(attrs, "起始电量_%"),
        end_soc_percent=_opt_num(attrs, "结束电量_%"),
        point_count=_opt_int(attrs, "轨迹点数"),
        track_dropped=bool(attrs.get("轨迹已清理")) if "轨迹已清理" in attrs else None,
        distance_source=_distance_source(label),
        distance_source_label=label if isinstance(label, str) else None,
        start_lat=start_lat,
        start_lon=start_lon,
        end_lat=end_lat,
        end_lon=end_lon,
        approx_time=bool(attrs.get("时间近似")) if "时间近似" in attrs else None,
        gap_seconds=_opt_num(attrs, "未观测区间_秒"),
        frozen=bool(attrs.get("车端失联收尾")) if "车端失联收尾" in attrs else None,
        track_note=None if has_track else TRACK_NOTE,
    )


def detail_from_row(row: TripRow) -> TripDetail:
    return TripDetail(
        id=row.id,
        source="list",
        started_at=row.started_at,
        ended_at=row.ended_at,
        distance_km=row.distance_km,
        duration_min=row.duration_min,
        energy_kwh=row.energy_kwh,
        efficiency_kwh_per_100km=row.efficiency_kwh_per_100km,
        reconstructed=row.reconstructed,
        has_track=row.has_track,
        track_note=None if row.has_track else TRACK_NOTE,
    )


def build_detail(snapshot: Snapshot, trip_id: str) -> TripDetail:
    latest = map_latest_detail(snapshot)
    if latest is not None and latest.id == trip_id:
        return latest
    for row in list_rows(snapshot):
        if row.id == trip_id:
            return detail_from_row(row)
    raise KeyError(trip_id)


def build_trips(snapshot: Snapshot) -> TripList:
    latest = map_latest_detail(snapshot)
    return TripList(trips=list_rows(snapshot), latest_trip_id=latest.id if latest else None)


def build_summary(snapshot: Snapshot, now: datetime) -> Summary:
    attrs = _attrs(snapshot.stats)
    state = _state_text(snapshot.stats)
    periods: list[Period] = []
    raw_periods: dict[str, dict[str, Any]] = {}
    for key, label in PERIODS:
        raw = attrs.get(label)
        raw_dict = raw if isinstance(raw, dict) else {}
        raw_periods[key] = raw_dict
        periods.append(
            Period(
                key=key,
                label=label,
                count=_opt_int(raw_dict, "count"),
                km=_opt_num(raw_dict, "km"),
                kwh=_opt_num(raw_dict, "kwh"),
                kwh_per_100km=_opt_num(raw_dict, "kwh_per_100km"),
            )
        )
    today_km = _opt_num(raw_periods["today"], "km")
    if today_km is None and state and state.lower() not in _BLANK_STATES:
        today_km = _num(state)
    latest = map_latest_detail(snapshot)
    rollover = False
    if today_km == 0 and latest is not None and latest.ended_at:
        ended = datetime.fromisoformat(latest.ended_at)
        if ended.astimezone(SHANGHAI).date() < now.astimezone(SHANGHAI).date():
            rollover = True
    stored = _opt_int(raw_periods["total"], "count")
    listed = len(list_rows(snapshot))
    older = None if stored is None else max(0, stored - listed)
    updated = None
    if isinstance(snapshot.stats, dict):
        updated = to_iso(snapshot.stats.get("last_updated"))
    return Summary(
        today_km=today_km,
        state=state,
        midnight_rollover=rollover,
        rollover_note=ROLLOVER_NOTE if rollover else None,
        periods=periods,
        reconstructed_count=_opt_int(attrs, "补记段数"),
        gap_count=_opt_int(attrs, "漏采记录数"),
        latest_trip_id=latest.id if latest else None,
        limits=Limits(
            listed_trip_cap=LIST_CAP,
            listed_count=listed,
            stored_trip_count=stored,
            older_trips_not_exposed=older,
        ),
        entities={"stats": STATS, "latest": LATEST, "track": TRACK},
        updated_at=updated,
        unavailable=(state or "").lower() == "unavailable" and not attrs,
    )
