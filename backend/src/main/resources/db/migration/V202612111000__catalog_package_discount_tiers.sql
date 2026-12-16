-- Bậc chiết khấu khi đăng ký nhiều tháng trên gói học
CREATE TABLE package_discount_tier
(
  package_id       UUID NOT NULL REFERENCES package (id) ON DELETE CASCADE,
  months           INT  NOT NULL CHECK (months >= 2 AND months <= 24),
  discount_percent INT  NOT NULL CHECK (discount_percent >= 1 AND discount_percent <= 90),
  PRIMARY KEY (package_id, months)
);

ALTER TABLE enrollment
  ADD COLUMN duration_months INT NOT NULL DEFAULT 1 CHECK (duration_months >= 1);
