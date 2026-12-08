-- 002 U7 (FR-S21–S24, data-model "catalog"): gói mở bán, ghi danh tự đăng ký, yêu cầu tư vấn.

-- FR-S24: gói mới mặc định không mở bán cho tự đăng ký
ALTER TABLE package ADD COLUMN open_for_self_enrollment BOOLEAN NOT NULL DEFAULT false;

-- FR-S22/S23: ghi danh tự đăng ký có thể chưa có giáo viên (học viên chưa có giáo viên phụ trách)
ALTER TABLE enrollment ALTER COLUMN teacher_id DROP NOT NULL;
ALTER TABLE enrollment
  ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'ADMIN'
    CONSTRAINT enrollment_source_chk CHECK (source IN ('ADMIN', 'SELF'));
-- chỉ ghi danh chờ thanh toán, hoặc đã hủy (tự hủy khi chưa phân công), mới được trống giáo viên;
-- kích hoạt khi chưa có giáo viên bị chặn ở ứng dụng (ENROLLMENT_TEACHER_REQUIRED) và ở đây
ALTER TABLE enrollment
  ADD CONSTRAINT enrollment_teacher_required_chk
    CHECK (status IN ('PENDING_PAYMENT', 'CANCELLED') OR teacher_id IS NOT NULL);
-- tối đa một ghi danh tự đăng ký đang chờ thanh toán cho mỗi học viên
CREATE UNIQUE INDEX enrollment_self_pending_uq ON enrollment (student_id)
  WHERE source = 'SELF' AND status = 'PENDING_PAYMENT';
CREATE INDEX enrollment_source_idx ON enrollment (source, status);

-- FR-S21: yêu cầu tư vấn; "đang mở" = NEW hoặc CONTACTED (spec M-12)
CREATE TABLE consultation_request
(
  id             UUID          NOT NULL PRIMARY KEY,
  student_id     UUID          NOT NULL,
  phone          VARCHAR(20),
  preferred_time VARCHAR(200),
  note           VARCHAR(1000),
  status         VARCHAR(12)   NOT NULL CHECK (status IN ('NEW', 'CONTACTED', 'CLOSED')),
  handled_by     UUID,
  handled_at     TIMESTAMPTZ,
  handler_note   VARCHAR(1000),
  created_at     TIMESTAMPTZ   NOT NULL,
  updated_at     TIMESTAMPTZ   NOT NULL
);
CREATE UNIQUE INDEX consultation_open_uq ON consultation_request (student_id)
  WHERE status IN ('NEW', 'CONTACTED');
CREATE INDEX consultation_status_idx ON consultation_request (status, created_at);
CREATE INDEX consultation_student_idx ON consultation_request (student_id, created_at);
