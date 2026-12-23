import hashlib
import io
from typing import Optional

from PIL import Image, ImageDraw, ImageFilter

from app.engines.base import InferenceEngine, InferenceOutput
from app.schemas import DiagnosisRequestMessage

# 7 lớp trọng điểm tỉnh Đồng Tháp (khớp Unified Label Schema trong V2__seed_dongthap.sql)
DISEASE_CATALOG = [
    ("Healthy", "Lúa khỏe mạnh", 0.96, 0.94, 0.0, "NONE", "GREEN"),
    ("Blast", "Bệnh đạo ôn", 0.93, 0.89, 18.45, "MEDIUM", "YELLOW"),
    ("Bacterial_Leaf_Blight", "Bệnh bạc lá (cháy bìa lá)", 0.90, 0.87, 22.40, "MEDIUM", "YELLOW"),
    ("Brown_Spot", "Bệnh đốm nâu", 0.91, 0.88, 7.20, "LIGHT", "GREEN"),
    ("Sheath_Blight", "Bệnh khô vằn (đốm vằn)", 0.89, 0.84, 15.80, "MEDIUM", "YELLOW"),
    ("Brown_Planthopper", "Rầy nâu", 0.95, 0.93, 0.0, "HEAVY", "RED"),
    ("Leaf_Folder", "Sâu cuốn lá nhỏ", 0.92, 0.88, 8.60, "LIGHT", "GREEN"),
]


