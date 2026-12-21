-- =====================================================================
-- V2__seed_dongthap.sql
-- Dữ liệu mẫu khởi tạo phục vụ phát triển & kiểm thử đa Hợp tác xã
-- Mật khẩu demo (đã hash BCrypt placeholder, GĐ 1 sẽ đồng bộ lại PasswordEncoder): Password@123
-- =====================================================================

SET NAMES utf8mb4;
SET time_zone = '+07:00';

-- 1. Hai Hợp tác xã mẫu tại tỉnh Đồng Tháp (SRID 4326: POINT(lat lng))
INSERT INTO cooperatives (id, code, name, province, district, commune, center_lat, center_lng, center_location, status) VALUES
(1, 'HTX-LAIVUNG', 'Hợp tác xã Nông nghiệp Lai Vung', 'Đồng Tháp', 'Huyện Lai Vung', 'Xã Tân Thành', 10.2905000, 105.6298000, ST_GeomFromText('POINT(10.2905 105.6298)', 4326), 'ACTIVE'),
(2, 'HTX-VINHTHANH', 'Hợp tác xã Nông nghiệp Vĩnh Thạnh', 'Đồng Tháp', 'Huyện Lấp Vò', 'Xã Vĩnh Thạnh', 10.2380000, 105.6620000, ST_GeomFromText('POINT(10.2380 105.6620)', 4326), 'ACTIVE');

-- 2. Tài khoản mẫu: 1 SYSTEM_ADMIN, 2 COOP_ADMIN, 2 FARMER
-- Demo password hash cho "Password@123" (sẽ được Spring Security BCrypt verify ở GĐ 1)
INSERT INTO users (id, phone, password_hash, full_name, email, role, cooperative_id, is_active) VALUES
(1, '0900000001', '$2a$10$7EqJtq98hPqEX7fNZaFWoOHi6p/5dQ4n9bL1x0v8f3zG2y6w0Z1K6', 'Chi cục Trồng trọt & BVTV tỉnh Đồng Tháp', 'bvtv.dongthap@example.vn', 'SYSTEM_ADMIN', NULL, 1),
(2, '0901000001', '$2a$10$7EqJtq98hPqEX7fNZaFWoOHi6p/5dQ4n9bL1x0v8f3zG2y6w0Z1K6', 'Nguyễn Văn Bình (QT HTX Lai Vung)', NULL, 'COOP_ADMIN', 1, 1),
(3, '0901000002', '$2a$10$7EqJtq98hPqEX7fNZaFWoOHi6p/5dQ4n9bL1x0v8f3zG2y6w0Z1K6', 'Trần Thị Hoa (QT HTX Vĩnh Thạnh)', NULL, 'COOP_ADMIN', 2, 1),
(4, '0911111111', '$2a$10$7EqJtq98hPqEX7fNZaFWoOHi6p/5dQ4n9bL1x0v8f3zG2y6w0Z1K6', 'Lê Minh Tuấn (Hộ đa HTX)', NULL, 'FARMER', NULL, 1),
(5, '0922222222', '$2a$10$7EqJtq98hPqEX7fNZaFWoOHi6p/5dQ4n9bL1x0v8f3zG2y6w0Z1K6', 'Phạm Văn An', NULL, 'FARMER', NULL, 1);

-- 3. Thửa ruộng mẫu:
-- - Hộ 4 (0911111111) sở hữu ruộng ở CẢ HAI HTX (Lai Vung & Vĩnh Thạnh)
-- - Thửa số 4 do COOP_ADMIN tạo hộ cho SĐT 0933333333 (farmer_id = NULL) để test auto-claim
INSERT INTO fields (id, code, name, cooperative_id, farmer_id, owner_phone, area_ha, latitude, longitude, location, creation_mode, address_note, created_by) VALUES
(1, 'FLD-LV-001', 'Ruộng bờ kênh Đông (Lai Vung)', 1, 4, '0911111111', 1.250, 10.2921000, 105.6312000, ST_GeomFromText('POINT(10.2921 105.6312)', 4326), 'ONE_TAP_GPS', 'Ấp Tân Lộc, xã Tân Thành', 4),
(2, 'FLD-VT-001', 'Ruộng đồng trong (Vĩnh Thạnh)', 2, 4, '0911111111', 0.850, 10.2395000, 105.6641000, ST_GeomFromText('POINT(10.2395 105.6641)', 4326), 'COOP_CREATED', 'Khu đê bao số 3, xã Vĩnh Thạnh', 3),
(3, 'FLD-LV-002', 'Ruộng trước nhà', 1, 5, '0922222222', 0.600, 10.2889000, 105.6275000, ST_GeomFromText('POINT(10.2889 105.6275)', 4326), 'ADMIN_BOUNDARY', 'Gần trạm bơm số 2, Lai Vung', 5),
(4, 'FLD-LV-003', 'Ruộng hộ chờ nhận (Auto-claim)', 1, NULL, '0933333333', 1.100, 10.2940000, 105.6260000, ST_GeomFromText('POINT(10.2940 105.6260)', 4326), 'COOP_CREATED', 'HTX tạo hộ theo SĐT nông dân', 2);

