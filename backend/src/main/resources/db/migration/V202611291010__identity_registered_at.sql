-- 002 T251 (FR-S04): mốc tự đăng ký để tính tuổi dưới 16 theo lúc đăng ký, không theo lúc xác thực.
-- Tài khoản tự đăng ký đã có lấy created_at làm mốc; tài khoản do giáo vụ tạo để NULL.
ALTER TABLE user_account ADD COLUMN registered_at TIMESTAMPTZ;

UPDATE user_account SET registered_at = created_at WHERE signup_source = 'SELF';
