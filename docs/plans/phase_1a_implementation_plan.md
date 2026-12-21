# Kế hoạch triển khai — Giai đoạn 1, Chặng 1A (24/12/2026 – 01/01/2027)

> **Dự án:** Nghiên cứu và xây dựng hệ thống dự báo, chẩn đoán sâu bệnh lúa ứng dụng trí tuệ nhân tạo tại tỉnh Đồng Tháp  
> **Tài liệu đối chiếu:** `D:\LapTrinh\Do_An_Tot_Nghiep\MASTER_TIMELINE_KE_HOACH.md` (v2 — Software-First / Contract-First)  
> **Mục tiêu Chặng 1A:** Xây dựng hoàn chỉnh lõi **Java Spring Boot 3** gồm xác thực JWT + Redis, phân quyền RBAC 3 vai trò, cô lập dữ liệu đa Hợp tác xã, 3 luồng tạo thửa ruộng (gồm Auto-claim), quản lý mùa vụ (`field_crops` + NSS), cơ sở tri thức phác đồ "4 đúng" kèm Audit Log bắt buộc, Swagger UI và bộ JUnit 5 Test.

---

## 1. Tổng hợp 5 quyết định đã chốt từ `/grill-me`

1. **Phạm vi triển khai:** Chia 2 chặng đúng Master Timeline — hoàn thiện & kiểm thử kỹ **Chặng 1A** trước, rồi mới sang Chặng 1B (MinIO, RabbitMQ, Spatial 1–5 km, Open-Meteo, FCM).
2. **Build Tool & Runtime:** **Maven** (`pom.xml` + `mvnw` / `mvnw.cmd`) chạy trên **Java 21.0.7 LTS** sẵn có (không cần cài `mvn` toàn cục).
3. **Cơ chế Refresh Token & Đăng xuất:** Thêm container **`redis:7-alpine`** (cổng `6379`, giới hạn `--maxmemory 128mb`) vào `infra/docker-compose.yml` để lưu **Refresh Token Rotation** và **Access Token Blacklist** qua Spring Data Redis.
4. **Phân quyền RBAC chặt chẽ:**
   - `FARMER`: tự đăng ký công khai bằng SĐT + mật khẩu (tự động `auto-claim` thửa ruộng theo `owner_phone`), quản lý thửa ruộng & mùa vụ của riêng mình (hỗ trợ sở hữu ruộng ở nhiều HTX), xem phác đồ (read-only).
   - `COOP_ADMIN`: quản lý hộ nông dân, thửa ruộng (`COOP_CREATED`), mùa vụ **chỉ trong `cooperative_id` của HTX mình** (cố truy cập HTX khác → `403 Forbidden`), xem phác đồ & lịch sử Audit Log (read-only).
   - `SYSTEM_ADMIN` *(Chi cục Trồng trọt & BVTV tỉnh)*: quản lý danh mục HTX (`cooperatives`), tạo/khóa tài khoản `COOP_ADMIN`, và toàn quyền CRUD `treatment_protocols` (mọi thay đổi bắt buộc có `change_reason` và ghi `old_value_json`/`new_value_json` vào `protocol_audit_logs`).
5. **Tài liệu API & Kiểm thử ngay trong Chặng 1A:** Bật sớm **Swagger UI (SpringDoc OpenAPI 3)** tại `http://localhost:8080/swagger-ui.html` (hỗ trợ Authorize Bearer JWT) + viết bộ **JUnit 5 Test** cho các luồng nghiệp vụ cốt lõi.

> [!NOTE]
> **Mật khẩu mặc định cho 5 tài khoản demo seed (`V3__sync_demo_bcrypt_passwords.sql`):** Kế hoạch đề xuất đặt chuẩn BCrypt của **`Password@123`** (khớp ghi chú trong `V2__seed_dongthap.sql`) hoặc **`123456`** cho dễ gõ khi test Swagger. Nếu bạn muốn đổi sang `123456`, chỉ cần nhắn kèm lúc duyệt kế hoạch.

---

## 2. Cập nhật hạ tầng Docker & Flyway Migration

