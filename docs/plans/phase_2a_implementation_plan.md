# Kế hoạch triển khai — Giai đoạn 2, Chặng 2A (11/01 – 13/01/2027)

> **Dự án:** Nghiên cứu và xây dựng hệ thống dự báo, chẩn đoán sâu bệnh lúa ứng dụng trí tuệ nhân tạo tại tỉnh Đồng Tháp  
> **Tài liệu đối chiếu:** `D:\LapTrinh\Do_An_Tot_Nghiep\MASTER_TIMELINE_KE_HOACH.md` (v2 — Software-First / Contract-First) & `rice-ai-dongthap/docs/architecture/AI_JSON_CONTRACT.md`  
> **Mục tiêu Chặng 2A:** Dựng dịch vụ **Python FastAPI + RabbitMQ Worker thật** (Contract-First Stub) đọc job từ `rice.diagnosis.request.q`, tải ảnh từ MinIO, vẽ overlay nhiệt Grad-CAM++ lưu lên `rice-gradcam`, trả kết quả về `rice.diagnosis.result.q`, cung cấp `POST /api/v1/forecast` và nối hoàn chỉnh với **Java Spring Boot** (`outbreak_forecasts`) trên Docker Compose — hoàn thiện 100% đường ống End-to-End cho **CV Java Intern Backend** và sẵn sàng Hot-Swap `.onnx` thật ở GĐ 4C.

---

## 1. Tổng hợp 4 quyết định đã chốt từ `/grill-me`

1. **Kiến trúc `ai-service-fastapi`:** Chạy **chung 1 container duy nhất** (`python:3.11-slim`, cổng `8000`, ~60 MB RAM) kết hợp **FastAPI** + **`aio-pika` async RabbitMQ Consumer** trong `lifespan`. Tách sạch lớp trừu tượng **`InferenceEngine` & `ForecastEngine`** (`StubInferenceEngine` ở GĐ 2A → cắm `OnnxInferenceEngine` ở GĐ 4C mà không cần sửa code RabbitMQ/MinIO/FastAPI).
2. **Hành vi Stub thông minh tất định & Ảnh Grad-CAM++ thật bằng Pillow:**
   - Tải ảnh thật từ MinIO `rice-images`, kiểm tra ảnh hỏng hoặc quá nhỏ (`< 64×64 px` → trả `REJECTED_IMAGE` đúng vai trò Module 1 Gatekeeper).
   - Dùng **Pillow** vẽ bản đồ nhiệt bán trong suốt (simulated Grad-CAM++ heatmap + viền vùng tổn thương) chồng trực tiếp lên chính ảnh lá lúa đã tải về, lưu thành JPEG lên MinIO bucket **`rice-gradcam`** (đường dẫn `yyyy/MM/coop-{id}/field-{id}/{jobId}_gradcam.jpg`).
   - Có độ trễ giả lập thực tế (`300–650 ms`, cấu hình qua biến môi trường) và trả kết quả **tất định (deterministic)** theo hash `job_id`, **đồng thời hỗ trợ ghi đè kịch bản demo qua metadata `original-filename`** (lưu tự động trong MinIO metadata khi Spring Boot upload — không làm thay đổi `AI_JSON_CONTRACT.md`):
     - Tên ảnh chứa `healthy` → `Healthy` (`0.94`, `NONE`, `GREEN`)
     - Tên ảnh chứa `blast` → `Blast` (`0.89`, `MEDIUM`, `YELLOW`)
     - Tên ảnh chứa `blb` / `bacla` → `Bacterial_Leaf_Blight` (`0.87`, `MEDIUM`, `YELLOW`)
     - Tên ảnh chứa `heavy` / `bph` / `raynau` → `Brown_Planthopper` (`0.93`, `HEAVY`, `RED`)
     - Tên ảnh chứa `uncertain` / `abstain` → `Blast` (`0.52 < 0.60`, kích hoạt **Ngưỡng từ chối an toàn** `abstained=true`, `protocolId=null`, `PENDING_REVIEW` bên Spring Boot!)
     - Tên ảnh chứa `reject` / `blur` → `REJECTED_IMAGE` (`gatekeeper_passed=false`)
