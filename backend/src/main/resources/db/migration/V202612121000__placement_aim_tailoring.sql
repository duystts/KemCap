-- Điều chỉnh bài test đầu vào theo mục tiêu (Aim) của học viên:
-- 1) placement_aim_setting: gán bài test đầu vào riêng theo từng nhóm mục tiêu (tùy chọn; fallback về placement_setting).
-- 2) test_attempt: lưu thông tin aim học viên chọn trước khi làm bài + tập câu hỏi được lọc theo mức tự đánh giá (nếu có).

CREATE TABLE placement_aim_setting
(
  goal_type  VARCHAR(32) PRIMARY KEY
    CHECK (goal_type IN ('IELTS', 'TOEIC', 'COMMUNICATION', 'BUSINESS', 'KIDS', 'OTHER')),
  test_id    UUID        NOT NULL REFERENCES test (id),
  updated_by UUID,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX placement_aim_setting_test_idx ON placement_aim_setting (test_id);

ALTER TABLE test_attempt
  ADD COLUMN aim_goal_type         VARCHAR(32)
    CHECK (aim_goal_type IS NULL OR aim_goal_type IN ('IELTS', 'TOEIC', 'COMMUNICATION', 'BUSINESS', 'KIDS', 'OTHER')),
  ADD COLUMN aim_target_cefr       VARCHAR(16)
    CHECK (aim_target_cefr IS NULL OR aim_target_cefr IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
  ADD COLUMN aim_target_label      VARCHAR(200),
  ADD COLUMN aim_self_level        VARCHAR(32)
    CHECK (aim_self_level IS NULL OR aim_self_level IN ('BEGINNER', 'ELEMENTARY', 'INTERMEDIATE', 'UPPER_INTERMEDIATE', 'ADVANCED')),
  ADD COLUMN aim_weekly_hours      INT
    CHECK (aim_weekly_hours IS NULL OR aim_weekly_hours BETWEEN 1 AND 30),
  ADD COLUMN selected_question_ids UUID[];