### 2.1. Bổ sung Redis vào hạ tầng local
- Cập nhật `infra/docker-compose.yml`: thêm service **`redis`** (`image: redis:7-alpine`, `container_name: rice-redis`, cổng `6379:6379`, command `redis-server --appendonly yes --maxmemory 128mb --maxmemory-policy allkeys-lru`, healthcheck `redis-cli ping`, volume `redis_data`).
- Cập nhật `infra/.env` và `infra/.env.example`: thêm `REDIS_PORT=6379`.
- Đồng bộ ghi chú có thêm `Redis` vào `MASTER_TIMELINE_KE_HOACH.md` (phần Công nghệ chốt cứng).

### 2.2. Quản lý Migration với Flyway
- Chép `V1__init_schema.sql` và `V2__seed_dongthap.sql` vào `backend-springboot/src/main/resources/db/migration/`.
- Cấu hình Spring Boot Flyway: `baseline-on-migrate: true`, `baseline-version: 2` (tương thích hoàn hảo với DB đã chạy V1/V2 qua Docker initdb).
- Tạo **`V3__sync_demo_bcrypt_passwords.sql`**: cập nhật `password_hash` chuẩn BCrypt thật cho 5 tài khoản demo (`0900000001`, `0901000001`, `0901000002`, `0911111111`, `0922222222`) để đăng nhập được ngay trên Swagger UI.

---

## 3. Thiết kế kiến trúc mã nguồn `backend-springboot/`

Package gốc: `vn.dongthap.riceai` | Spring Boot `3.4.x` | Java `21` | Maven Wrapper (`mvnw.cmd`)

| Package | Thành phần chính | Trách nhiệm |
| :--- | :--- | :--- |
| `common/` | `ApiResponse<T>`, `PageResponse<T>`, `ErrorCode`, `BusinessException`, `GlobalExceptionHandler`, `SpatialUtils` | Chuẩn hóa vỏ JSON response & lỗi validation (`400`/`401`/`403`/`404`/`409`), chuyển đổi tọa độ `Point` SRID 4326 đúng trục `POINT(lat lng)` của MySQL 8.0 |
| `config/` | `SecurityConfig`, `RedisConfig`, `OpenApiConfig`, `CorsConfig` | Cấu hình Spring Security stateless JWT, Redis template, Swagger OpenAPI 3 (Bearer Auth), CORS cho React/Flutter |
| `security/` | `JwtService`, `RedisTokenService`, `JwtAuthenticationFilter`, `CustomUserDetails`, `SecurityUtils` | Ký/xác thực JWT (HS256, `jti`, `userId`, `role`, `cooperativeId`); lưu Refresh Token Rotation & Access Token Blacklist trên Redis |
| `auth/` | `AuthController`, `AuthService`, DTOs | Đăng ký `FARMER` (+ **Auto-claim** `fields.owner_phone`), Đăng nhập, Refresh Token Rotation, Đăng xuất (Blacklist), `/me` |
| `cooperative/` | `Cooperative`, `CooperativeRepository`, `CooperativeService`, `CooperativeController` | Danh mục HTX theo Tỉnh/Huyện/Xã (public GET cho chế độ chọn địa giới) & CRUD/đổi trạng thái (`SYSTEM_ADMIN`) |
| `user/` | `User`, `UserRepository`, `UserService`, `UserController` | Tạo `COOP_ADMIN` (`SYSTEM_ADMIN`), danh sách hộ nông dân cô lập theo HTX (`COOP_ADMIN`), khóa/mở tài khoản (kèm thu hồi token Redis) |
| `field/` | `Field`, `FieldCrop`, Repositories, `FieldService`, `FieldCropService`, Controllers | CRUD thửa ruộng hỗ trợ đủ **3 chế độ tạo** (`COOP_CREATED`, `ONE_TAP_GPS`, `ADMIN_BOUNDARY`), kiểm soát chặt **cô lập đa HTX**, CRUD mùa vụ + tính **NSS** tự động |
| `protocol/` | `DiseaseClass`, `TreatmentProtocol`, `ProtocolAuditLog`, Repositories, `ProtocolService`, `ProtocolController` | Tra cứu 7 lớp bệnh & phác đồ "4 đúng"; CRUD phác đồ chỉ cho `SYSTEM_ADMIN` kèm ghi vết bắt buộc vào `protocol_audit_logs` trong cùng `@Transactional` |

