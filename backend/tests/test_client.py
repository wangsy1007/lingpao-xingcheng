import httpx
from fastapi.testclient import TestClient

from app.config import Settings
from app.entities import LATEST, STATS, TRACK
from app.ha import HaClient
from app.main import create_app

INVENTORY = {
    STATS: "sensor.ling_pao_a10_172743_xing_cheng_tong_ji",
    LATEST: "sensor.ling_pao_a10_172743_zui_jin_xing_cheng",
    TRACK: "sensor.ling_pao_a10_172743_xing_cheng_gui_ji",
}
TOKEN = "super-secret-token"


def _settings() -> Settings:
    return Settings(
        base_url="http://ha.example",
        token=TOKEN,
        bind_host="127.0.0.1",
        bind_port=8080,
    )


def test_inventory_ids_are_the_a10_trip_sensors() -> None:
    assert INVENTORY == {
        "sensor.ling_pao_a10_172743_xing_cheng_tong_ji": "sensor.ling_pao_a10_172743_xing_cheng_tong_ji",
        "sensor.ling_pao_a10_172743_zui_jin_xing_cheng": "sensor.ling_pao_a10_172743_zui_jin_xing_cheng",
        "sensor.ling_pao_a10_172743_xing_cheng_gui_ji": "sensor.ling_pao_a10_172743_xing_cheng_gui_ji",
    }


def test_client_reads_only_the_three_entities_and_hides_the_token() -> None:
    seen: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        seen.append(request)
        return httpx.Response(200, json={"state": "0", "attributes": {}})

    client = HaClient(_settings(), transport=httpx.MockTransport(handler), ttl=60)
    app = create_app(source=client)
    api = TestClient(app)
    first = api.get("/api/summary")
    second = api.get("/api/trips")
    assert first.status_code == 200
    assert second.status_code == 200
    assert len(seen) == 3
    paths = {request.url.path for request in seen}
    assert paths == {f"/api/states/{entity_id}" for entity_id in INVENTORY}
    for request in seen:
        assert request.headers["Authorization"] == f"Bearer {TOKEN}"
        assert TOKEN not in str(request.url)
    assert TOKEN not in first.text
    assert TOKEN not in second.text

    api.get("/api/summary", params={"refresh": "true"})
    assert len(seen) == 6


def test_rejected_token_does_not_leak() -> None:
    def handler(_request: httpx.Request) -> httpx.Response:
        return httpx.Response(401, json={"message": TOKEN})

    app = create_app(source=HaClient(_settings(), transport=httpx.MockTransport(handler)))
    response = TestClient(app).get("/api/summary")
    assert response.status_code == 502
    assert response.json()["detail"] == "Home Assistant 拒绝了长期访问令牌"
    assert TOKEN not in response.text


def test_missing_token_is_503() -> None:
    settings = Settings(base_url="http://ha.example", token="", bind_host="127.0.0.1", bind_port=8080)
    app = create_app(source=HaClient(settings))
    response = TestClient(app).get("/api/trips/latest")
    assert response.status_code == 503
    assert "HA_LONG_LIVED_TOKEN" in response.json()["detail"]