3. **Nối trọn luồng Dự báo sớm 3–5 ngày (`outbreak_forecasts` — hoàn tất 12/12 bảng MySQL):**
   - **FastAPI `POST /api/v1/forecast`:** Tính nguy cơ sinh thái nông học 3–5 ngày tới dựa trên dữ liệu đầu vào thật (`weather_7d`: nhiệt độ, độ ẩm, số ngày ẩm > 90%, điểm sương, mưa + `nss_days` + `nearby_outbreaks_count`) trả về đúng 100% schema `AI_JSON_CONTRACT.md` Section 4 (`risk_score`, `risk_level`, `top_risk_diseases` kèm khuyến cáo tiếng Việt sát từng bệnh: Đạo ôn, Khô vằn, Bạc lá, Rầy nâu).
   - **Java Spring Boot module `forecast/`:** Tạo entity `OutbreakForecast` (map bảng `outbreak_forecasts`), `ForecastClient` (gọi `POST http://localhost:8000/api/v1/forecast`), `ForecastService` (tự gom `weather7d` từ `WeatherSyncService` + `nssDays` từ `FieldCrop` + `nearbyOutbreaksCount` từ `OutbreakService`, gọi FastAPI và lưu `outbreak_forecasts`), cùng REST API:
     - `POST /api/v1/forecasts/fields/{fieldId}/generate` *(tạo dự báo 3–5 ngày mới cho thửa ruộng)*
     - `GET /api/v1/forecasts/fields/{fieldId}` *(xem lịch sử dự báo của thửa ruộng)*
     - `GET /api/v1/forecasts/summary` *(`COOP_ADMIN` xem tổng hợp nguy cơ các thửa trong HTX mình; `SYSTEM_ADMIN` toàn tỉnh — phục vụ Dashboard React GĐ 2B!)*
4. **Đóng gói Docker Compose:**
   - Thêm service **`ai-service`** (`build: ../ai-service-fastapi`, `container_name: rice-ai-service`, cổng `8000:8000`, `depends_on: rabbitmq + minio`) chạy mặc định trong `infra/docker-compose.yml`.
   - Viết sẵn **`backend-springboot/Dockerfile`** (multi-stage build `eclipse-temurin:21-jdk-alpine` → `eclipse-temurin:21-jre-alpine`) và gắn service **`backend`** (cổng `8080:8080`) dưới **`profiles: ["full"]`** trong `infra/docker-compose.yml` — lúc dev vẫn chạy Java nhanh bằng `.\mvnw.cmd spring-boot:run`, lúc demo CV hoặc lên VPS chạy 1 lệnh `docker compose --profile full up -d --build`.

---

## 2. Cấu trúc dự án `ai-service-fastapi/`

```text
ai-service-fastapi/
├── Dockerfile                 # python:3.11-slim, non-root user, healthcheck /health
├── requirements.txt           # fastapi, uvicorn[standard], pydantic-settings, aio-pika, minio, pillow, pytest, httpx
├── .env.example
├── app/
│   ├── __init__.py
│   ├── config.py              # Settings đọc từ env (RabbitMQ, MinIO, latency, engine_mode=stub|onnx)
│   ├── schemas.py             # Pydantic v2 models khóa cứng 100% AI_JSON_CONTRACT.md
│   ├── storage.py             # MinIO client (download image + read metadata, upload gradcam JPEG)
│   ├── engines/
│   │   ├── __init__.py
│   │   ├── base.py            # ABC: InferenceEngine & ForecastEngine (chuẩn bị Hot-Swap ONNX ở GĐ 4C)
│   │   ├── stub_inference.py  # Kiểm tra ảnh Pillow, sinh kết quả tất định + demo hint, vẽ Grad-CAM++ heatmap
│   │   └── stub_forecast.py   # Công thức sinh thái học Đồng Tháp từ weather_7d + nss_days + nearby_outbreaks
│   ├── worker.py              # aio-pika async consumer (rice.diagnosis.request.q -> rice.diagnosis.result.q, retry/nack DLQ)
│   └── main.py                # FastAPI app + lifespan (start/stop worker) + GET /health + POST /api/v1/forecast
└── tests/
    ├── test_stub_inference.py # Test 7 lớp, demo hints (<0.60, healthy, heavy, reject), ảnh Grad-CAM++ JPEG hợp lệ
    └── test_forecast_api.py   # Test POST /api/v1/forecast & GET /health bằng FastAPI TestClient
```

---

## 3. Cập nhật nhỏ bên `backend-springboot/`

1. **`storage/MinioStorageService.java`:** Bổ sung `userMetadata(Map.of("original-filename", safeFilename))` khi upload ảnh lên `rice-images` (không đổi `image_key`, giữ nguyên bảo mật + hỗ trợ demo hints cho Stub).
2. **Module mới `vn.dongthap.riceai.forecast/`:**
   - `OutbreakForecast` entity (map bảng `outbreak_forecasts` trong `V1__init_schema.sql`).
   - `OutbreakForecastRepository`
   - `ForecastDtos` & `AiForecastClient` (`RestClient` gọi `${app.ai-service.url:http://localhost:8000}/api/v1/forecast`).
   - `ForecastService` & `ForecastController` (`/api/v1/forecasts/fields/{fieldId}/generate`, `/api/v1/forecasts/fields/{fieldId}`, `/api/v1/forecasts/summary`).
   - Thêm `ForecastServiceTest.java` vào bộ JUnit 5 tests.