---

## 4. Danh sách API chính của Chặng 1A

### Auth (`/api/v1/auth`)
- `POST /api/v1/auth/register` — Nông dân đăng ký (`phone`, `password`, `fullName`, `email?`) → tự động gắn `farmer_id` cho mọi thửa ruộng đang chờ (`owner_phone = phone AND farmer_id IS NULL`) và trả về `autoClaimedFieldsCount`.
- `POST /api/v1/auth/login` — Đăng nhập SĐT + Mật khẩu → trả `accessToken` (30 phút), `refreshToken` (7 ngày), thông tin user.
- `POST /api/v1/auth/refresh` — Xoay vòng Refresh Token trên Redis (dùng lại token cũ đã xoay sẽ bị thu hồi toàn bộ phiên của user).
- `POST /api/v1/auth/logout` — Đưa `jti` của Access Token vào Redis Blacklist theo TTL còn lại & xóa Refresh Token.
- `GET /api/v1/auth/me` — Hồ sơ người dùng đang đăng nhập.

### Hợp tác xã & Người dùng (`/api/v1/cooperatives`, `/api/v1/users`)
- `GET /api/v1/cooperatives` *(lọc `district`, `commune`, `status`)* & `GET /api/v1/cooperatives/{id}`
- `POST /api/v1/cooperatives`, `PUT /api/v1/cooperatives/{id}`, `PATCH /api/v1/cooperatives/{id}/status` *(`SYSTEM_ADMIN`)*
- `POST /api/v1/users/coop-admins` *(`SYSTEM_ADMIN` tạo quản trị viên HTX)*
- `GET /api/v1/users` *(`SYSTEM_ADMIN`: toàn tỉnh; `COOP_ADMIN`: chỉ hộ nông dân có ruộng trong HTX mình)*
- `PATCH /api/v1/users/{id}/status` *(`SYSTEM_ADMIN` khóa/mở tài khoản + thu hồi phiên Redis)*

### Thửa ruộng & Mùa vụ (`/api/v1/fields`)
- `GET /api/v1/fields` — Tự động lọc theo quyền: `FARMER` (chỉ ruộng của mình, lọc được theo `cooperativeId`), `COOP_ADMIN` (cứng theo `cooperativeId` trong JWT), `SYSTEM_ADMIN` (toàn tỉnh).
- `GET /api/v1/fields/{id}`, `PUT /api/v1/fields/{id}`, `DELETE /api/v1/fields/{id}` — Kiểm tra quyền sở hữu / cô lập HTX (`403` nếu trái phép).
- `POST /api/v1/fields` — Hỗ trợ trọn vẹn 3 chế độ low-tech:
  1. `COOP_CREATED` (`COOP_ADMIN`): nhập `ownerPhone` → tự liên kết nếu nông dân đã có tài khoản, ngược lại để `farmer_id = NULL` chờ Auto-claim.
  2. `ONE_TAP_GPS` (`FARMER`): bấm 1 chạm gửi GPS (`latitude`, `longitude`) + `cooperativeId` (nếu chưa chọn HTX, tự gợi ý HTX gần nhất theo `ST_Distance_Sphere`).
  3. `ADMIN_BOUNDARY` (`FARMER`): chọn địa giới `Tỉnh -> Huyện -> Xã -> HTX` (`cooperativeId`), tự dùng tọa độ tâm HTX khi không gửi GPS.
- `GET /api/v1/fields/{fieldId}/crops`, `POST /api/v1/fields/{fieldId}/crops`, `PATCH /api/v1/fields/{fieldId}/crops/{cropId}/harvest` — Quản lý mùa vụ, tính tự động `nssDays`, đảm bảo tối đa 1 vụ `ACTIVE` trên mỗi thửa.

