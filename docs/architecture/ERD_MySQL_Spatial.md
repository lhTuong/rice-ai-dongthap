# Thiết kế ERD — MySQL 8.0 Spatial (Đa Hợp tác xã & Mùa vụ)

## 1. Sơ đồ quan hệ thực thể (Mermaid `erDiagram`)

```mermaid
erDiagram
    cooperatives ||--o{ users : "has coop admins"
    cooperatives ||--o{ fields : "manages plots"
    cooperatives ||--o{ seasonal_notifications : "publishes"
    cooperatives ||--o{ diagnoses : "tracks per coop"
    cooperatives ||--o{ weather_logs : "logs weather"
    cooperatives ||--o{ outbreak_forecasts : "forecasts risk"
    users ||--o{ fields : "owns (auto-claim via phone)"
    users ||--o{ protocol_audit_logs : "edits"
    users ||--o{ diagnoses : "submits/reviews"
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
    treatment_protocols ||--o{ diagnoses : "recommends"
    seasonal_notifications ||--o{ notification_receipts : "delivered to"
```

## 2. Các nguyên tắc thiết kế cốt lõi

1. **Cô lập dữ liệu đa Hợp tác xã (Multi-Cooperative Tenant Isolation):**
   - Khóa ngoại `cooperative_id` được đặt trực tiếp trên bảng **`fields`** (và denormalize trên `diagnoses`, `outbreak_forecasts`, `seasonal_notifications` để truy vấn nhanh có index), **KHÔNG** gắn cứng lên tài khoản `FARMER` trong bảng `users`.
   - Nhờ đó, **1 hộ nông dân** có thể quản lý nhiều thửa ruộng ở nhiều HTX khác nhau (ví dụ: ruộng ở HTX Lai Vung và HTX Vĩnh Thạnh, tỉnh Đồng Tháp), trong khi mỗi `COOP_ADMIN` chỉ xem/quản lý dữ liệu đúng `cooperative_id` của mình (`WHERE cooperative_id = :currentCoopId`).
2. **Đăng nhập bằng Số điện thoại & Tự động liên kết thửa ruộng (Auto-claim):**
   - Tất cả vai trò đăng nhập bằng `users.phone` (`UNIQUE`) + `password_hash` (`email` là tùy chọn).
   - Khi `COOP_ADMIN` tạo hộ thửa ruộng cho nông dân chưa có tài khoản, hệ thống lưu `fields.farmer_id = NULL` và `fields.owner_phone = '<SĐT>'`. Ngay khi nông dân đăng ký bằng đúng SĐT đó, Backend thực hiện:
     ```sql
     UPDATE fields SET farmer_id = :newUserId WHERE owner_phone = :phone AND farmer_id IS NULL;
     ```
3. **Tách bảng `field_crops` cho Số ngày sau sạ (NSS) & Thống kê theo vụ:**
   - Mỗi thửa ruộng (`fields`) có thể trải qua nhiều mùa vụ liên tiếp (`DX_2026_2027` — Vụ Đông Xuân, `HT_2027` — Vụ Hè Thu).
   - Tính `NSS = DATEDIFF(CURDATE(), field_crops.sowing_date)` phục vụ mô hình dự báo sớm Module 4 và giữ trọn lịch sử dịch bệnh tách bạch từng vụ trên Web Dashboard HTX.
4. **Quy ước trục tọa độ MySQL 8.0 `SRID 4326`:**
   - Trong MySQL 8.0, định dạng WKT cho hệ quy chiếu địa lý `SRID 4326` sử dụng thứ tự **`POINT(latitude longitude)`** (ví dụ HTX Lai Vung: `ST_GeomFromText('POINT(10.2905 105.6298)', 4326)`).
   - Cột `location` (bảng `fields`) và `center_location` (bảng `cooperatives`) đều khai báo `NOT NULL SRID 4326` và đánh **`SPATIAL INDEX`** để tối ưu hàm `ST_Distance_Sphere` quét ổ dịch bán kính 1–5 km.
5. **Lưu vết minh bạch phác đồ khuyến nông (`protocol_audit_logs`):**
   - Mọi thao tác `CREATE` / `UPDATE` / `DEACTIVATE` của `SYSTEM_ADMIN` trên `treatment_protocols` đều ghi lại `old_value_json`, `new_value_json`, `changed_by` và `change_reason`.
   - Phác đồ chỉ mang tính tham khảo theo nguyên tắc **"4 đúng"**, không tích hợp giao dịch mua bán thuốc hay sinh liều lượng tự do bằng LLM.