-- 4. Mùa vụ Đông Xuân 2026-2027 (phục vụ tính Số ngày sau sạ - NSS)
INSERT INTO field_crops (id, field_id, season_code, season_name, rice_variety, sowing_date, expected_harvest_date, status) VALUES
(1, 1, 'DX_2026_2027', 'Vụ Đông Xuân 2026-2027', 'OM18', '2026-12-01', '2027-03-10', 'ACTIVE'),
(2, 2, 'DX_2026_2027', 'Vụ Đông Xuân 2026-2027', 'Đài Thơm 8', '2026-12-05', '2027-03-15', 'ACTIVE'),
(3, 3, 'DX_2026_2027', 'Vụ Đông Xuân 2026-2027', 'IR50404', '2026-11-28', '2027-03-05', 'ACTIVE'),
(4, 4, 'DX_2026_2027', 'Vụ Đông Xuân 2026-2027', 'OM18', '2026-12-08', '2027-03-18', 'ACTIVE');

-- 5. 7 lớp đối tượng trọng điểm tỉnh Đồng Tháp (khớp Unified Label Schema)
INSERT INTO disease_classes (id, code, name_vi, pathogen_type, supports_segmentation, description) VALUES
(0, 'Healthy', 'Lúa khỏe mạnh', 'NONE', 0, 'Lá lúa xanh tốt, không xuất hiện vết bệnh hoặc sâu hại rõ rệt.'),
(1, 'Blast', 'Bệnh đạo ôn', 'FUNGUS', 1, 'Do nấm Magnaporthe oryzae gây ra; vết bệnh hình mắt én trên lá, bùng phát mạnh khi trời mát ẩm và sương đêm kéo dài.'),
(2, 'Bacterial_Leaf_Blight', 'Bệnh bạc lá (cháy bìa lá)', 'BACTERIA', 1, 'Do vi khuẩn Xanthomonas oryzae gây ra; mép lá vàng khô lượn sóng lan dần từ chóp xuống.'),
(3, 'Brown_Spot', 'Bệnh đốm nâu', 'FUNGUS', 1, 'Do nấm Bipolaris oryzae gây ra; các đốm tròn màu nâu có quầng vàng nhỏ, thường gặp khi đất thiếu dinh dưỡng.'),
(4, 'Sheath_Blight', 'Bệnh khô vằn (đốm vằn)', 'FUNGUS', 1, 'Do nấm Rhizoctonia solani gây ra; vết vằn da hổ trên bẹ và lá lúa sát gốc, phát triển mạnh khi ruộng sạ dày ẩm thấp.'),
(5, 'Brown_Planthopper', 'Rầy nâu', 'PEST', 0, 'Côn trùng chích hút nhựa ở gốc lúa, có thể gây cháy rầy thành chòm và truyền bệnh virus vàng lùn - lùn xoắn lá.'),
(6, 'Leaf_Folder', 'Sâu cuốn lá nhỏ', 'PEST', 0, 'Sâu non nhả tơ cuốn dọc lá lúa tạo ống và gặm chất xanh làm giảm khả năng quang hợp.');

