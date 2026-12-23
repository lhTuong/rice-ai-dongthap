import logging
from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.config import settings
from app.engines.base import ForecastEngine, InferenceEngine
from app.engines.stub_forecast import StubForecastEngine
from app.engines.stub_inference import StubInferenceEngine
from app.schemas import ForecastRequest, ForecastResponse
from app.storage import MinioStorage
from app.worker import DiagnosisWorker

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)
logger = logging.getLogger(__name__)


def build_inference_engine() -> InferenceEngine:
    # GD 4C: khi settings.engine_mode == "onnx", nạp OnnxInferenceEngine tại đây
    return StubInferenceEngine()


def build_forecast_engine() -> ForecastEngine:
    # GD 4C: khi settings.engine_mode == "onnx", nạp OnnxForecastEngine tại đây
    return StubForecastEngine()


inference_engine = build_inference_engine()
forecast_engine = build_forecast_engine()
minio_storage = MinioStorage(settings)
worker = DiagnosisWorker(settings, minio_storage, inference_engine)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    if not settings.disable_worker:
        await worker.start()
    else:
        logger.info("DISABLE_WORKER=true — bỏ qua kết nối RabbitMQ (chế độ test).")
    try:
        yield
    finally:
        if not settings.disable_worker:
            await worker.stop()


app = FastAPI(
    title="Rice AI Đồng Tháp — FastAPI AI Service",
    version="0.1.0-stub",
    description="Contract-First AI Worker (RabbitMQ + MinIO + Pillow Grad-CAM++) & Ecological Forecast API.",
    lifespan=lifespan,
)


@app.get("/health")
async def health():
    return {
        "status": "UP",
        "service": "ai-service-fastapi",
        "engine_mode": settings.engine_mode,
        "worker_connected": True if settings.disable_worker else worker.connected,
    }


@app.post("/api/v1/forecast", response_model=ForecastResponse)
async def forecast(request: ForecastRequest) -> ForecastResponse:
    return forecast_engine.predict(request)
