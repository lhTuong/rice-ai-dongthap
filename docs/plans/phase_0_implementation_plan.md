# Kế hoạch triển khai — Giai đoạn 0 (20/12 – 23/12/2026)

> **Dự án:** Nghiên cứu và xây dựng hệ thống dự báo, chẩn đoán sâu bệnh lúa ứng dụng trí tuệ nhân tạo tại tỉnh Đồng Tháp
> **Tài liệu đối chiếu:** `D:\LapTrinh\Do_An_Tot_Nghiep\MASTER_TIMELINE_KE_HOACH.md` (v2 — Software-First / Contract-First)
> **Mục tiêu GĐ 0:** Dựng xong nền tảng Monorepo, ERD MySQL 8.0 Spatial + Flyway SQL V1/V2, JSON Contract cho AI, hạ tầng Docker Compose local và hướng dẫn chụp ảnh 1 trang gửi gia đình tại Đồng Tháp.

---

## 1. Tổng hợp 4 quyết định đã chốt từ `/grill-me`

1. **Đăng nhập & liên kết thửa ruộng:** Đăng nhập bằng **Số điện thoại + Mật khẩu** cho mọi vai trò (`email` tùy chọn). Bảng `fields` lưu cả `farmer_id` (nullable) và `owner_phone` để tự động liên kết các thửa ruộng do HTX tạo hộ ngay khi nông dân đăng ký tài khoản bằng đúng SĐT đó.
2. **Chuẩn khóa chính & Migration:** Khóa chính `BIGINT AUTO_INCREMENT` kết hợp **Flyway SQL Migration** (`V1__init_schema.sql`, `V2__seed_dongthap.sql`) trên **MySQL 8.0 Spatial**.
3. **Quản lý mùa vụ & Số ngày sau sạ (NSS):** Tách riêng bảng **`field_crops`** lưu từng vụ lúa (`Đông Xuân 2026–2027`, `Hè Thu 2027`), giống lúa, ngày sạ và trạng thái `ACTIVE` / `HARVESTED` để tính chuẩn NSS cho AI dự báo và tách bạch thống kê từng vụ.
4. **Git Monorepo & Tài liệu gia đình:** Clone repository `https://github.com/lhTuong/rice-ai-dongthap.git` vào `D:\LapTrinh\Do_An_Tot_Nghiep\rice-ai-dongthap` và xuất **Hướng dẫn 1 trang chụp ảnh/quay video** dạng `.docx` + `.pdf` chữ to dễ đọc gửi thẳng qua Zalo cho gia đình.

---

## 2. Cấu trúc Monorepo & Tệp sẽ tạo

```text
D:\LapTrinh\Do_An_Tot_Nghiep\rice-ai-dongthap\
├── backend-springboot/       # Java Spring Boot 3 (GĐ 1)
├── ai-service-fastapi/       # Python FastAPI + RabbitMQ Worker (GĐ 2 Stub -> GĐ 4 AI thật)
├── ml-kaggle-notebooks/      # Notebooks Kaggle GPU (GĐ 3 -> GĐ 4)
├── mobile-flutter/           # App Flutter Android/iOS (GĐ 2 -> GĐ 4)
├── web-dashboard-react/      # Web Dashboard React COOP_ADMIN & SYSTEM_ADMIN (GĐ 2)
├── infra/
│   ├── docker-compose.yml    # mysql:8.0 (3307), rabbitmq:3-management, minio + minio-init
│   ├── .env.example
│   ├── .env
│   ├── mysql/
│   │   ├── V1__init_schema.sql
│   │   └── V2__seed_dongthap.sql
│   └── rabbitmq/
│       ├── definitions.json
│       └── rabbitmq.conf
├── docs/
│   ├── architecture/
│   │   ├── ERD_MySQL_Spatial.md
│   │   └── AI_JSON_CONTRACT.md
│   └── huong-dan-gia-dinh/
│       ├── Huong_Dan_Chup_Anh_Lua_Dong_Thap.docx
│       └── Huong_Dan_Chup_Anh_Lua_Dong_Thap.pdf
├── .gitignore                # Chuẩn Java/Maven, Python, Flutter, React, .env, *.onnx/*.tflite/*.pt
├── README.md                 # Giới thiệu tổng quan dự án & hướng dẫn dựng hạ tầng GĐ 0
└── AGENTS.md                 # Bản sao quy tắc dự án từ thư mục cha
```

---

## 3. Thiết kế ERD MySQL 8.0 Spatial & AI JSON Contract

### 3.1. Sơ đồ ERD (Mermaid)

