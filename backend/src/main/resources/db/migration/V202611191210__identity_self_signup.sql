-- 002 U2: tự đăng ký và xác thực email (data-model.md, module identity)

ALTER TABLE user_account
  DROP CONSTRAINT user_account_status_check,
  ADD CONSTRAINT user_account_status_check CHECK (status IN (
    'AWAITING_GUARDIAN_CONSENT', 'INVITED', 'ACTIVE', 'INACTIVE', 'PENDING_EMAIL_VERIFICATION'));

-- tài khoản cũ đều do giáo vụ tạo
ALTER TABLE user_account
  ADD COLUMN signup_source VARCHAR(10) NOT NULL DEFAULT 'ADMIN'
    CONSTRAINT user_account_signup_source_check CHECK (signup_source IN ('ADMIN', 'SELF'));

-- giáo vụ lọc học viên theo nguồn và trạng thái (FR-S06)
CREATE INDEX user_account_role_source_status_idx ON user_account (role, signup_source, status);

ALTER TABLE auth_token
  DROP CONSTRAINT auth_token_type_check,
  ADD CONSTRAINT auth_token_type_check CHECK (type IN (
    'INVITE', 'PASSWORD_RESET', 'REFRESH', 'EMAIL_VERIFY'));
