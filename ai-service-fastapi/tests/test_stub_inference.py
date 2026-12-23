import io

from PIL import Image

from app.engines.stub_inference import StubInferenceEngine
from app.schemas import DiagnosisRequestMessage


def _make_jpeg(width: int = 200, height: int = 200, color=(40, 140, 60)) -> bytes:
    img = Image.new("RGB", (width, height), color)
    buf = io.BytesIO()
    img.save(buf, format="JPEG")
    return buf.getvalue()


def _make_request(job_id: str = "job-test-1") -> DiagnosisRequestMessage:
    return DiagnosisRequestMessage(
        job_id=job_id,
        diagnosis_id=1,
        field_id=1,
        cooperative_id=1,
        image_bucket="rice-images",
        image_key="2026/12/coop-1/field-1/job-test-1.jpg",
    )


def test_stub_inference_demo_hints():
    engine = StubInferenceEngine()
    img_bytes = _make_jpeg()
    req = _make_request()

    healthy = engine.predict(img_bytes, req, "healthy_rice.jpg")
    assert healthy.status == "COMPLETED"
    assert healthy.predicted_class_code == "Healthy"
    assert healthy.alert_level == "GREEN"
    assert healthy.gradcam_jpeg_bytes is not None

    blast = engine.predict(img_bytes, req, "blast_demo.jpg")
    assert blast.predicted_class_code == "Blast"
    assert blast.calibrated_confidence == 0.89
    assert blast.severity_level == "MEDIUM"

    uncertain = engine.predict(img_bytes, req, "uncertain_leaf.jpg")
    assert uncertain.status == "COMPLETED"
    assert uncertain.calibrated_confidence < 0.60

    heavy = engine.predict(img_bytes, req, "heavy_bph.jpg")
    assert heavy.predicted_class_code == "Brown_Planthopper"
    assert heavy.severity_level == "HEAVY"
    assert heavy.alert_level == "RED"

    rejected = engine.predict(img_bytes, req, "reject_blur.jpg")
    assert rejected.status == "REJECTED_IMAGE"
    assert rejected.gatekeeper_passed is False
    assert rejected.gradcam_jpeg_bytes is None


def test_stub_inference_rejects_tiny_and_corrupted_images():
    engine = StubInferenceEngine()
    req = _make_request()

    tiny = engine.predict(_make_jpeg(32, 32), req, "normal.jpg")
    assert tiny.status == "REJECTED_IMAGE"
    assert tiny.gatekeeper_passed is False

    corrupt = engine.predict(b"not-an-image", req, "normal.jpg")
    assert corrupt.status == "REJECTED_IMAGE"
    assert corrupt.gatekeeper_passed is False


def test_stub_inference_outputs_valid_gradcam_jpeg():
    engine = StubInferenceEngine()
    out = engine.predict(_make_jpeg(256, 192), _make_request(), "blast_sample.jpg")
    assert out.gradcam_jpeg_bytes is not None
    grad_img = Image.open(io.BytesIO(out.gradcam_jpeg_bytes))
    assert grad_img.format == "JPEG"
    assert grad_img.size == (256, 192)