```mermaid
erDiagram
    cooperatives ||--o{ users : "has admins"
    cooperatives ||--o{ fields : "manages plots"
    cooperatives ||--o{ seasonal_notifications : "publishes"
    users ||--o{ fields : "owns (auto-claim via phone)"
    users ||--o{ protocol_audit_logs : "edits"
    users ||--o{ seasonal_notifications : "creates"
    users ||--o{ notification_receipts : "receives"
    fields ||--o{ field_crops : "has seasons"
    fields ||--o{ diagnoses : "has diagnoses"
    fields ||--o{ weather_logs : "logs weather"
    fields ||--o{ outbreak_forecasts : "forecasts risk"
    field_crops ||--o{ diagnoses : "tracks per crop"
    field_crops ||--o{ outbreak_forecasts : "computes NSS"
    disease_classes ||--o{ treatment_protocols : "defines"
    disease_classes ||--o{ diagnoses : "predicted as"
    disease_classes ||--o{ outbreak_forecasts : "risk target"
    treatment_protocols ||--o{ protocol_audit_logs : "audited by"
    seasonal_notifications ||--o{ notification_receipts : "delivered to"
```

### 3.2. Danh sách bảng trong `V1__init_schema.sql` (`BIGINT AUTO_INCREMENT`, `utf8mb4`)

1. **`cooperatives`** — Thông tin HTX tại Đồng Tháp (`province`, `district`, `commune`, `center_location POINT SRID 4326`, `status`).
2. **`users`** — Tài khoản mọi vai trò (`phone` UNIQUE, `password_hash`, `full_name`, `email` nullable, `role` ENUM `FARMER` / `COOP_ADMIN` / `SYSTEM_ADMIN`, `cooperative_id` chỉ gán cho `COOP_ADMIN`, `fcm_token`).
3. **`fields`** — Thửa ruộng (`cooperative_id` NOT NULL để cô lập dữ liệu đa HTX; `farmer_id` nullable + `owner_phone` phục vụ auto-claim khi nông dân đăng ký; `location POINT NOT NULL SRID 4326` kèm `SPATIAL INDEX`; `creation_mode` ENUM `COOP_CREATED` / `ONE_TAP_GPS` / `ADMIN_BOUNDARY`; `area_ha`).
4. **`field_crops`** — Mùa vụ trên từng thửa (`field_id`, `season_code`, `rice_variety`, `sowing_date`, `harvest_date`, `status` ENUM `ACTIVE` / `HARVESTED`).
5. **`disease_classes`** — 7 lớp trọng điểm tỉnh Đồng Tháp (`0_Healthy` → `6_Leaf_Folder`).
6. **`treatment_protocols`** — Phác đồ khuyến nông theo nguyên tắc 4 đúng (`disease_class_id`, `severity_level` ENUM `LIGHT` / `MEDIUM` / `HEAVY`, khuyến cáo an toàn, không chứa logic bán thuốc).
7. **`protocol_audit_logs`** — Lưu vết bắt buộc mọi thay đổi phác đồ (`protocol_id`, `changed_by`, `old_value_json`, `new_value_json`, `reason`, `created_at`).
8. **`diagnoses`** — Lượt chẩn đoán ảnh (`job_id` UNIQUE, `field_id`, `field_crop_id`, `source_mode` ENUM `ONLINE` / `OFFLINE_SYNC`, `image_key`, `gradcam_key`, `predicted_class_id`, `calibrated_confidence`, `lesion_percent`, `severity_level`, `alert_level` ENUM `GREEN` / `YELLOW` / `RED`, `review_status`, `status`).
9. **`weather_logs`** — Dữ liệu khí tượng ngày từ Open-Meteo / NASA POWER gắn theo thửa ruộng.
10. **`outbreak_forecasts`** — Kết quả dự báo sớm 3–5 ngày (`field_id`, `field_crop_id`, `disease_class_id`, `nss_days`, `nearby_outbreaks_count`, `risk_score`, `risk_level`).
11. **`seasonal_notifications` & `notification_receipts`** — Thông báo lịch mùa vụ (ngâm giống, sạ lúa, điều tiết nước, cắt lúa, cảnh báo dịch hại) cô lập theo `cooperative_id` và trạng thái đã nhận/đã đọc theo từng hộ nông dân.

### 3.3. Dữ liệu mẫu trong `V2__seed_dongthap.sql`

- 1 tài khoản **`SYSTEM_ADMIN`** (mô phỏng Chi cục Trồng trọt & BVTV tỉnh Đồng Tháp).
- 2 Hợp tác xã mẫu: **HTX Lai Vung** và **HTX Vĩnh Thạnh** (kèm tọa độ GPS thực tế).
- 2 tài khoản **`COOP_ADMIN`** (mỗi người quản lý riêng 1 HTX).
- 2 hộ nông dân mẫu **`FARMER`** (trong đó có **1 hộ sở hữu thửa ruộng ở cả 2 HTX** để kiểm thử mô hình đa HTX).
- 7 lớp bệnh chuẩn (`0_Healthy` → `6_Leaf_Folder`) và bộ phác đồ tham khảo 4 đúng mẫu.

