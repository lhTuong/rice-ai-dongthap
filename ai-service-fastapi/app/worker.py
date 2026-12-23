import asyncio
import json
import logging
import random
import time
from datetime import datetime, timezone, timedelta
from typing import Optional

import aio_pika
from aio_pika import DeliveryMode, ExchangeType, Message

from app.config import Settings
from app.engines.base import InferenceEngine
from app.schemas import DiagnosisRequestMessage, DiagnosisResultMessage
from app.storage import MinioStorage

logger = logging.getLogger(__name__)

EXCHANGE = "rice.diagnosis.exchange"
DLX = "rice.diagnosis.dlx"
REQUEST_QUEUE = "rice.diagnosis.request.q"
RESULT_QUEUE = "rice.diagnosis.result.q"
DLQ = "rice.diagnosis.dlq"
ROUTING_KEY_REQUEST = "diagnosis.request"
ROUTING_KEY_RESULT = "diagnosis.result"
ROUTING_KEY_DLQ = "diagnosis.dlq"

VN_TZ = timezone(timedelta(hours=7))


class DiagnosisWorker:
    def __init__(self, settings: Settings, storage: MinioStorage, engine: InferenceEngine) -> None:
        self.settings = settings
        self.storage = storage
        self.engine = engine
        self._connection: Optional[aio_pika.abc.AbstractRobustConnection] = None
        self._channel: Optional[aio_pika.abc.AbstractChannel] = None
        self._exchange: Optional[aio_pika.abc.AbstractExchange] = None
        self._consumer_tag: Optional[str] = None
        self._connected = False

    @property
    def connected(self) -> bool:
        return self._connected and self._connection is not None and not self._connection.is_closed

    async def start(self) -> None:
        last_error: Optional[Exception] = None
        for attempt in range(1, 11):
            try:
                self._connection = await aio_pika.connect_robust(self.settings.rabbitmq_url)
                self._channel = await self._connection.channel()
                await self._channel.set_qos(prefetch_count=self.settings.rabbitmq_prefetch)

                self._exchange = await self._channel.declare_exchange(
                    EXCHANGE, ExchangeType.DIRECT, durable=True
                )
                dlx = await self._channel.declare_exchange(DLX, ExchangeType.DIRECT, durable=True)
                dlq = await self._channel.declare_queue(DLQ, durable=True)
                await dlq.bind(dlx, routing_key=ROUTING_KEY_DLQ)

                dlx_args = {
                    "x-dead-letter-exchange": DLX,
                    "x-dead-letter-routing-key": ROUTING_KEY_DLQ,
                }
                req_q = await self._channel.declare_queue(
                    REQUEST_QUEUE, durable=True, arguments=dlx_args
                )
                await req_q.bind(self._exchange, routing_key=ROUTING_KEY_REQUEST)

                res_q = await self._channel.declare_queue(
                    RESULT_QUEUE, durable=True, arguments=dlx_args
                )
                await res_q.bind(self._exchange, routing_key=ROUTING_KEY_RESULT)

                self._consumer_tag = await req_q.consume(self._handle_message)
                self._connected = True
                logger.info("DiagnosisWorker đã kết nối RabbitMQ và lắng nghe %s", REQUEST_QUEUE)
                return
            except Exception as exc:
                last_error = exc
                logger.warning("Chưa kết nối được RabbitMQ (lần %d/10): %s", attempt, exc)
                await asyncio.sleep(2.0)

        logger.error("Không thể khởi động DiagnosisWorker sau 10 lần thử: %s", last_error)

    async def stop(self) -> None:
        self._connected = False
        if self._connection and not self._connection.is_closed:
            await self._connection.close()
            logger.info("DiagnosisWorker đã đóng kết nối RabbitMQ.")

    async def _handle_message(self, message: aio_pika.abc.AbstractIncomingMessage) -> None:
        t0 = time.perf_counter()
        try:
            payload = json.loads(message.body.decode("utf-8"))
            req = DiagnosisRequestMessage.model_validate(payload)
            logger.info(
                "Nhận job chẩn đoán: job_id=%s, diagnosis_id=%s, key=%s",
                req.job_id,
                req.diagnosis_id,
                req.image_key,
            )

            # Tải ảnh + metadata gốc từ MinIO trong thread pool để không chặn event loop
            image_bytes, original_filename = await asyncio.to_thread(
                self.storage.download_image, req.image_bucket, req.image_key
            )

            # Chạy engine dự đoán (Stub hoặc ONNX ở GD 4C)
            output = await asyncio.to_thread(
                self.engine.predict, image_bytes, req, original_filename
            )

            # Giả lập độ trễ thực tế của mô hình AI trong chế độ Stub
            if self.settings.engine_mode == "stub" and self.settings.stub_max_delay_ms > 0:
                delay_ms = random.randint(
                    self.settings.stub_min_delay_ms,
                    max(self.settings.stub_min_delay_ms, self.settings.stub_max_delay_ms),
                )
                await asyncio.sleep(delay_ms / 1000.0)

            gradcam_key: Optional[str] = None
            gradcam_bucket: Optional[str] = None
            if output.gradcam_jpeg_bytes:
                gradcam_bucket = self.storage.gradcam_bucket
                base_key = req.image_key.rsplit(".", 1)[0]
                gradcam_key = f"{base_key}_gradcam.jpg"
                await asyncio.to_thread(
                    self.storage.upload_gradcam,
                    gradcam_bucket,
                    gradcam_key,
                    output.gradcam_jpeg_bytes,
                )

            latency_ms = int((time.perf_counter() - t0) * 1000)
            result = DiagnosisResultMessage(
                job_id=req.job_id,
                diagnosis_id=req.diagnosis_id,
                status=output.status,
                gatekeeper_passed=output.gatekeeper_passed,
                gatekeeper_reason=output.gatekeeper_reason,
                predicted_class_code=output.predicted_class_code,
                predicted_class_vi=output.predicted_class_vi,
                raw_confidence=output.raw_confidence,
                calibrated_confidence=output.calibrated_confidence,
                lesion_percent=output.lesion_percent,
                severity_level=output.severity_level,
                alert_level=output.alert_level,
                gradcam_bucket=gradcam_bucket,
                gradcam_key=gradcam_key,
                model_version=output.model_version,
                temperature_used=output.temperature_used,
                latency_ms=latency_ms,
                processed_at=datetime.now(VN_TZ).isoformat(),
            )

            assert self._exchange is not None
            await self._exchange.publish(
                Message(
                    body=result.model_dump_json().encode("utf-8"),
                    content_type="application/json",
                    content_encoding="utf-8",
                    delivery_mode=DeliveryMode.PERSISTENT,
                ),
                routing_key=ROUTING_KEY_RESULT,
            )
            await message.ack()
            logger.info(
                "Đã trả kết quả job_id=%s -> status=%s, class=%s, alert=%s, latency=%dms",
                req.job_id,
                result.status,
                result.predicted_class_code,
                result.alert_level,
                latency_ms,
            )
        except Exception as exc:
            logger.exception("Lỗi xử lý job RabbitMQ, đẩy thẳng sang DLQ: %s", exc)
            await message.nack(requeue=False)
