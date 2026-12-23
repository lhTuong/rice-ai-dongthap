import os

os.environ["DISABLE_WORKER"] = "true"

from fastapi.testclient import TestClient

from app.main import app


def test_health_endpoint():
    with TestClient(app) as client:
        res = client.get("/health")
    assert res.status_code == 200
    body = res.json()
    assert body["status"] == "UP"
    assert body["engine_mode"] == "stub"


def test_forecast_high_risk_blast_scenario():
    payload = {
        "field_id": 1,
        "field_crop_id": 1,
        "cooperative_id": 1,
        "forecast_date": "2026-12-23",
        "horizon_days": 5,
        "nss_days": 45,
        "nearby_outbreaks_count": 3,
        "weather_7d": {
            "temp_min_avg_c": 22.4,
            "temp_max_avg_c": 30.8,
            "humidity_mean_pct": 88.5,
            "days_humidity_gt_90": 4,
            "dew_point_avg_c": 24.5,
            "rainfall_sum_mm": 20.0,
            "solar_radiation_avg_mj": 16.0,
        },
    }
    with TestClient(app) as client:
        res = client.post("/api/v1/forecast", json=payload)
    assert res.status_code == 200
    body = res.json()
    assert body["field_id"] == 1
    assert body["model_version"] == "forecast-stub-v0.1"
    assert body["risk_level"] == "RED"
    assert body["risk_score"] >= 0.75
    assert len(body["top_risk_diseases"]) == 3
    assert body["top_risk_diseases"][0]["disease_class_code"] == "Blast"
