-- Module learning: lần giao bài kiểm tra trong dạy học (002 U8, FR-S25, FR-S26; data-model.md
-- test_assignment). Lượt làm của lần giao nằm ở test_attempt (source = 'ASSIGNMENT', assignment_id),
-- tối đa một lượt mỗi lần giao (test_attempt_assignment_uidx của V202611191230).

CREATE TABLE test_assignment
(
  id             UUID        NOT NULL PRIMARY KEY,
  test_id        UUID        NOT NULL REFERENCES test (id),
  -- phiên bản hiện hành lúc giao: gỡ xuất bản hay xuất bản bản mới sau đó không đổi đề của lần giao
  version_id     UUID        NOT NULL REFERENCES test_version (id),
  student_id     UUID        NOT NULL,
  assigned_by    UUID        NOT NULL,
  due_at         TIMESTAMPTZ,
  -- chỉ bài mục đích TEACHING mới được cho xem đáp án (M-2, kiểm ở ứng dụng: REVEAL_NOT_ALLOWED)
  reveal_answers BOOLEAN     NOT NULL DEFAULT false,
  cancelled_at   TIMESTAMPTZ,
  created_at     TIMESTAMPTZ NOT NULL,
  updated_at     TIMESTAMPTZ NOT NULL,
  version        BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX test_assignment_student_idx ON test_assignment (student_id, cancelled_at);
CREATE INDEX test_assignment_assigned_by_idx ON test_assignment (assigned_by);

-- V202611191230 để sẵn cột assignment_id chưa có FK (bảng này tạo sau)
ALTER TABLE test_attempt
  ADD CONSTRAINT test_attempt_assignment_fk
    FOREIGN KEY (assignment_id) REFERENCES test_assignment (id);
