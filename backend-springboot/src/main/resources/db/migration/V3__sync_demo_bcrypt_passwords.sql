-- =====================================================================
-- V3__sync_demo_bcrypt_passwords.sql
-- Đồng bộ BCrypt (strength 10) thật cho 5 tài khoản demo (Password@123)
-- Đã xác minh trực tiếp bằng Spring Security BCryptPasswordEncoder
-- =====================================================================

UPDATE users
SET password_hash = '$2a$10$oY/r5L4jdmeCjxpQayTWQOYqHlUnWasYkeYgLf2HBFKPYU4inqfCy'
WHERE id IN (1, 2, 3, 4, 5)
  AND phone IN ('0900000001', '0901000001', '0901000002', '0911111111', '0922222222');
