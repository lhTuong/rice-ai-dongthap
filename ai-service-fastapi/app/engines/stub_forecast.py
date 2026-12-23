from app.engines.base import ForecastEngine
from app.schemas import DiseaseRiskItem, ForecastRequest, ForecastResponse


class StubForecastEngine(ForecastEngine):
    """Ecological rule-based forecast stub (GD 2A) — replaced by forecast_lgbm.onnx in GD 4C."""

    MODEL_VERSION = "forecast-stub-v0.1"

    def predict(self, request: ForecastRequest) -> ForecastResponse:
        w = request.weather_7d
        nss = request.nss_days
        nearby = request.nearby_outbreaks_count
        nearby_boost = min(0.28, nearby * 0.09)

        # 1. Bệnh đạo ôn (Blast): độ ẩm cao, sương đêm/nhiệt min mát, giai đoạn 20-70 NSS
        blast = 0.16
        if w.humidity_mean_pct >= 80:
            blast += 0.18
        if w.days_humidity_gt_90 >= 2:
            blast += min(0.22, w.days_humidity_gt_90 * 0.07)
        if w.temp_min_avg_c <= 24.5:
            blast += 0.12
        if 20 <= nss <= 70:
            blast += 0.12
        blast += nearby_boost

        # 2. Bệnh khô vằn (Sheath Blight): ẩm độ tầng gốc cao + mưa + lúa giao tán (>=35 NSS)
        sheath = 0.14
        if w.humidity_mean_pct >= 82:
            sheath += 0.16
        if w.rainfall_sum_mm >= 10:
            sheath += min(0.18, (w.rainfall_sum_mm / 30.0) * 0.18)
        if nss >= 35:
            sheath += 0.14
        sheath += nearby_boost * 0.7

        # 3. Bệnh bạc lá (Bacterial Leaf Blight): mưa nhiều + ẩm cao + gió
        blb = 0.12
        if w.rainfall_sum_mm >= 15:
            blb += min(0.26, (w.rainfall_sum_mm / 40.0) * 0.26)
        if w.humidity_mean_pct >= 80:
            blb += 0.14
        if 30 <= nss <= 75:
            blb += 0.10
        blb += nearby_boost * 0.6

        # 4. Rầy nâu (Brown Planthopper): thời tiết ấm + giai đoạn đẻ nhánh-trỗ + ổ dịch lân cận
        bph = 0.13
        if w.temp_max_avg_c >= 30.5:
            bph += 0.16
        if w.solar_radiation_avg_mj >= 17.0:
            bph += 0.08
        if 30 <= nss <= 80:
            bph += 0.12
        bph += nearby_boost * 1.1

        candidates = [
            (
                "Blast",
                "Bệnh đạo ôn",
                self._clamp(blast),
                "Độ ẩm và sương đêm là yếu tố chính gây bùng phát đạo ôn. "
                "Thăm đồng sáng sớm kiểm tra vết chấm kim, giữ mực nước ổn định và tránh bón thừa đạm.",
            ),
            (
                "Sheath_Blight",
                "Bệnh khô vằn (đốm vằn)",
                self._clamp(sheath),
                "Ẩm độ tầng gốc tăng dễ phát sinh khô vằn ở giai đoạn giao tán. "
                "Điều tiết nước xen kẽ giúp thông thoáng gốc lúa và kiểm tra bẹ sát mặt nước.",
            ),
            (
                "Bacterial_Leaf_Blight",
                "Bệnh bạc lá (cháy bìa lá)",
                self._clamp(blb),
                "Mưa kéo dài tạo điều kiện vi khuẩn lây lan theo nước ruộng. "
                "Hạn chế để nước tràn sang ruộng khỏe và tạm ngưng bón thúc đạm khi trời âm u.",
            ),
            (
                "Brown_Planthopper",
                "Rầy nâu",
                self._clamp(bph),
                "Kiểm tra mật độ rầy ở gốc lúa (con/dảnh), bảo vệ thiên địch tự nhiên và "
                "báo ngay cho HTX nếu ghi nhận rầy cám nở rộ gần khu vực.",
            ),
        ]

        candidates.sort(key=lambda item: item[2], reverse=True)
        top_diseases = [
            DiseaseRiskItem(
                disease_class_code=code,
                disease_class_vi=name_vi,
                risk_score=score,
                risk_level=self._to_level(score),
                advisory_text=self._customize_advisory(advisory, score, nss, nearby),
            )
            for code, name_vi, score, advisory in candidates[:3]
        ]

        overall_score = top_diseases[0].risk_score
        return ForecastResponse(
            field_id=request.field_id,
            forecast_date=request.forecast_date,
            horizon_days=request.horizon_days,
            model_version=self.MODEL_VERSION,
            risk_score=overall_score,
            risk_level=self._to_level(overall_score),
            top_risk_diseases=top_diseases,
        )

    @staticmethod
    def _clamp(value: float) -> float:
        return round(max(0.05, min(0.98, value)), 4)

    @staticmethod
    def _to_level(score: float) -> str:
        if score >= 0.75:
            return "RED"
        if score >= 0.45:
            return "YELLOW"
        return "GREEN"

    @staticmethod
    def _customize_advisory(base_text: str, score: float, nss: int, nearby: int) -> str:
        prefix = f"[Giai đoạn {nss} NSS"
        if nearby > 0:
            prefix += f", có {nearby} ổ dịch lân cận ≤5km"
        prefix += "] "
        if score < 0.45:
            return prefix + "Nguy cơ ở mức thấp. Duy trì chăm sóc và thăm đồng định kỳ 2-3 ngày/lần."
        return prefix + base_text
