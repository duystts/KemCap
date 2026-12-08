-- Module learning: bản nháp lộ trình sinh theo luật từ kết quả test đầu vào (003 data-model.md,
-- research R-01, R-02). Không sửa V6: chỉ ALTER bảng learning_path.
--
-- DRAFT: tối đa một mỗi học viên (unique partial index, không deferrable — thay nháp = xóa + flush
-- rồi tạo mới). Nháp tự sinh không có người thao tác → created_by NULL.

-- tên do Postgres tự đặt cho CHECK cột status ở V6
ALTER TABLE learning_path
  DROP CONSTRAINT learning_path_status_check;
ALTER TABLE learning_path
  ADD CONSTRAINT learning_path_status_check CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED'));

ALTER TABLE learning_path
  ALTER COLUMN created_by DROP NOT NULL;

ALTER TABLE learning_path
  ADD COLUMN source              VARCHAR(20) NOT NULL DEFAULT 'TEACHER'
    CHECK (source IN ('TEACHER', 'PLACEMENT')),
  -- không FK: lượt làm có thể bị ẩn danh hóa; nháp giữ id để chống sinh trùng (NFR-REL-01)
  ADD COLUMN source_attempt_id   UUID,
  -- so lượt mới/cũ khi lượt cũ hoàn tất muộn (OQ-9)
  ADD COLUMN source_submitted_at TIMESTAMPTZ,
  -- bản chụp chẩn đoán lúc sinh; không chứa câu hỏi/đáp án/câu trả lời (FR-P11)
  ADD COLUMN diagnosis_snapshot  JSONB,
  ADD COLUMN approved_by         UUID,
  ADD COLUMN approved_at         TIMESTAMPTZ,
  ADD COLUMN archived_at         TIMESTAMPTZ;

ALTER TABLE learning_path
  ADD CONSTRAINT learning_path_placement_source_check
    CHECK (source <> 'PLACEMENT' OR (source_attempt_id IS NOT NULL AND diagnosis_snapshot IS NOT NULL));

-- tối đa một bản nháp mỗi học viên (FR-P02); giữ learning_path_one_active_uq của V6
CREATE UNIQUE INDEX learning_path_one_draft_uq ON learning_path (student_id) WHERE status = 'DRAFT';