class StubInferenceEngine(InferenceEngine):
    """Contract-First Stub Engine (GD 2A) — thay bằng OnnxInferenceEngine ở GD 4C."""

    MODEL_VERSION = "stub-v0.1"

    def predict(
        self,
        image_bytes: bytes,
        request: DiagnosisRequestMessage,
        original_filename: Optional[str] = None,
    ) -> InferenceOutput:
        hint = (original_filename or "").lower()

        # Cho phép demo nhanh kịch bản Gatekeeper từ chối ảnh mờ/không hợp lệ
        if any(tok in hint for tok in ("reject", "blur")):
            return InferenceOutput(
                status="REJECTED_IMAGE",
                gatekeeper_passed=False,
                gatekeeper_reason="Ảnh bị mờ hoặc không đạt chuẩn lá lúa (mô phỏng Gatekeeper). Vui lòng chụp lại rõ nét hơn.",
                predicted_class_code=None,
                predicted_class_vi=None,
                raw_confidence=None,
                calibrated_confidence=None,
                lesion_percent=None,
                severity_level=None,
                alert_level=None,
                gradcam_jpeg_bytes=None,
                model_version=self.MODEL_VERSION,
            )

        # Kiểm tra ảnh thật bằng Pillow (ảnh hỏng hoặc < 64x64 px -> REJECTED_IMAGE)
        try:
            with Image.open(io.BytesIO(image_bytes)) as check_img:
                check_img.verify()
            img = Image.open(io.BytesIO(image_bytes)).convert("RGB")
        except Exception:
            return InferenceOutput(
                status="REJECTED_IMAGE",
                gatekeeper_passed=False,
                gatekeeper_reason="Tệp ảnh bị hỏng hoặc không thể giải mã.",
                predicted_class_code=None,
                predicted_class_vi=None,
                raw_confidence=None,
                calibrated_confidence=None,
                lesion_percent=None,
                severity_level=None,
                alert_level=None,
                gradcam_jpeg_bytes=None,
                model_version=self.MODEL_VERSION,
            )

        if img.width < 64 or img.height < 64:
            return InferenceOutput(
                status="REJECTED_IMAGE",
                gatekeeper_passed=False,
                gatekeeper_reason=f"Độ phân giải ảnh quá thấp ({img.width}x{img.height} px, tối thiểu 64x64 px).",
                predicted_class_code=None,
                predicted_class_vi=None,
                raw_confidence=None,
                calibrated_confidence=None,
                lesion_percent=None,
                severity_level=None,
                alert_level=None,
                gradcam_jpeg_bytes=None,
                model_version=self.MODEL_VERSION,
            )

        code, name_vi, raw_c, cal_c, lesion, severity, alert = self._select_scenario(hint, request.job_id)
        gradcam_bytes = self._render_simulated_gradcam(img, code, severity, request.job_id)

        return InferenceOutput(
            status="COMPLETED",
            gatekeeper_passed=True,
            gatekeeper_reason=None,
            predicted_class_code=code,
            predicted_class_vi=name_vi,
            raw_confidence=raw_c,
            calibrated_confidence=cal_c,
            lesion_percent=lesion,
            severity_level=severity,
            alert_level=alert,
            gradcam_jpeg_bytes=gradcam_bytes,
            model_version=self.MODEL_VERSION,
            temperature_used=1.0,
        )

    def _select_scenario(self, hint: str, job_id: str):
        if any(tok in hint for tok in ("uncertain", "abstain")):
            return ("Blast", "Bệnh đạo ôn", 0.57, 0.52, 11.50, "MEDIUM", "YELLOW")
        if any(tok in hint for tok in ("healthy", "khoe")):
            return DISEASE_CATALOG[0]
        if any(tok in hint for tok in ("heavy", "bph", "raynau")):
            return DISEASE_CATALOG[5]
        if any(tok in hint for tok in ("blb", "bacla")):
            return DISEASE_CATALOG[2]
        if any(tok in hint for tok in ("blast", "daoon")):
            return DISEASE_CATALOG[1]
        if any(tok in hint for tok in ("brown", "domnau")):
            return DISEASE_CATALOG[3]
        if any(tok in hint for tok in ("sheath", "khovan")):
            return DISEASE_CATALOG[4]
        if any(tok in hint for tok in ("folder", "cuonla")):
            return DISEASE_CATALOG[6]

        digest = hashlib.sha256(job_id.encode("utf-8")).digest()
        return DISEASE_CATALOG[digest[0] % len(DISEASE_CATALOG)]

    def _render_simulated_gradcam(
        self, img: Image.Image, class_code: str, severity: str, job_id: str
    ) -> bytes:
        """Render simulated Grad-CAM++ heatmap overlay onto the real uploaded leaf image."""
        base = img.convert("RGBA")
        w, h = base.size

        if class_code != "Healthy":
            overlay = Image.new("RGBA", (w, h), (0, 0, 0, 0))
            draw = ImageDraw.Draw(overlay)

            # Deterministic focus position from job_id
            d = hashlib.sha256(job_id.encode("utf-8")).digest()
            cx = int(w * (0.35 + (d[1] / 255.0) * 0.30))
            cy = int(h * (0.35 + (d[2] / 255.0) * 0.30))
            scale = 0.32 if severity == "HEAVY" else (0.24 if severity == "MEDIUM" else 0.16)
            rx = max(18, int(w * scale))
            ry = max(18, int(h * scale))

            # Outer cool-yellow heat ring -> mid orange -> core red
            draw.ellipse([cx - int(rx * 1.35), cy - int(ry * 1.35), cx + int(rx * 1.35), cy + int(ry * 1.35)],
                         fill=(255, 220, 0, 90))
            draw.ellipse([cx - rx, cy - ry, cx + rx, cy + ry],
                         fill=(255, 110, 0, 125))
            draw.ellipse([cx - int(rx * 0.55), cy - int(ry * 0.55), cx + int(rx * 0.55), cy + int(ry * 0.55)],
                         fill=(220, 20, 20, 160))

            blurred = overlay.filter(ImageFilter.GaussianBlur(radius=max(6, min(w, h) // 18)))
            composite = Image.alpha_composite(base, blurred)

            # Subtle bounding box to indicate lesion ROI
            box_draw = ImageDraw.Draw(composite)
            box_color = (239, 68, 68, 220) if severity == "HEAVY" else (245, 158, 11, 220)
            box_draw.rectangle([max(2, cx - rx), max(2, cy - ry), min(w - 2, cx + rx), min(h - 2, cy + ry)],
                               outline=box_color, width=max(2, min(w, h) // 90))
            final_img = composite.convert("RGB")
        else:
            # Clean green-bordered confirmation image for Healthy rice leaf
            border_draw = ImageDraw.Draw(base)
            border_draw.rectangle([2, 2, w - 3, h - 3], outline=(34, 197, 94, 220), width=max(3, min(w, h) // 60))
            final_img = base.convert("RGB")

        buf = io.BytesIO()
        final_img.save(buf, format="JPEG", quality=88)
        return buf.getvalue()