3. **`backend-springboot/Dockerfile`** (multi-stage Java 21 Alpine) + cập nhật `infra/docker-compose.yml` (`ai-service` mặc định + `backend` trong `profiles: ["full"]`) và `infra/.env` / `infra/.env.example` (`AI_SERVICE_PORT=8000`).

---

## 4. Thứ tự triển khai & Tiêu chí nghiệm thu (Gate 2A)

1. **Bước 1 — Lưu Plan đã duyệt & Khởi tạo `ai-service-fastapi/`:** Chép `phase_2a_implementation_plan.md` vào `docs/plans/`, dựng toàn bộ mã nguồn FastAPI + `StubInferenceEngine` (Pillow Grad-CAM++) + `StubForecastEngine` + `aio-pika` Worker + `Dockerfile`.
2. **Bước 2 — Cập nhật `backend-springboot/` (`forecast/` + MinIO metadata + `Dockerfile`) & `infra/docker-compose.yml`:** Hoàn thiện `OutbreakForecast` + `AiForecastClient` + 3 API dự báo + cấu hình Docker Compose.
3. **Bước 3 — Chạy kiểm thử tự động song song (`pytest` + `JUnit 5`):**
   - Chạy `pytest` trong container/local cho `ai-service-fastapi/tests/` → PASS 100%.
   - Chạy `.\mvnw.cmd clean test` trong `backend-springboot/` → PASS 100% (Chặng 1A + 1B + 2A).
4. **Bước 4 — Nghiệm thu End-to-End thật (KHÔNG dùng `simulate-result` nữa!):**
   - Build & chạy `docker compose up -d --build ai-service` → xác nhận `rice-ai-service` **healthy** (`GET http://localhost:8000/health` → `200 OK`, RabbitMQ consumer đang lắng nghe `rice.diagnosis.request.q` với `consumers = 1`).
   - Khởi động Spring Boot (`localhost:8080`), test **luồng End-to-End hoàn toàn tự động**:
     1. Upload ảnh tên `blast_demo.jpg` qua `POST /api/v1/diagnoses` → chờ ~2 giây (FastAPI tự rút job từ `request.q`, tải ảnh từ MinIO, vẽ heatmap lưu vào `rice-gradcam`, đẩy kết quả về `result.q`, Spring Boot tự nhận & cập nhật MySQL!) → gọi `GET /api/v1/diagnoses/{id}` xác nhận `status = COMPLETED`, `predictedClassCode = Blast`, `protocolId = 2`, **`gradcamUrl` tải được HTTP `200 OK` (ảnh JPEG thật có lớp nhiệt Grad-CAM++)**!
     2. Upload ảnh tên `uncertain_leaf.jpg` → tự động đi hết đường ống ra `abstained = true`, **`protocolId = null`**, `PENDING_REVIEW`!
     3. Upload ảnh tên `heavy_bph.jpg` → tự động ra `Brown_Planthopper`, `HEAVY`, `alertLevel = RED`, `PENDING_REVIEW`!
     4. Gọi `POST /api/v1/forecasts/fields/1/generate` → Spring Boot tự lấy `weather7d` thật (Open-Meteo) + `nssDays` + `nearbyOutbreaksCount`, gọi sang FastAPI `POST /api/v1/forecast`, lưu thành công vào bảng **`outbreak_forecasts`** và đọc lại qua `GET /api/v1/forecasts/fields/1` & `GET /api/v1/forecasts/summary`!
   - Dọn sạch dữ liệu test tạm, đánh dấu `[x]` đủ 4 đầu việc Chặng 2A trong `MASTER_TIMELINE_KE_HOACH.md`, và commit cục bộ theo chuẩn **Conventional Commits tiếng Việt** *(chưa `git push`)*.

---

## 5. Lưu ý kỹ thuật cần kiểm soát chặt
- **Kết nối mạng nội bộ Docker (`rabbitmq:5672`, `minio:9000`) vs host (`localhost`):** Container `rice-ai-service` giao tiếp với `rabbitmq:5672` và `minio:9000` qua mạng Docker Compose, còn Spring Boot đang chạy trên host kết nối `localhost:8000` (và khi bật `--profile full` thì Spring Boot container dùng biến môi trường `AI_SERVICE_URL=http://ai-service:8000`, `DB_HOST=mysql`, `REDIS_HOST=redis`, `RABBITMQ_HOST=rabbitmq`, `MINIO_ENDPOINT=http://minio:9000`).
- **Tự kết nối lại RabbitMQ (`aio-pika.connect_robust`):** Đảm bảo nếu container RabbitMQ khởi động lại, Python Worker tự động reconnect mà không bị treo.
- **Không lộ bí mật:** Giữ `infra/.env` ngoài Git; mọi thông tin cấu hình mẫu nằm trong `.env.example`.
