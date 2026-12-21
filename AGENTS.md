# Project Rules — Đồ Án Tốt Nghiệp (Rice AI Đồng Tháp)

Các quy tắc này áp dụng bắt buộc trong phạm vi dự án `D:\LapTrinh\Do_An_Tot_Nghiep` và mọi thư mục con (bao gồm Monorepo `rice-ai-dongthap`).

## 1. Quy trình bắt buộc khi dùng `/grill-me` (Grill-Me → Plan Artifact → Approval → Execute)
- Trong bất kỳ cuộc trò chuyện nào thuộc dự án này, khi người dùng chọn chế độ `/grill-me`:
  1. Phỏng vấn từng câu một bằng công cụ `ask_question` (kèm phương án khuyến nghị).
  2. Sau khi tổng hợp đầy đủ tất cả câu trả lời của người dùng, **BẮT BUỘC** tạo 1 tệp **Plan Artifact dạng `.md`** (`UserFacing: true`, `RequestFeedback: true` để hiển thị giao diện Plan `.md` kèm nút **Proceed** cho người dùng duyệt) trình bày chi tiết các bước thực hiện, tệp sẽ tạo/sửa, tiêu chí hoàn thành và rủi ro/phụ thuộc. Không chỉ viết kế hoạch dưới dạng tin nhắn chat thường.
  3. **Dừng lại chờ người dùng xem qua tệp Plan `.md` và bấm duyệt (Proceed / xác nhận)** trước khi tạo/sửa tệp dự án, viết mã nguồn hoặc chạy bất kỳ lệnh thực thi nào. Tuyệt đối không tự ý bắt tay thực thi ngay sau khi kết thúc hỏi đáp `/grill-me`.
  4. **Lưu trữ Plan đã duyệt vào repository:** Ngay sau khi người dùng duyệt bất kỳ Plan triển khai nào của từng giai đoạn/chặng, **BẮT BUỘC lưu bản sao `.md`** của Plan đó vào thư mục `D:\LapTrinh\Do_An_Tot_Nghiep\rice-ai-dongthap\docs\plans\` (ví dụ: `phase_0_implementation_plan.md`, `phase_1a_implementation_plan.md`, `phase_1b_implementation_plan.md`, ...).

## 2. Tuân thủ `MASTER_TIMELINE_KE_HOACH.md`
- Trước khi bắt đầu **mỗi giai đoạn / chặng**, luôn đọc `D:\LapTrinh\Do_An_Tot_Nghiep\MASTER_TIMELINE_KE_HOACH.md` để bám đúng thứ tự ưu tiên (v2 — Software-First / Contract-First), công nghệ đã chốt và phạm vi hiện tại.
- Chỉ chuyển sang chặng kế tiếp khi đạt đủ **Tiêu chí hoàn thành (Gate)** của chặng hiện tại.
- Cập nhật trạng thái trực tiếp `[ ]` → `[x]` kèm ngày hoàn thành thực tế sau khi xong mỗi đầu việc.

## 3. Thông tin đề tài & Công nghệ chốt cứng
- **Tên đề tài:** NGHIÊN CỨU VÀ XÂY DỰNG HỆ THỐNG DỰ BÁO, CHẨN ĐOÁN SÂU BỆNH LÚA ỨNG DỤNG TRÍ TUỆ NHÂN TẠO TẠI TỈNH ĐỒNG THÁP
- **Sinh viên thực hiện:** Lê Hữu Tường (MSSV: `2380602497` — Lớp: `23DTHB2`)
- **Giảng viên hướng dẫn:** ThS. Nguyễn Thanh Đăng
- **Phạm vi dữ liệu & thời gian:** 20/12/2026 – 31/05/2027 (2 vụ lúa Đông Xuân & Hè Thu tại tỉnh Đồng Tháp).
- **Stack chốt cứng (không tự ý đổi sang công nghệ khác):**
  - Backend & DB: `Java Spring Boot 3`, `MySQL 8.0 Spatial`, `Redis` (Refresh Token Rotation & Access Token Blacklist), `RabbitMQ` (AMQP + Dead-Letter Queue), `MinIO`, `Firebase Cloud Messaging (FCM)`.
  - AI & Inference: `Python FastAPI` (ONNX Runtime), `ConvNeXt-Tiny` (Teacher) → `MobileNetV3-Large` (Student-KD TFLite Offline FP16/INT8), `MobileNetV3-Small` + Laplacian/HSV (Gatekeeper), `YOLOv8-Seg` (Phân đoạn vết bệnh), `LightGBM/XGBoost` vs `LSTM/1D-CNN` (Dự báo 3–5 ngày).
  - Frontend: `Flutter` (Android/iOS — `FARMER`), `React` (Web Dashboard — `COOP_ADMIN` & `SYSTEM_ADMIN`).
  - Triển khai: Local Docker Compose (12/2026 – 03/2027); thuê VPS riêng (RAM ≥ 4–8GB, Docker Compose + HTTPS + tên miền riêng) từ tháng 04/2027.

## 4. Chống rò rỉ dữ liệu (Zero Data Leakage)
- Tuyệt đối khóa két tập `locked_test_benchmark` (100–150 ảnh độc lập Vụ Hè Thu tại tỉnh Đồng Tháp); không dùng để train, chọn siêu tham số, Early Stopping hay Temperature Scaling; chỉ mở đúng 1 lần duy nhất ở Chặng 5C (`TN-01` → `TN-05`).

## 5. Quy chuẩn Git Commit
- Mọi commit phải tuân thủ **Conventional Commits chuẩn quốc tế** (`feat`, `fix`, `chore`, `docs`, `refactor`, `test` kèm `(<scope>):`) với **nội dung mô tả viết bằng tiếng Việt** có dấu đầy đủ (ví dụ: `feat(phase-1b): tích hợp MinIO, RabbitMQ DLQ và truy vấn không gian 1-5 km`).
- Không tự ý chạy `git push` lên GitHub khi chưa có xác nhận từ người dùng.
