from datetime import datetime

from app.mapping import SHANGHAI, parse_point, to_iso


def test_unix_and_utc_both_become_shanghai() -> None:
    assert to_iso(1795957800) == "2026-11-29T21:10:00+08:00"
    assert to_iso("2026-11-29T13:10:00+00:00") == "2026-11-29T21:10:00+08:00"
    assert to_iso("2026-11-29T21:10:00+08:00") == "2026-11-29T21:10:00+08:00"


def test_short_track_point_does_not_invent_fields() -> None:
    point = parse_point([30.1, 120.2])
    assert point is not None
    assert point.lat == 30.1
    assert point.lon == 120.2
    assert point.speed_kmh is None
    assert point.recorded_at is None
    assert point.soc_percent is None


def test_five_tuple_keeps_speed_time_and_soc() -> None:
    point = parse_point([30.2741, 120.1552, 0, 1795957800, 78])
    assert point is not None
    assert point.speed_kmh == 0
    assert point.soc_percent == 78
    assert point.recorded_at == "2026-11-29T21:10:00+08:00"
    assert datetime.fromisoformat(point.recorded_at).tzinfo == SHANGHAI or point.recorded_at.endswith("+08:00")
