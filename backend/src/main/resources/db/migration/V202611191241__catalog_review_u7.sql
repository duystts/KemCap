-- 002 U7, sửa theo review (review-U7.md F7, F10).

-- F7: ghi chú xử lý yêu cầu tư vấn được nối thêm (mỗi lần xử lý một dòng có mốc thời gian, tối đa
-- hai lần xử lý mỗi yêu cầu, mỗi lần ≤ 1000 ký tự) nên VARCHAR(1000) không đủ.
ALTER TABLE consultation_request ALTER COLUMN handler_note TYPE TEXT;

-- F10: DB demo đã seed trước U7 được mở bán bù hai gói seed đúng một lần (Flyway là dấu đã chạy),
-- thay cho việc seed mở lại mỗi lần khởi động. Chỉ khi chưa có gói nào mở bán, không ghi đè lựa
-- chọn của giáo vụ; DB không có gói seed (production, test) không đổi gì.
UPDATE package
SET open_for_self_enrollment = true
WHERE name IN ('IELTS 24 buổi × 60 phút, 90 ngày', 'Giao tiếp 12 buổi × 45 phút, 90 ngày')
  AND NOT EXISTS (SELECT 1 FROM package WHERE open_for_self_enrollment);
