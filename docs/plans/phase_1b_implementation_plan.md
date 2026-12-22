# Kế hoạch triển khai — Giai đoạn 1, Chặng 1B (02/01 – 10/01/2027)

> **Dự án:** Nghiên cứu và xây dựng hệ thống dự báo, chẩn đoán sâu bệnh lúa ứng dụng trí tuệ nhân tạo tại tỉnh Đồng Tháp  
> **Tài liệu đối chiếu:** `D:\LapTrinh\Do_An_Tot_Nghiep\MASTER_TIMELINE_KE_HOACH.md` (Gate 1 — **Mốc báo cáo GVHD #1: 10/01/2027**) & `rice-ai-dongthap/docs/architecture/AI_JSON_CONTRACT.md`  
> **Mục tiêu Chặng 1B:** Hoàn thiện toàn bộ hạ tầng bất đồng bộ & không gian cho Backend Spring Boot 3 gồm **MinIO SDK**, **RabbitMQ Producer/Consumer + Retry/DLQ**, **cơ chế Non-blocking Human-in-the-Loop & Ngưỡng từ chối an toàn (`< 0.60`)**, **MySQL 8.0 Spatial quét ổ dịch 1–5 km**, **Scheduler thời tiết Open-Meteo**, **Thông báo mùa vụ + FCM**, hoàn tất **Swagger OpenAPI 3** và vượt qua **Gate 1**.

---

## 1. Tổng hợp 5 quyết định đã chốt từ `/grill-me` (+ Nâng cấp an toàn nông học)

1. **Firebase Cloud Messaging (FCM):** Tích hợp sẵn **`firebase-admin` SDK thật** kèm chế độ tự động **Fallback Mock/Log** (`app.fcm.enabled=false` khi chưa nạp `serviceAccountKey.json`). Toàn bộ bản ghi `seasonal_notifications`, `notification_receipts` và API lưu `fcm_token` chạy thật 100%; sang GĐ 2C chỉ cần thả tệp JSON và bật `true` là bắn Push thật.
2. **MinIO Upload & Presigned URL:** Nông dân/Swagger upload trực tiếp ảnh lá lúa qua Spring Boot (`multipart/form-data`, tối đa **10 MB**, chỉ chấp nhận `image/jpeg`, `image/png`, `image/webp`). Backend lưu vào bucket `rice-images` theo khóa chuẩn `yyyy/MM/coop-{coopId}/field-{fieldId}/{jobId}.{ext}` (khớp `AI_JSON_CONTRACT.md`) và trả **Presigned GET URL** (hạn 60 phút) cho cả ảnh gốc (`rice-images`) lẫn ảnh Grad-CAM++ (`rice-gradcam`).
3. **RabbitMQ Retry, Dead-Letter Queue, Non-blocking Human-in-the-Loop & Ngưỡng từ chối an toàn (`< 0.60`):**
   - Tuân thủ 100% topology & JSON schema của `AI_JSON_CONTRACT.md` (`rice.diagnosis.exchange`, `rice.diagnosis.request.q`, `rice.diagnosis.result.q`, `rice.diagnosis.dlx` → `rice.diagnosis.dlq`).
   - Bật **Spring AMQP Retry** (tối đa **3 lần**, backoff `1s → 2s → 4s`), vượt quá tự đẩy sang **`rice.diagnosis.dlq`** (không requeue lặp vô hạn).
   - **Quy tắc xử lý 4 vùng quyết định nông học (Non-blocking — không bắt nông dân chờ cán bộ duyệt):**
     - **Vùng 1 — Từ chối kết luận an toàn (`calibrated_confidence < 0.60`, *Selective Prediction / Abstention*):** Backend trả ngay `status = COMPLETED`, `abstained = true`, **`protocol_id = NULL`** *(tuyệt đối không gợi ý phác đồ thuốc BVTV để tránh nông dân phun nhầm gây mất tiền khi ảnh mờ, thiếu dinh dưỡng/ngộ độc phèn hoặc bệnh ngoài 7 lớp)*, hiển thị cảnh báo *"AI chưa đủ cơ sở kết luận — không tự ý phun thuốc, vui lòng chụp lại rõ nét hơn hoặc chờ cán bộ HTX kiểm tra"*, đặt `alert_level = YELLOW` và đẩy thẳng **`review_status = PENDING_REVIEW`** lên Dashboard HTX.
     - **Vùng 2 — `GREEN` (`calibrated_confidence ≥ 0.85` & mức `NONE`/`LIGHT`):** Trả ngay kết quả + phác đồ tham khảo theo nguyên tắc IPM/"4 đúng" (`review_status = NOT_REQUIRED`, giúp giảm 70–80% tải duyệt cho cán bộ HTX).
     - **Vùng 3 — `YELLOW` (`0.60 ≤ calibrated_confidence < 0.85` hoặc mức `MEDIUM`):** Chạy song song 2 luồng: trả ngay kết quả AI + phác đồ tham khảo (kèm nhãn lưu ý cần theo dõi) cho nông dân, đồng thời đẩy `review_status = PENDING_REVIEW` lên Dashboard HTX để cán bộ kiểm tra tránh chẩn đoán nhầm.
     - **Vùng 4 — `RED` (mức `HEAVY` >30% diện tích lá hoặc sâu hại nguy hiểm như Rầy nâu):** Trả ngay cảnh báo đỏ + hướng dẫn xử lý sơ cấp an toàn cho nông dân, đồng thời đẩy `review_status = PENDING_REVIEW` ưu tiên cao lên HTX để kích hoạt khoanh vùng ổ dịch.
     - Khi cán bộ HTX (`COOP_ADMIN` / `SYSTEM_ADMIN`) rà soát xong (`CONFIRMED` hoặc `CORRECTED` kèm ghi chú), hệ thống tự động cập nhật lại `protocol_id` (nếu có hiệu chỉnh lớp bệnh) và bắn thông báo FCM thứ hai báo *"Cán bộ kỹ thuật HTX đã xác nhận/hiệu chỉnh kết quả"*.
   - Bổ sung 1 endpoint test nội bộ (`POST /api/v1/diagnoses/simulate-result`, chỉ `SYSTEM_ADMIN`, bật qua `app.rabbitmq.simulate-enabled=true`) để demo trọn luồng RabbitMQ + Abstention `< 0.60` + DLQ ngay trên Swagger ở Gate 1.
4. **Đồng bộ thời tiết Open-Meteo theo từng thửa ruộng (`weather_logs`):**
   - Scheduled Job chạy hằng sáng lúc **`05:30` (giờ Việt Nam)** đồng bộ dữ liệu thật 7 ngày gần nhất từ Open-Meteo cho **từng thửa ruộng (`field_id`)**.
   - Áp dụng kỹ thuật **gom nhóm lưới tọa độ ~1 km** (`round(lat, 2), round(lng, 2)`) trong bộ nhớ để chỉ gọi Open-Meteo 1 lần/ô lưới rồi phân phối vào từng thửa (vừa có dữ liệu riêng từng thửa ruộng, vừa tránh rate-limit khi quy mô lên hàng trăm thửa).
   - Cung cấp API `POST /api/v1/weather/sync` (`SYSTEM_ADMIN`/`COOP_ADMIN`) để kích hoạt kéo dữ liệu thật ngay khi test/demo.
5. **Quét ổ dịch không gian MySQL 8.0 Spatial (`1–5 km`):**
   - Quét **xuyên ranh giới Hợp tác xã** bằng `ST_Distance_Sphere` trong bán kính `1–5 km` để cảnh báo lây lan sát thực tế ngoài đồng, nhưng **ẩn danh hoàn toàn PII** của hộ/HTX khác (chỉ trả loại bệnh, mức độ, khoảng cách mét/km và tọa độ làm tròn ~110 m; tuyệt đối không lộ tên hay SĐT chủ ruộng).

---

## 2. Cập nhật Dependency & Cấu hình (`backend-springboot/`)

### 2.1. Bổ sung vào `pom.xml`
- `org.springframework.boot:spring-boot-starter-amqp` (RabbitMQ Producer/Consumer + Retry + DLQ)
- `io.minio:minio:8.5.17` (MinIO Java SDK)
- `com.google.firebase:firebase-admin:9.4.3` (Firebase Cloud Messaging SDK)
- *(Dùng sẵn `RestClient` tích hợp của Spring Boot 3.4 để gọi Open-Meteo, không cần thêm thư viện HTTP ngoài.)*

### 2.2. Bổ sung cấu hình vào `application.yml`
- `spring.servlet.multipart`: `max-file-size: 10MB`, `max-request-size: 12MB`
- `spring.rabbitmq`: `host: localhost`, `port: 5672`, `username: rice_admin`, `password: rice_rabbit_2026`, `listener.simple.retry` (`enabled: true`, `max-attempts: 3`, `initial-interval: 1000ms`, `multiplier: 2.0`, `max-interval: 4000ms`), `default-requeue-rejected: false`
- `app.diagnosis`: `abstain-confidence-threshold: 0.60`, `high-confidence-threshold: 0.85`
- `app.minio`: `endpoint: http://localhost:9000`, `access-key: rice_minio`, `secret-key: rice_minio_2026`, `images-bucket: rice-images`, `gradcam-bucket: rice-gradcam`, `presigned-expiry-minutes: 60`
- `app.weather`: `open-meteo-url: https://api.open-meteo.com/v1/forecast`, `sync-cron: "0 30 5 * * *"`, `past-days: 7`
- `app.fcm`: `enabled: ${FCM_ENABLED:false}`, `credentials-path: ${FCM_CREDENTIALS_PATH:}`
- `app.rabbitmq`: `simulate-enabled: ${RABBITMQ_SIMULATE_ENABLED:true}`
- Bật `@EnableScheduling` trong `RiceAiApplication.java`.

---

## 3. Kiến trúc 5 module mới trong `vn.dongthap.riceai`

| Package | Thành phần chính | Trách nhiệm |
| :--- | :--- | :--- |
| `storage/` | `MinioProperties`, `MinioConfig`, `MinioStorageService` | Validate định dạng/dung lượng ảnh (≤10 MB, JPEG/PNG/WebP), upload vào `rice-images`, sinh **Presigned GET URL (60 phút)** cho `rice-images` & `rice-gradcam` |
| `diagnosis/` | `Diagnosis` entity + enums, `DiagnosisRepository`, `DiagnosisRabbitConfig`, `DiagnosisMessageDtos` (snake_case khớp `AI_JSON_CONTRACT.md`), `DiagnosisProducer`, `DiagnosisResultConsumer`, `DiagnosisService`, `DiagnosisController` | Upload ảnh & tạo job `PENDING` → bắn `diagnosis.request` sang RabbitMQ; tiêu thụ `diagnosis.result` áp dụng **4 vùng quyết định nông học** (gồm **ngưỡng từ chối an toàn `< 0.60`** không gắn phác đồ thuốc, và **Non-blocking Human-in-the-Loop**); Retry 3 lần → `rice.diagnosis.dlq`; rà soát `CONFIRMED`/`CORRECTED` (cập nhật lại phác đồ + bắn FCM cho nông dân); endpoint giả lập cho `SYSTEM_ADMIN` |
| `outbreak/` | `OutbreakDtos`, `OutbreakService`, `OutbreakController` | Truy vấn không gian MySQL 8.0 Spatial (`ST_Distance_Sphere`) quét ổ dịch bán kính `1–5 km` xuyên HTX có ẩn danh PII + API Heatmap dịch tễ cô lập theo HTX |
| `weather/` | `WeatherLog`, `WeatherLogRepository`, `OpenMeteoClient`, `WeatherSyncService`, `WeatherDtos`, `WeatherController` | Scheduled Job `05:30` VN kéo Open-Meteo thật 7 ngày cho từng thửa ruộng (gom lưới ~1 km chống rate-limit, upsert idempotent) + trigger tay + API tổng hợp `weather_7d` chuẩn bị cho AI Dự báo |
| `notification/` | `SeasonalNotification`, `NotificationReceipt`, enums, repositories, `FcmProperties`, `FcmPushService`, `NotificationDtos`, `NotificationService`, `NotificationController` | Quản trị thông báo mùa vụ (`SOAKING_SEED`, `SOWING`, `WATER_CONTROL`, `HARVEST`, `PEST_ALERT`, `GENERAL`) cô lập nghiêm ngặt theo HTX; tạo `notification_receipts` cho từng hộ nông dân trong HTX; gửi Push qua Firebase Admin SDK hoặc Fallback Mock/Log; API lưu `fcm_token` (`PUT /api/v1/users/me/fcm-token`) |

---

## 4. Danh sách API chính của Chặng 1B

### Chẩn đoán ảnh, MinIO & RabbitMQ (`/api/v1/diagnoses`)
- `POST /api/v1/diagnoses` *(multipart/form-data: `fieldId`, `image`, `sourceMode?`)* — Kiểm tra quyền truy cập thửa ruộng, upload ảnh lên MinIO `rice-images`, lưu bản ghi `PENDING` kèm `field_crop_id` đang `ACTIVE` & `nss_days`, đẩy JSON message sang `rice.diagnosis.request.q`, trả `202 Accepted` cùng `jobId` và `imageUrl` (Presigned URL).
- `GET /api/v1/diagnoses` *(lọc theo quyền: `FARMER` thấy của mình, `COOP_ADMIN` thấy HTX mình, `SYSTEM_ADMIN` toàn tỉnh; hỗ trợ lọc `fieldId`, `status`, `alertLevel`, `reviewStatus`)* — Phân trang.
- `GET /api/v1/diagnoses/{id}` — Chi tiết ca chẩn đoán kèm **Presigned URL** ảnh gốc, **Presigned URL** Grad-CAM++ (nếu có), cờ `abstained` (`true` nếu `calibrated_confidence < 0.60`), `advisoryNotice` (nhãn cảnh báo theo 4 vùng) và chi tiết **phác đồ "4 đúng"** (`null` nếu AI từ chối kết luận để an toàn).
- `PATCH /api/v1/diagnoses/{id}/review` *(`COOP_ADMIN` đúng HTX / `SYSTEM_ADMIN`)* — Chuyển `reviewStatus` sang `CONFIRMED` hoặc `CORRECTED` kèm `reviewNote` (tùy chọn sửa `correctedClassId` + tự gắn lại đúng `protocol_id`) và bắn thông báo FCM xác nhận cho nông dân.
- `POST /api/v1/diagnoses/simulate-result` *(`SYSTEM_ADMIN`, chỉ bật khi `app.rabbitmq.simulate-enabled=true`)* — Đẩy message kết quả giả lập đúng chuẩn `AI_JSON_CONTRACT.md` (hỗ trợ test cả ca `GREEN`, `YELLOW`, `RED`, ca từ chối `< 0.60` và payload lỗi đẩy sang DLQ) vào `rice.diagnosis.exchange`.

### Quét ổ dịch không gian MySQL 8.0 Spatial (`/api/v1/outbreaks`)
- `GET /api/v1/outbreaks/nearby?fieldId={id}&radiusKm={1..5}&days={1..30}` — Quét ổ dịch bằng `ST_Distance_Sphere` quanh thửa ruộng, xuyên HTX nhưng **ẩn toàn bộ PII** của ruộng ngoài quyền sở hữu/ngoài HTX; chỉ tính các ca `COMPLETED` có `calibrated_confidence ≥ 0.60` hoặc đã được cán bộ `CONFIRMED`/`CORRECTED` (tránh nhiễu từ ca AI không chắc chắn!); trả danh sách điểm ổ dịch ẩn danh, tổng hợp số ca theo từng bệnh và mức cảnh báo khu vực (`GREEN`/`YELLOW`/`RED`).
- `GET /api/v1/outbreaks/heatmap?cooperativeId=&diseaseClassId=&days=14` *(`COOP_ADMIN` tự khóa theo HTX mình; `SYSTEM_ADMIN` toàn tỉnh)* — Dữ liệu điểm tọa độ phục vụ bản đồ dịch tễ trên Web React (GĐ 2B).

### Đồng bộ thời tiết Open-Meteo (`/api/v1/weather`)
- `POST /api/v1/weather/sync?fieldId=&pastDays=7` *(`SYSTEM_ADMIN` / `COOP_ADMIN`)* — Kéo dữ liệu khí tượng thật từ Open-Meteo và upsert vào `weather_logs`.
- `GET /api/v1/weather/fields/{fieldId}?days=7` — Xem chuỗi khí tượng ngày của thửa ruộng kèm khối tổng hợp `weather7d` (khớp 100% đầu vào `POST /api/v1/forecast` trong `AI_JSON_CONTRACT.md`).

### Thông báo mùa vụ & FCM (`/api/v1/notifications`, `/api/v1/users/me/fcm-token`)
- `PUT /api/v1/users/me/fcm-token` — App Flutter đăng ký/cập nhật `fcm_token` của thiết bị.
- `POST /api/v1/notifications` *(`COOP_ADMIN` chỉ gửi trong HTX mình; `SYSTEM_ADMIN` chọn `cooperativeId`)* — Tạo `seasonal_notifications`, tự động tìm tất cả `FARMER` có thửa ruộng trong HTX đó, tạo `notification_receipts` và gọi `FcmPushService`.
- `GET /api/v1/notifications/sent` *(`COOP_ADMIN` / `SYSTEM_ADMIN`)* — Lịch sử thông báo đã phát của HTX kèm tỷ lệ đã gửi/đã đọc.
- `GET /api/v1/notifications/inbox` *(`FARMER`)* — Hộp thư thông báo của nông dân (gộp theo mọi HTX mà nông dân có ruộng!) kèm `unreadCount`.
- `PATCH /api/v1/notifications/{notificationId}/read` *(`FARMER`)* — Đánh dấu đã đọc (`is_read = 1`, `read_at = NOW()`).

---

## 5. Thứ tự triển khai & Tiêu chí nghiệm thu (Gate 1 — Mốc báo cáo GVHD #1)

1. **Bước 1 — Lưu Plan đã duyệt & Cập nhật `pom.xml` / `application.yml`:** Chép bản sao `phase_1b_implementation_plan.md` vào `docs/plans/` (theo `AGENTS.md`), thêm `starter-amqp`, `minio`, `firebase-admin` và bật `@EnableScheduling`.
2. **Bước 2 — Triển khai `storage/` (MinIO) & `diagnosis/` (RabbitMQ Producer/Consumer + Retry/DLQ + Abstention `< 0.60` + Review):** Hoàn thiện upload ảnh, Presigned URL, hợp đồng JSON `AI_JSON_CONTRACT.md`, 4 vùng quyết định nông học và endpoint giả lập cho Gate 1.
3. **Bước 3 — Triển khai `outbreak/` (MySQL 8.0 Spatial 1–5 km ẩn danh) & `weather/` (Open-Meteo Scheduler theo thửa ruộng):** Hoàn thiện truy vấn `ST_Distance_Sphere`, gom lưới tọa độ Open-Meteo và tổng hợp `weather7d`.
4. **Bước 4 — Triển khai `notification/` (Thông báo mùa vụ cô lập HTX + FCM Fallback) & `fcm_token`:** Hoàn thiện gửi thông báo theo HTX, hộp thư nông dân đa HTX và `FcmPushService`.
5. **Bước 5 — Viết 4 bộ JUnit 5 Test mới & Kiểm chứng live toàn bộ Gate 1:**
   - `.\mvnw.cmd clean test` — toàn bộ test Chặng 1A + Chặng 1B **PASS 100%** (bao gồm unit test xác minh ca `calibrated_confidence = 0.52 < 0.60` đặt `protocolId = null`, `abstained = true`, `reviewStatus = PENDING_REVIEW`).
   - **Live Gate 1 Verification** trên Docker stack thật (`MySQL 8.0 Spatial` + `Redis` + `RabbitMQ` + `MinIO` + `Open-Meteo` thật):
     - Upload ảnh JPEG thật qua `POST /api/v1/diagnoses` → kiểm chứng file trong MinIO `rice-images`, Presigned URL trả HTTP `200`, và message xuất hiện trong `rice.diagnosis.request.q`.
     - Gọi `POST /api/v1/diagnoses/simulate-result` test cả **ca thường (`0.89`)** (gắn `protocol_id` + `PENDING_REVIEW` → `COOP_ADMIN` bấm `CONFIRMED`) lẫn **ca từ chối an toàn (`0.52 < 0.60`)** (`protocol_id = null`, `abstained = true`, `PENDING_REVIEW`).
     - Bắn 1 message lỗi vào `rice.diagnosis.result.q` → xác nhận sau 3 lần retry nhảy vào **`rice.diagnosis.dlq`**!
     - Test `GET /api/v1/outbreaks/nearby?fieldId=1&radiusKm=5` (kiểm chứng `ST_Distance_Sphere` + ẩn danh PII + loại trừ ca `< 0.60` chưa xác nhận).
     - Test `POST /api/v1/weather/sync` kéo dữ liệu thời tiết thật của Đồng Tháp từ Open-Meteo vào `weather_logs`.
     - Test `COOP_ADMIN` Lai Vung gửi thông báo `SOAKING_SEED` → xác nhận cô lập đúng nông dân HTX Lai Vung, nhận trong `/inbox`, đánh dấu đã đọc, và lưu `fcm_token`.
     - Dọn sạch dữ liệu test tạm, tick `[x]` 6 đầu việc Chặng 1B trong `MASTER_TIMELINE_KE_HOACH.md`, và commit cục bộ theo chuẩn **Conventional Commits tiếng Việt** *(chưa `git push`)*.

---

## 6. Lưu ý kỹ thuật cần kiểm soát chặt
- **Jackson Snake_Case trên RabbitMQ vs CamelCase trên REST:** `DiagnosisMessageDtos` dùng `@JsonProperty("job_id")`, `@JsonProperty("predicted_class_code")`... để khóa cứng khớp 100% `AI_JSON_CONTRACT.md` với FastAPI Python ở GĐ 2A, không ảnh hưởng JSON camelCase của REST API.
- **Không cần đổi schema DB cho Abstention:** Cột `protocol_id` và `calibrated_confidence` trong bảng `diagnoses` (`V1__init_schema.sql`) đã cho phép `NULL` sẵn, nên quy tắc từ chối kết luận `< 0.60` hoạt động sạch sẽ mà không cần sửa DDL!
- **MinIO Presigned URL trên Windows local:** MinIO chạy ở `http://localhost:9000` nên Presigned URL sinh từ `MinioClient` sẽ mở trực tiếp được từ trình duyệt, Swagger, React và Flutter local mà không bị lỗi sai chữ ký Host header.
- **Tôn trọng dữ liệu sạch của Seed DB:** Mọi kiểm thử live (upload MinIO, queue RabbitMQ, bản ghi DB tạm) sẽ được dọn sạch sau khi xác minh thành công.
