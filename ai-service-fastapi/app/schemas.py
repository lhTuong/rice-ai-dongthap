from __future__ import annotations

from typing import List, Optional
from pydantic import BaseModel, Field


class DiagnosisRequestMessage(BaseModel):
    job_id: str
    diagnosis_id: int
    field_id: int
    field_crop_id: Optional[int] = None
    cooperative_id: int
    image_bucket: str
    image_key: str
    sowing_date: Optional[str] = None
    nss_days: Optional[int] = None
    requested_at: Optional[str] = None


class DiagnosisResultMessage(BaseModel):
    job_id: str
    diagnosis_id: int
    status: str  # COMPLETED | REJECTED_IMAGE | FAILED
    gatekeeper_passed: bool
    gatekeeper_reason: Optional[str] = None
    predicted_class_code: Optional[str] = None
    predicted_class_vi: Optional[str] = None
    raw_confidence: Optional[float] = None
    calibrated_confidence: Optional[float] = None
    lesion_percent: Optional[float] = None
    severity_level: Optional[str] = None
    alert_level: Optional[str] = None
    gradcam_bucket: Optional[str] = None
    gradcam_key: Optional[str] = None
    model_version: str
    temperature_used: float = 1.0
    latency_ms: int
    processed_at: str


class Weather7dInput(BaseModel):
    temp_min_avg_c: float = 24.0
    temp_max_avg_c: float = 31.5
    humidity_mean_pct: float = 80.0
    days_humidity_gt_90: int = 0
    dew_point_avg_c: float = 23.0
    rainfall_sum_mm: float = 0.0
    solar_radiation_avg_mj: float = 17.5


class ForecastRequest(BaseModel):
    field_id: int
    field_crop_id: Optional[int] = None
    cooperative_id: int
    forecast_date: str
    horizon_days: int = Field(default=5, ge=1, le=7)
    nss_days: int = Field(default=0, ge=0)
    nearby_outbreaks_count: int = Field(default=0, ge=0)
    weather_7d: Weather7dInput


class DiseaseRiskItem(BaseModel):
    disease_class_code: str
    disease_class_vi: str
    risk_score: float
    risk_level: str  # GREEN | YELLOW | RED
    advisory_text: str


class ForecastResponse(BaseModel):
    field_id: int
    forecast_date: str
    horizon_days: int
    model_version: str
    risk_score: float
    risk_level: str  # GREEN | YELLOW | RED
    top_risk_diseases: List[DiseaseRiskItem]