-- 6. Phác đồ khuyến nông tham khảo theo nguyên tắc "4 đúng" (dữ liệu mẫu ban đầu)
INSERT INTO treatment_protocols (id, disease_class_id, severity_level, summary, recommended_actions, four_rights_guidance, disclaimer, reference_source, version, is_active, updated_by) VALUES
(1, 0, 'NONE', 'Lúa phát triển bình thường, tiếp tục chăm sóc định kỳ.', 'Duy trì mực nước hợp lý, bón phân cân đối N-P-K theo từng giai đoạn sinh trưởng và thăm đồng định kỳ 2-3 ngày/lần.', 'Không phun thuốc bảo vệ thực vật khi chưa có sâu bệnh vượt ngưỡng phòng trừ.', 'Thông tin chỉ mang tính tham khảo kỹ thuật, không thay thế khuyến cáo trực tiếp của cán bộ BVTV địa phương.', 'Tài liệu khuyến nông tỉnh Đồng Tháp (mẫu V1)', 1, 1, 1),
(2, 1, 'MEDIUM', 'Cần kiểm tra kỹ cổ lá và kiểm soát phân đạm.', 'Ngưng bón phân đạm ngay khi phát hiện vết mắt én; giữ mực nước ổn định 3-5 cm trên ruộng; tham khảo ý kiến cán bộ kỹ thuật HTX về biện pháp phòng trừ nấm đạo ôn.', 'Áp dụng nguyên tắc 4 đúng: Đúng thuốc (hoạt chất đặc trị đạo ôn được phép lưu hành), Đúng liều lượng theo nhãn nhà sản xuất, Đúng lúc (sáng sớm hoặc chiều mát khi trời đứng gió), Đúng cách (phun sương đều tán lá).', 'Hệ thống không kê đơn hoặc bán thuốc BVTV. Vui lòng kiểm tra bao bì và hỏi cán bộ khuyến nông trước khi phun.', 'Tài liệu khuyến nông tỉnh Đồng Tháp (mẫu V1)', 1, 1, 1),
(3, 2, 'MEDIUM', 'Hạn chế lây lan vi khuẩn qua nước và bón dư đạm.', 'Không để nước ruộng nhiễm bệnh tràn sang ruộng khỏe; ngưng bón đạm và phân bón lá; ưu tiên thoát bớt nước và giữ ruộng thông thoáng.', 'Nếu mật độ vượt ngưỡng, áp dụng nguyên tắc 4 đúng với chế phẩm trừ vi khuẩn được cấp phép, tuân thủ đúng liều và thời gian cách ly.', 'Hệ thống không kê đơn hoặc bán thuốc BVTV. Vui lòng tham vấn cán bộ BVTV địa phương.', 'Tài liệu khuyến nông tỉnh Đồng Tháp (mẫu V1)', 1, 1, 1),
(4, 3, 'LIGHT', 'Cải thiện dinh dưỡng nền đất và theo dõi diễn biến.', 'Kiểm tra pH đất, bổ sung cân đối phân Kali và trung vi lượng; điều tiết nước hợp lý để bộ rễ phát triển khỏe.', 'Ở mức nhẹ chưa cần phun hóa chất đại trà; nếu cần can thiệp, tuân thủ đúng nguyên tắc 4 đúng.', 'Thông tin chỉ mang tính tham khảo, không thay thế chẩn đoán trực tiếp ngoài đồng.', 'Tài liệu khuyến nông tỉnh Đồng Tháp (mẫu V1)', 1, 1, 1),
(5, 4, 'MEDIUM', 'Giảm ẩm độ tầng gốc và theo dõi vết vằn lan lên lá đòng.', 'Rút nước xen kẽ giúp thoáng gốc lúa, tránh bón thừa đạm ở giai đoạn đẻ nhánh tối đa và làm đòng; vạch bụi kiểm tra mật độ.', 'Tuân thủ nguyên tắc 4 đúng, hướng vòi phun vào phần bẹ lúa sát gốc theo hướng dẫn trên bao bì sản phẩm được phép lưu hành.', 'Hệ thống không kê đơn hoặc bán thuốc BVTV. Vui lòng tham vấn cán bộ khuyến nông.', 'Tài liệu khuyến nông tỉnh Đồng Tháp (mẫu V1)', 1, 1, 1),
(6, 5, 'MEDIUM', 'Rà soát mật độ rầy ở gốc lúa và giữ thiên địch.', 'Vạch gốc lúa kiểm tra số con/dảnh và ghi nhận tuổi rầy; bảo vệ thiên địch tự nhiên; tránh phun thuốc phổ rộng gây bùng phát rầy thứ phát.', 'Khi mật độ vượt ngưỡng phòng trừ của ngành BVTV, xử lý theo nguyên tắc 4 đúng và rẽ lối phun trực tiếp xuống gốc lúa.', 'Thông tin chỉ mang tính tham khảo. Nên báo ngay HTX khi thấy rầy cám nở rộ.', 'Tài liệu khuyến nông tỉnh Đồng Tháp (mẫu V1)', 1, 1, 1),
(7, 6, 'LIGHT', 'Theo dõi sâu non cuốn lá ở giai đoạn đẻ nhánh.', 'Chưa cần phun thuốc nếu tỷ lệ lá bị hại thấp ở giai đoạn đầu (cây lúa còn khả năng bù trừ lá mới); kiểm tra trứng sâu và bướm rộ.', 'Áp dụng quản lý dịch hại tổng hợp (IPM) và chỉ xử lý theo nguyên tắc 4 đúng khi vượt ngưỡng phòng trừ.', 'Thông tin chỉ mang tính tham khảo, không thay thế hướng dẫn trực tiếp của cán bộ BVTV.', 'Tài liệu khuyến nông tỉnh Đồng Tháp (mẫu V1)', 1, 1, 1);

-- 7. Ghi nhận Audit Log khởi tạo cho phác đồ
INSERT INTO protocol_audit_logs (protocol_id, action, changed_by, old_value_json, new_value_json, change_reason) VALUES
(1, 'CREATE', 1, NULL, JSON_OBJECT('disease_class_id', 0, 'severity_level', 'NONE', 'version', 1), 'Khởi tạo cơ sở tri thức phác đồ mẫu V1'),
(2, 'CREATE', 1, NULL, JSON_OBJECT('disease_class_id', 1, 'severity_level', 'MEDIUM', 'version', 1), 'Khởi tạo cơ sở tri thức phác đồ mẫu V1'),
(3, 'CREATE', 1, NULL, JSON_OBJECT('disease_class_id', 2, 'severity_level', 'MEDIUM', 'version', 1), 'Khởi tạo cơ sở tri thức phác đồ mẫu V1');
