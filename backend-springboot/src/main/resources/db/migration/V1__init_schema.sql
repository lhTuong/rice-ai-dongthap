-- =====================================================================
-- V1__init_schema.sql
-- Rice AI Dong Thap — MySQL 8.0 Spatial Schema
-- Compatible with both Docker initdb and Spring Boot Flyway Migration
-- Note: MySQL 8.0 SRID 4326 WKT uses POINT(latitude longitude) order.
-- =====================================================================

SET NAMES utf8mb4;
SET time_zone = '+07:00';

-- 1. Cooperatives (Hợp tác xã nông nghiệp tại tỉnh Đồng Tháp)
CREATE TABLE cooperatives (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    code            VARCHAR(40)     NOT NULL,
    name            VARCHAR(180)    NOT NULL,
    province        VARCHAR(100)    NOT NULL DEFAULT 'Đồng Tháp',
    district        VARCHAR(100)    NOT NULL,
    commune         VARCHAR(100)    NOT NULL,
    center_lat      DECIMAL(10,7)   NOT NULL,
    center_lng      DECIMAL(10,7)   NOT NULL,
    center_location POINT           NOT NULL SRID 4326,
    status          ENUM('ACTIVE', 'INACTIVE') NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cooperatives_code (code),
    SPATIAL INDEX idx_coop_center (center_location)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2. Users (Đăng nhập bằng SĐT + Mật khẩu; email là tùy chọn)
-- Lưu ý: cooperative_id chỉ gán cho COOP_ADMIN; FARMER có thể sở hữu ruộng ở nhiều HTX.
CREATE TABLE users (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    phone           VARCHAR(20)     NOT NULL,
    password_hash   VARCHAR(255)    NOT NULL,
    full_name       VARCHAR(150)    NOT NULL,
    email           VARCHAR(150)    NULL,
    role            ENUM('FARMER', 'COOP_ADMIN', 'SYSTEM_ADMIN') NOT NULL,
    cooperative_id  BIGINT          NULL,
    fcm_token       VARCHAR(255)    NULL,
    is_active       TINYINT(1)      NOT NULL DEFAULT 1,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_phone (phone),
    UNIQUE KEY uk_users_email (email),
    INDEX idx_users_role_coop (role, cooperative_id),
    CONSTRAINT fk_users_coop FOREIGN KEY (cooperative_id) REFERENCES cooperatives (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Fields (Thửa ruộng — gắn trực tiếp cooperative_id để cô lập dữ liệu đa HTX)
-- Hỗ trợ auto-claim: khi HTX tạo hộ với farmer_id = NULL + owner_phone,
-- lúc nông dân đăng ký đúng SĐT sẽ tự động gắn farmer_id.
CREATE TABLE fields (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    code            VARCHAR(40)     NOT NULL,
    name            VARCHAR(150)    NOT NULL,
    cooperative_id  BIGINT          NOT NULL,
    farmer_id       BIGINT          NULL,
    owner_phone     VARCHAR(20)     NOT NULL,
    area_ha         DECIMAL(8,3)    NULL,
    latitude        DECIMAL(10,7)   NOT NULL,
    longitude       DECIMAL(10,7)   NOT NULL,
    location        POINT           NOT NULL SRID 4326,
    creation_mode   ENUM('COOP_CREATED', 'ONE_TAP_GPS', 'ADMIN_BOUNDARY') NOT NULL,
    address_note    VARCHAR(255)    NULL,
    created_by      BIGINT          NULL,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_fields_code (code),
    SPATIAL INDEX idx_fields_location (location),
    INDEX idx_fields_coop (cooperative_id),
    INDEX idx_fields_owner_phone (owner_phone),
    INDEX idx_fields_farmer (farmer_id),
    CONSTRAINT fk_fields_coop FOREIGN KEY (cooperative_id) REFERENCES cooperatives (id),
    CONSTRAINT fk_fields_farmer FOREIGN KEY (farmer_id) REFERENCES users (id),
    CONSTRAINT fk_fields_creator FOREIGN KEY (created_by) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Field Crops (Từng mùa vụ của thửa ruộng — tính NSS & tách thống kê Đông Xuân / Hè Thu)
CREATE TABLE field_crops (
    id                      BIGINT          NOT NULL AUTO_INCREMENT,
    field_id                BIGINT          NOT NULL,
    season_code             VARCHAR(30)     NOT NULL,
    season_name             VARCHAR(100)    NOT NULL,
    rice_variety            VARCHAR(80)     NULL,
    sowing_date             DATE            NOT NULL,
    expected_harvest_date   DATE            NULL,
    actual_harvest_date     DATE            NULL,
    status                  ENUM('ACTIVE', 'HARVESTED') NOT NULL DEFAULT 'ACTIVE',
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_field_crops_field_status (field_id, status),
    INDEX idx_field_crops_season (season_code),
    CONSTRAINT fk_field_crops_field FOREIGN KEY (field_id) REFERENCES fields (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Disease Classes (7 lớp trọng điểm tỉnh Đồng Tháp)
CREATE TABLE disease_classes (
    id                      TINYINT         NOT NULL,
    code                    VARCHAR(50)     NOT NULL,
    name_vi                 VARCHAR(120)    NOT NULL,
    pathogen_type           ENUM('NONE', 'FUNGUS', 'BACTERIA', 'PEST') NOT NULL,
    supports_segmentation   TINYINT(1)      NOT NULL DEFAULT 0,
    description             TEXT            NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_disease_classes_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Treatment Protocols (Cơ sở tri thức phác đồ khuyến nông theo nguyên tắc "4 đúng")
CREATE TABLE treatment_protocols (
    id                      BIGINT          NOT NULL AUTO_INCREMENT,
    disease_class_id        TINYINT         NOT NULL,
    severity_level          ENUM('NONE', 'LIGHT', 'MEDIUM', 'HEAVY') NOT NULL,
    summary                 VARCHAR(300)    NOT NULL,
    recommended_actions     TEXT            NOT NULL,
    four_rights_guidance    TEXT            NOT NULL,
    disclaimer              TEXT            NOT NULL,
    reference_source        VARCHAR(255)    NULL,
    version                 INT             NOT NULL DEFAULT 1,
    is_active               TINYINT(1)      NOT NULL DEFAULT 1,
    updated_by              BIGINT          NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_protocol_disease_sev (disease_class_id, severity_level),
    CONSTRAINT fk_protocols_disease FOREIGN KEY (disease_class_id) REFERENCES disease_classes (id),
    CONSTRAINT fk_protocols_updated_by FOREIGN KEY (updated_by) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Protocol Audit Logs (Lưu vết bắt buộc mọi thay đổi phác đồ chuẩn)
CREATE TABLE protocol_audit_logs (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    protocol_id     BIGINT          NOT NULL,
    action          ENUM('CREATE', 'UPDATE', 'DEACTIVATE') NOT NULL,
    changed_by      BIGINT          NOT NULL,
    old_value_json  JSON            NULL,
    new_value_json  JSON            NOT NULL,
    change_reason   VARCHAR(500)    NOT NULL,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_audit_protocol_time (protocol_id, created_at),
    CONSTRAINT fk_audit_protocol FOREIGN KEY (protocol_id) REFERENCES treatment_protocols (id),
    CONSTRAINT fk_audit_user FOREIGN KEY (changed_by) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Diagnoses (Lượt chẩn đoán ảnh Online / Offline sync)
CREATE TABLE diagnoses (
    id                      BIGINT          NOT NULL AUTO_INCREMENT,
    job_id                  VARCHAR(36)     NOT NULL,
    field_id                BIGINT          NOT NULL,
    field_crop_id           BIGINT          NULL,
    cooperative_id          BIGINT          NOT NULL,
    submitted_by            BIGINT          NOT NULL,
    source_mode             ENUM('ONLINE', 'OFFLINE_SYNC') NOT NULL DEFAULT 'ONLINE',
    image_key               VARCHAR(255)    NOT NULL,
    gradcam_key             VARCHAR(255)    NULL,
    gatekeeper_passed       TINYINT(1)      NULL,
    predicted_class_id      TINYINT         NULL,
    raw_confidence          DECIMAL(5,4)    NULL,
    calibrated_confidence   DECIMAL(5,4)    NULL,
    lesion_percent          DECIMAL(5,2)    NULL,
    severity_level          ENUM('NONE', 'LIGHT', 'MEDIUM', 'HEAVY') NULL,
    alert_level             ENUM('GREEN', 'YELLOW', 'RED') NULL,
    protocol_id             BIGINT          NULL,
    status                  ENUM('PENDING', 'PROCESSING', 'COMPLETED', 'REJECTED_IMAGE', 'FAILED') NOT NULL DEFAULT 'PENDING',
    review_status           ENUM('NOT_REQUIRED', 'PENDING_REVIEW', 'CONFIRMED', 'CORRECTED') NOT NULL DEFAULT 'NOT_REQUIRED',
    reviewed_by             BIGINT          NULL,
    review_note             VARCHAR(500)    NULL,
    model_version           VARCHAR(64)     NULL,
    latency_ms              INT             NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_diagnoses_job_id (job_id),
    INDEX idx_diag_coop_created (cooperative_id, created_at),
    INDEX idx_diag_field (field_id),
    INDEX idx_diag_alert (alert_level, review_status),
    CONSTRAINT fk_diag_field FOREIGN KEY (field_id) REFERENCES fields (id),
    CONSTRAINT fk_diag_crop FOREIGN KEY (field_crop_id) REFERENCES field_crops (id),
    CONSTRAINT fk_diag_coop FOREIGN KEY (cooperative_id) REFERENCES cooperatives (id),
    CONSTRAINT fk_diag_submitter FOREIGN KEY (submitted_by) REFERENCES users (id),
    CONSTRAINT fk_diag_disease FOREIGN KEY (predicted_class_id) REFERENCES disease_classes (id),
    CONSTRAINT fk_diag_protocol FOREIGN KEY (protocol_id) REFERENCES treatment_protocols (id),
    CONSTRAINT fk_diag_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. Weather Logs (Dữ liệu khí tượng ngày từ Open-Meteo / NASA POWER)
CREATE TABLE weather_logs (
    id                  BIGINT          NOT NULL AUTO_INCREMENT,
    cooperative_id      BIGINT          NOT NULL,
    field_id            BIGINT          NULL,
    log_date            DATE            NOT NULL,
    temp_min_c          DECIMAL(5,2)    NULL,
    temp_max_c          DECIMAL(5,2)    NULL,
    temp_mean_c         DECIMAL(5,2)    NULL,
    humidity_mean_pct   DECIMAL(5,2)    NULL,
    dew_point_c         DECIMAL(5,2)    NULL,
    rainfall_mm         DECIMAL(6,2)    NULL,
    solar_radiation_mj  DECIMAL(6,2)    NULL,
    source              VARCHAR(50)     NOT NULL DEFAULT 'OPEN_METEO',
    created_at          TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_weather_coop_field_date (cooperative_id, field_id, log_date),
    CONSTRAINT fk_weather_coop FOREIGN KEY (cooperative_id) REFERENCES cooperatives (id),
    CONSTRAINT fk_weather_field FOREIGN KEY (field_id) REFERENCES fields (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. Outbreak Forecasts (Dự báo nguy cơ sớm 3-5 ngày cho từng thửa ruộng)
CREATE TABLE outbreak_forecasts (
    id                      BIGINT          NOT NULL AUTO_INCREMENT,
    field_id                BIGINT          NOT NULL,
    field_crop_id           BIGINT          NULL,
    cooperative_id          BIGINT          NOT NULL,
    disease_class_id        TINYINT         NOT NULL,
    forecast_date           DATE            NOT NULL,
    horizon_days            TINYINT         NOT NULL DEFAULT 5,
    nss_days                INT             NOT NULL,
    nearby_outbreaks_count  INT             NOT NULL DEFAULT 0,
    risk_score              DECIMAL(5,4)    NOT NULL,
    risk_level              ENUM('GREEN', 'YELLOW', 'RED') NOT NULL,
    advisory_text           TEXT            NULL,
    model_version           VARCHAR(64)     NULL,
    created_at              TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_forecast_coop_date (cooperative_id, forecast_date),
    INDEX idx_forecast_field_date (field_id, forecast_date),
    CONSTRAINT fk_forecast_field FOREIGN KEY (field_id) REFERENCES fields (id),
    CONSTRAINT fk_forecast_crop FOREIGN KEY (field_crop_id) REFERENCES field_crops (id),
    CONSTRAINT fk_forecast_coop FOREIGN KEY (cooperative_id) REFERENCES cooperatives (id),
    CONSTRAINT fk_forecast_disease FOREIGN KEY (disease_class_id) REFERENCES disease_classes (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 11. Seasonal Notifications (Thông báo lịch mùa vụ cô lập theo HTX)
CREATE TABLE seasonal_notifications (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    cooperative_id  BIGINT          NOT NULL,
    created_by      BIGINT          NOT NULL,
    category        ENUM('SOAKING_SEED', 'SOWING', 'WATER_CONTROL', 'HARVEST', 'PEST_ALERT', 'GENERAL') NOT NULL,
    title           VARCHAR(200)    NOT NULL,
    body            TEXT            NOT NULL,
    season_code     VARCHAR(30)     NULL,
    sent_at         TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    INDEX idx_notif_coop_sent (cooperative_id, sent_at),
    CONSTRAINT fk_notif_coop FOREIGN KEY (cooperative_id) REFERENCES cooperatives (id),
    CONSTRAINT fk_notif_creator FOREIGN KEY (created_by) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 12. Notification Receipts (Trạng thái giao & đã đọc theo từng hộ nông dân)
CREATE TABLE notification_receipts (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    notification_id BIGINT          NOT NULL,
    user_id         BIGINT          NOT NULL,
    delivery_status ENUM('PENDING', 'SENT', 'FAILED') NOT NULL DEFAULT 'SENT',
    is_read         TINYINT(1)      NOT NULL DEFAULT 0,
    read_at         TIMESTAMP       NULL,
    created_at      TIMESTAMP       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_notif_user (notification_id, user_id),
    INDEX idx_receipt_user_read (user_id, is_read),
    CONSTRAINT fk_receipt_notif FOREIGN KEY (notification_id) REFERENCES seasonal_notifications (id),
    CONSTRAINT fk_receipt_user FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
