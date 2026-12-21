# AI JSON Contract (Contract-First Specification)

> Tài liệu này khóa cứng hợp đồng giao tiếp giữa **Java Spring Boot 3**, **RabbitMQ**, **MinIO** và **Python FastAPI**.  
> - Ở **GĐ 2 (trước Tết):** FastAPI Worker trả dữ liệu Mock/Stub đúng 100% schema này để App Flutter & Web React chạy End-to-End phục vụ CV.  
> - Ở **GĐ 4 (tháng 03/2027):** Hot-Swap mô hình `.onnx` thật vào FastAPI Worker mà không cần sửa hợp đồng API hay code Backend/Frontend.

---

## 1. Topology RabbitMQ (Virtual Host: `/`)

| Thành phần | Tên | Loại / Tham số |
| :--- | :--- | :--- |
| Exchange chính | `rice.diagnosis.exchange` | `direct`, durable |
| Exchange Dead-Letter | `rice.diagnosis.dlx` | `direct`, durable |
| Queue yêu cầu chẩn đoán | `rice.diagnosis.request.q` | durable, `x-dead-letter-exchange: rice.diagnosis.dlx`, `x-dead-letter-routing-key: diagnosis.dlq` |
| Queue kết quả chẩn đoán | `rice.diagnosis.result.q` | durable, `x-dead-letter-exchange: rice.diagnosis.dlx`, `x-dead-letter-routing-key: diagnosis.dlq` |
| Queue lỗi (DLQ) | `rice.diagnosis.dlq` | durable |
| Binding Request | `rice.diagnosis.exchange` → `rice.diagnosis.request.q` | routing key: `diagnosis.request` |
| Binding Result | `rice.diagnosis.exchange` → `rice.diagnosis.result.q` | routing key: `diagnosis.result` |
| Binding DLQ | `rice.diagnosis.dlx` → `rice.diagnosis.dlq` | routing key: `diagnosis.dlq` |

---

## 2. RabbitMQ Request Message (`diagnosis.request`)

Spring Boot đẩy vào `rice.diagnosis.exchange` (routing key `diagnosis.request`) sau khi đã upload ảnh gốc lên MinIO bucket `rice-images`:

```json
{
  "job_id": "7f3c9f1a-4b2e-4f19-a910-0f1234567890",
  "diagnosis_id": 101,
  "field_id": 1,
  "field_crop_id": 1,
  "cooperative_id": 1,
  "image_bucket": "rice-images",
  "image_key": "2027/01/coop-1/field-1/7f3c9f1a.jpg",
  "sowing_date": "2026-12-01",
  "nss_days": 45,
  "requested_at": "2027-01-15T07:30:12+07:00"
}
```

---

## 3. RabbitMQ Result Message (`diagnosis.result`)

FastAPI Worker xử lý xong và đẩy kết quả về `rice.diagnosis.exchange` (routing key `diagnosis.result`):

```json
{
  "job_id": "7f3c9f1a-4b2e-4f19-a910-0f1234567890",
  "diagnosis_id": 101,
  "status": "COMPLETED",
  "gatekeeper_passed": true,
  "gatekeeper_reason": null,
  "predicted_class_code": "Blast",
  "predicted_class_vi": "Bệnh đạo ôn",
  "raw_confidence": 0.9420,
  "calibrated_confidence": 0.8915,
  "lesion_percent": 18.45,
  "severity_level": "MEDIUM",
  "alert_level": "YELLOW",
  "gradcam_bucket": "rice-gradcam",
  "gradcam_key": "2027/01/coop-1/field-1/7f3c9f1a_gradcam.jpg",
  "model_version": "stub-v0.1",
  "temperature_used": 1.00,
  "latency_ms": 620,
  "processed_at": "2027-01-15T07:30:13+07:00"
}
```

### Quy ước giá trị Enum
- `status`: `COMPLETED` | `REJECTED_IMAGE` | `FAILED`
- `predicted_class_code`: `Healthy` | `Blast` | `Bacterial_Leaf_Blight` | `Brown_Spot` | `Sheath_Blight` | `Brown_Planthopper` | `Leaf_Folder`
- `severity_level`: `NONE` (Healthy / không tổn thương) | `LIGHT` (`< 10%`) | `MEDIUM` (`10–30%`) | `HEAVY` (`> 30%`)
- `alert_level`: `GREEN` (tự tin đã hiệu chuẩn ≥ 0.85, mức nhẹ/khỏe) | `YELLOW` (0.60–0.85 hoặc mức trung bình cần rà soát) | `RED` (mức nặng hoặc dịch hại nguy hiểm cần cảnh báo khẩn)

---

## 4. REST Endpoint dự báo sớm (`POST /api/v1/forecast`)

Spring Boot gọi trực tiếp FastAPI để lấy nguy cơ bùng phát 3–5 ngày tới cho từng thửa ruộng đang hoạt động:

### Request Body
```json
{
  "field_id": 1,
  "field_crop_id": 1,
  "cooperative_id": 1,
  "forecast_date": "2027-01-15",
  "horizon_days": 5,
  "nss_days": 45,
  "nearby_outbreaks_count": 2,
  "weather_7d": {
    "temp_min_avg_c": 22.4,
    "temp_max_avg_c": 31.1,
    "humidity_mean_pct": 87.5,
    "days_humidity_gt_90": 3,
    "dew_point_avg_c": 24.8,
    "rainfall_sum_mm": 18.2,
    "solar_radiation_avg_mj": 16.4
  }
}
```

### Response Body (`200 OK`)
```json
{
  "field_id": 1,
  "forecast_date": "2027-01-15",
  "horizon_days": 5,
  "model_version": "forecast-stub-v0.1",
  "risk_score": 0.7120,
  "risk_level": "YELLOW",
  "top_risk_diseases": [
    {
      "disease_class_code": "Blast",
      "disease_class_vi": "Bệnh đạo ôn",
      "risk_score": 0.7120,
      "risk_level": "YELLOW",
      "advisory_text": "Độ ẩm cao và có sương đêm kéo dài ở giai đoạn 45 ngày sau sạ. Nên tăng cường thăm đồng vào sáng sớm, theo dõi vết chấm kim trên lá."
    },
    {
      "disease_class_code": "Sheath_Blight",
      "disease_class_vi": "Bệnh khô vằn",
      "risk_score": 0.5410,
      "risk_level": "GREEN",
      "advisory_text": "Nguy cơ ở mức thấp đến trung bình. Duy trì mực nước hợp lý và hạn chế bón thừa đạm."
    }
  ]
}
```
