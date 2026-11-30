from pathlib import Path

from fastapi.testclient import TestClient

from app.main import create_app
from app.snapshot import FixtureSource, load_snapshot

FIXTURES = Path(__file__).parent / "fixtures"


def client_for(name: str) -> TestClient:
    snapshot, now = load_snapshot(FIXTURES / name)
    assert now is not None
    frozen = now
    app = create_app(source=FixtureSource(snapshot), clock=lambda: frozen)
    return TestClient(app)


def test_midnight_rollover_keeps_yesterdays_trip() -> None:
    client = client_for("midnight_rollover.json")
    summary = client.get("/api/summary")
    assert summary.status_code == 200
    body = summary.json()
    assert body["state"] == "0"
    assert body["today_km"] == 0
    assert body["midnight_rollover"] is True
    assert "零点" in body["rollover_note"]
    assert body["latest_trip_id"] == "a10-01"
    today = body["periods"][0]
    assert today["label"] == "今日"
    assert today["count"] == 0
    assert today["km"] == 0
    assert today["kwh"] == 0
    assert today["kwh_per_100km"] is None
    total = next(item for item in body["periods"] if item["key"] == "total")
    assert total["label"] == "累计"
    assert total["count"] == 29
    assert total["km"] == 612.0
    assert total["kwh"] is None
    assert total["kwh_per_100km"] is None
    assert body["limits"]["listed_count"] == 10
    assert body["limits"]["listed_trip_cap"] == 10
    assert body["limits"]["older_trips_not_exposed"] == 19
    assert body["limits"]["street_address_available"] is False
    assert body["entities"]["stats"] == "sensor.ling_pao_a10_172743_xing_cheng_tong_ji"
    assert body["updated_at"] == "2026-11-30T08:00:12+08:00"

    listed = client.get("/api/trips").json()
    assert listed["latest_trip_id"] == "a10-01"
    assert listed["trips"][0]["id"] == "a10-00"
    assert listed["trips"][0]["reconstructed"] is True
    assert listed["trips"][0]["has_track"] is False
    assert listed["trips"][0]["duration_min"] is None
    assert listed["trips"][0]["started_at"] == "2026-11-29T23:05:00+08:00"
    tracked = listed["trips"][1]
    assert tracked["id"] == "a10-01"
    assert tracked["has_track"] is True
    assert tracked["started_at"] == "2026-11-29T21:10:00+08:00"
    assert tracked["distance_km"] == 17
    assert tracked["efficiency_kwh_per_100km"] == 18.5
    assert "start_soc_percent" not in tracked

    older = client.get("/api/trips/a10-00")
    assert older.status_code == 200
    older_body = older.json()
    assert older_body["source"] == "list"
    assert older_body["has_track"] is False
    assert older_body["start_soc_percent"] is None
    assert older_body["avg_speed_kmh"] is None
    assert "只有最近一段行程带有轨迹" in older_body["track_note"]

    latest = client.get("/api/trips/latest").json()
    assert latest["id"] == "a10-01"
    assert latest["source"] == "latest"
    assert latest["has_track"] is True
    assert latest["track_note"] is None
    assert latest["start_soc_percent"] == 78
    assert latest["end_soc_percent"] == 71
    assert latest["avg_speed_kmh"] == 31.9
    assert latest["point_count"] == 8
    assert latest["distance_source"] == "odo"
    assert latest["distance_source_label"] == "总里程差分(整数, 误差±1km)"
    assert latest["start_lat"] == 30.2741
    assert latest["start_lon"] == 120.1552
    assert latest["reconstructed"] is False

    missing = client.get("/api/trips/not-a-trip")
    assert missing.status_code == 404


def test_latest_track_uses_five_tuples() -> None:
    client = client_for("midnight_rollover.json")
    track = client.get("/api/trips/latest/track")
    assert track.status_code == 200
    body = track.json()
    assert body["trip_id"] == "a10-01"
    assert body["coordinate_system"] == "WGS-84"
    assert body["point_count_full"] == 8
    assert len(body["points"]) == 8
    first = body["points"][0]
    assert set(first) == {"lat", "lon", "speed_kmh", "recorded_at", "soc_percent"}
    assert first["lat"] == 30.2741
    assert first["lon"] == 120.1552
    assert first["speed_kmh"] == 0
    assert first["soc_percent"] == 78
    assert first["recorded_at"] == "2026-11-29T21:10:00+08:00"
    assert body["points"][-1]["soc_percent"] == 71


def test_normal_day_is_not_a_midnight_rollover() -> None:
    client = client_for("normal_day.json")
    body = client.get("/api/summary").json()
    assert body["midnight_rollover"] is False
    assert body["rollover_note"] is None
    assert body["today_km"] == 12
    assert body["latest_trip_id"] == "a10-today"
    trips = client.get("/api/trips").json()["trips"]
    assert trips[0]["has_track"] is True
    assert trips[0]["started_at"] == "2026-11-30T09:15:00+08:00"
    assert trips[1]["id"] == "a10-01"
    assert trips[1]["has_track"] is False
    detail = client.get("/api/trips/a10-01").json()
    assert detail["source"] == "list"
    assert "只有最近一段行程带有轨迹" in detail["track_note"]