### 3.4. Chốt JSON Contract (`docs/architecture/AI_JSON_CONTRACT.md`)

- Quy định cứng schema message trên RabbitMQ (`request`: `job_id`, `image_key`, `field_id`, `field_crop_id`, `sowing_date`; `result`: `job_id`, `status`, `gatekeeper_passed`, `predicted_class_code`, `calibrated_confidence`, `lesion_percent`, `severity_level`, `alert_level`, `gradcam_key`, `model_version`, `latency_ms`) và REST contract `/api/v1/forecast` phục vụ GĐ 2 (FastAPI Stub) & GĐ 4 (Hot-Swap AI thật).

---

## 4. Cấu hình Hạ tầng Docker Compose (`infra/docker-compose.yml`)

| Dịch vụ | Image | Cổng Host → Container | Cấu hình chính |
| :--- | :--- | :--- | :--- |
| **`mysql`** | `mysql:8.0` | **`3307:3306`** *(tránh đụng MySQL Windows ở `3306`)* | Tự mount & chạy `V1__init_schema.sql`, `V2__seed_dongthap.sql`; healthcheck `mysqladmin ping` |
| **`rabbitmq`** | `rabbitmq:3-management` | `5672:5672`, `15672:15672` | Tự nạp `definitions.json`: `rice.diagnosis.exchange`, `rice.diagnosis.request.q`, `rice.diagnosis.result.q`, `rice.diagnosis.dlx`, `rice.diagnosis.dlq` |
| **`minio`** + **`minio-init`** | `minio/minio` & `minio/mc` | `9000:9000`, `9001:9001` | Tự tạo sẵn 2 bucket: `rice-images` và `rice-gradcam` |

---

## 5. Tài liệu Hướng dẫn 1 trang gửi gia đình chụp ảnh đầu vụ Đông Xuân

- **Tệp xuất:** `docs/huong-dan-gia-dinh/Huong_Dan_Chup_Anh_Lua_Dong_Thap.{docx,pdf}`
- **Quy chuẩn:** Đúng **1 trang A4**, chữ to dễ đọc, ngôn ngữ bình dân phù hợp gửi Zalo.
- **Nội dung:** 7 nhóm đối tượng cần thu thập; cách quay video 10–15s chậm nét / chụp nguyên nền ruộng (tuyệt đối không ngắt lá đặt lên giấy trắng); lưu ý ánh sáng; và mẫu nhắn 2 dòng kèm theo (`tên bệnh nghi ngờ + số ngày sau sạ`).

---

## 6. Kế hoạch kiểm chứng & Cổng nghiệm thu (Gate 0)

> [!IMPORTANT]
> Trước khi mình chạy bước kiểm thử Docker và Git clone, bạn vui lòng:
> - **Mở sẵn Docker Desktop** trên máy.
> - Đảm bảo Git đã đăng nhập tài khoản **`lhTuong`** (nếu repo `rice-ai-dongthap` đang để chế độ Private).

1. **Kiểm tra Monorepo & Git:** Xác nhận clone thành công, đủ 7 thư mục con, `.gitignore`, `README.md`, `AGENTS.md`.
2. **Kiểm tra Docker Compose:** Chạy `docker compose -f infra/docker-compose.yml up -d`, xác nhận đủ 3 dịch vụ lõi (`mysql`, `rabbitmq`, `minio`) trạng thái `Up / healthy`.
3. **Kiểm tra MySQL 8.0 Spatial (`3307`):** Đủ bảng schema V1, tồn tại `SPATIAL INDEX` trên `fields.location`, chạy thử hàm `ST_Distance_Sphere`, đủ dữ liệu seed V2 (2 HTX, 1 hộ ruộng ở cả 2 HTX, 7 lớp bệnh, phác đồ mẫu).
4. **Kiểm tra RabbitMQ & MinIO:** Xác nhận RabbitMQ Management (`15672`) có đủ exchange/queue/DLQ và MinIO (`9001`) có đủ 2 bucket `rice-images`, `rice-gradcam`.
5. **Kiểm tra PDF Hướng dẫn gia đình:** Mở xem trực quan đảm bảo vừa khít đúng **1 trang A4** rõ nét.
6. **Cập nhật tiến độ:** Đánh dấu `[x]` toàn bộ 4 mục Giai đoạn 0 kèm ngày hoàn thành trong `D:\LapTrinh\Do_An_Tot_Nghiep\MASTER_TIMELINE_KE_HOACH.md` và commit đợt đầu tiên.
