# Rice AI Đồng Tháp

**Đề tài:** Nghiên cứu và xây dựng hệ thống dự báo, chẩn đoán sâu bệnh lúa ứng dụng trí tuệ nhân tạo tại tỉnh Đồng Tháp  
**Sinh viên thực hiện:** Lê Hữu Tường (`2380602497` — Lớp `23DTHB2`)  
**Giảng viên hướng dẫn:** ThS. Nguyễn Thanh Đăng  
**Thời gian:** `20/12/2026 – 31/05/2027` (2 vụ lúa Đông Xuân & Hè Thu tại tỉnh Đồng Tháp)

---

## Kiến trúc Monorepo

| Thư mục | Vai trò | Công nghệ chốt cứng |
| :--- | :--- | :--- |
| `backend-springboot/` | Máy chủ nghiệp vụ, Auth/RBAC, đa Hợp tác xã, phác đồ 4 đúng, Audit Log, Scheduler thời tiết, FCM | Java 21, Spring Boot 3, MySQL 8.0 Spatial, Flyway, RabbitMQ, MinIO |
| `ai-service-fastapi/` | Dịch vụ suy luận AI & Worker tiêu thụ hàng đợi chẩn đoán | Python, FastAPI, ONNX Runtime, RabbitMQ |
| `ml-kaggle-notebooks/` | Tiền xử lý dữ liệu, huấn luyện & kiểm thử 5 Module AI trên Kaggle GPU | ConvNeXt-Tiny → MobileNetV3-Large (KD + INT8), YOLOv8-Seg, LightGBM |
| `mobile-flutter/` | Ứng dụng đa nền tảng cho Nông dân (`FARMER`) — hỗ trợ Online & Offline TFLite | Flutter / Dart, TFLite |
| `web-dashboard-react/` | Web Dashboard cho Hợp tác xã (`COOP_ADMIN`) & Khuyến nông tỉnh (`SYSTEM_ADMIN`) | React (Vite + TypeScript) |
| `infra/` | Docker Compose local, script SQL Flyway (`V1`, `V2`), cấu hình RabbitMQ & MinIO | Docker Compose, MySQL 8.0, RabbitMQ 3, MinIO |
| `docs/` | Tài liệu kiến trúc (ERD, AI JSON Contract) & hướng dẫn thu thập ảnh thực địa | Markdown, Word, PDF |

---

## Khởi chạy hạ tầng Local (Giai đoạn 0)

```powershell
# 1. Sao chép file biến môi trường mẫu (nếu chưa có infra/.env)
Copy-Item infra/.env.example infra/.env

# 2. Khởi chạy MySQL 8.0 Spatial, RabbitMQ (+ DLQ), MinIO (+ auto-create buckets)
docker compose -f infra/docker-compose.yml up -d

# 3. Kiểm tra trạng thái container
docker compose -f infra/docker-compose.yml ps
```

| Dịch vụ | Địa chỉ truy cập local | Ghi chú |
| :--- | :--- | :--- |
| **MySQL 8.0 Spatial** | `localhost:3307` (`rice_ai_dongthap`) | Map cổng `3307` để tránh trùng MySQL Windows (`3306`) |
| **RabbitMQ Management** | `http://localhost:15672` | Tự tạo exchange, `request.q`, `result.q`, `dlx`, `dlq` |
| **MinIO Console** | `http://localhost:9001` (S3 API: `9000`) | Tự tạo 2 bucket: `rice-images`, `rice-gradcam` |
