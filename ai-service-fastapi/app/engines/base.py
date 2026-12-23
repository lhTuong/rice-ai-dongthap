from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Optional

from app.schemas import DiagnosisRequestMessage, ForecastRequest, ForecastResponse


@dataclass
class InferenceOutput:
    status: str  # COMPLETED | REJECTED_IMAGE | FAILED
    gatekeeper_passed: bool
    gatekeeper_reason: Optional[str]
    predicted_class_code: Optional[str]
    predicted_class_vi: Optional[str]
    raw_confidence: Optional[float]
    calibrated_confidence: Optional[float]
    lesion_percent: Optional[float]
    severity_level: Optional[str]
    alert_level: Optional[str]
    gradcam_jpeg_bytes: Optional[bytes]
    model_version: str = "stub-v0.1"
    temperature_used: float = 1.0


class InferenceEngine(ABC):
    @abstractmethod
    def predict(
        self,
        image_bytes: bytes,
        request: DiagnosisRequestMessage,
        original_filename: Optional[str] = None,
    ) -> InferenceOutput:
        raise NotImplementedError


class ForecastEngine(ABC):
    @abstractmethod
    def predict(self, request: ForecastRequest) -> ForecastResponse:
        raise NotImplementedError