### Bệnh hại, Phác đồ "4 đúng" & Audit Log (`/api/v1/diseases`, `/api/v1/protocols`)
- `GET /api/v1/diseases` — Danh sách 7 lớp bệnh trọng điểm tỉnh Đồng Tháp.
- `GET /api/v1/protocols` *(lọc `diseaseClassId`, `severityLevel`, `isActive`)* & `GET /api/v1/protocols/{id}`
- `POST /api/v1/protocols`, `PUT /api/v1/protocols/{id}`, `PATCH /api/v1/protocols/{id}/deactivate` *(`SYSTEM_ADMIN` only, bắt buộc `changeReason`, tự tăng `version` + ghi `protocol_audit_logs`)*
- `GET /api/v1/protocols/{id}/audit-logs` *(`SYSTEM_ADMIN`, `COOP_ADMIN`)*

---

## 5. Thứ tự triển khai & Kiểm thử nghiệm thu (Gate 1A)

1. **Bước 1 — Hạ tầng Redis & Bootstrap Maven Project:** Thêm `redis:7-alpine` vào Docker Compose, khởi tạo `backend-springboot/` với `mvnw.cmd`, `pom.xml`, `application.yml`, Flyway `V1`–`V3`.
2. **Bước 2 — Core Common, Security JWT & Redis Token Service:** Cài đặt `ApiResponse`, `GlobalExceptionHandler`, `SpatialUtils`, `JwtService`, `RedisTokenService`, `SecurityConfig`, `OpenApiConfig`, `AuthController/Service` (gồm Auto-claim).
3. **Bước 3 — Module Hợp tác xã, Người dùng, Thửa ruộng (3 luồng) & Mùa vụ (`field_crops`):** Triển khai đầy đủ Entities (JTS `Point` SRID 4326), Repositories, Services với quy tắc cô lập đa HTX nghiêm ngặt và Controllers.
4. **Bước 4 — Module Phác đồ "4 đúng" & Audit Log bắt buộc:** Triển khai `DiseaseClass`, `TreatmentProtocol`, `ProtocolAuditLog` với transactional audit logging.
5. **Bước 5 — Bộ JUnit 5 Tests & Kiểm chứng chạy thật:**
   - Viết 4 nhóm test JUnit 5 (`AuthAndRedisTokenTest`, `MultiCoopTenantIsolationTest`, `FieldCreationModesAndCropNssTest`, `ProtocolAuditLogTest`).
   - Chạy `docker compose up -d` (4 container healthy: `mysql`, `rabbitmq`, `minio`, `redis`).
   - Chạy `./mvnw.cmd test` — yêu cầu **PASS 100%**.
   - Khởi chạy `./mvnw.cmd spring-boot:run`, kiểm tra live:
     - `GET http://localhost:8080/actuator/health` → `UP`
     - `GET http://localhost:8080/swagger-ui/index.html` → `200 OK`
     - Smoke test API thật: Login `SYSTEM_ADMIN`/`COOP_ADMIN`/`FARMER`, Register `0933333333` xác nhận **auto-claim** `FLD-LV-003`, test `COOP_ADMIN` Lai Vung gọi sang `FLD-VT-001` bị `403`, test Logout đưa token vào Redis Blacklist (`401`), test sửa phác đồ tạo bản ghi mới trong `protocol_audit_logs`, và kiểm tra `ST_Distance_Sphere` trên điểm GPS mới lưu từ JPA không bị ngược trục lat/lng.
   - Đánh dấu `[x]` 5 đầu việc Chặng 1A trong `MASTER_TIMELINE_KE_HOACH.md` và commit sạch cục bộ (chưa `git push` nếu chưa được yêu cầu).

---

## 6. Lưu ý kỹ thuật cần kiểm soát chặt
- **MySQL 8.0 Spatial + Hibernate Spatial:** MySQL 8.0 lưu `SRID 4326` theo thứ tự trục `POINT(lat lng)`, trong khi JTS mặc định tọa độ `(x, y)` dễ bị lệch nếu không cấu hình chuẩn `hibernate-spatial` và kiểm chứng trực tiếp bằng `ST_Distance_Sphere` sau khi `fieldRepository.save(...)`.
- **Lombok + MapStruct với Java 21:** Khai báo đúng thứ tự `lombok` → `lombok-mapstruct-binding` → `mapstruct-processor` trong `maven-compiler-plugin` để tránh lỗi compile.
- **Không lộ bí mật:** Giữ `infra/.env` trong `.gitignore`; `application.yml` đọc biến môi trường có giá trị mặc định cho local dev.
