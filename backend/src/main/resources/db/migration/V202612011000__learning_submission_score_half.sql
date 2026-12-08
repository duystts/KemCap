-- BUG-TCH-001: điểm bài tập (submission.score) cho phép lẻ 0,5 trong khoảng 0–10.
-- Điểm nguyên cũ chuyển nguyên giá trị (8 → 8.0); không đụng điểm bài kiểm tra hay phiếu đánh giá.
ALTER TABLE submission
  DROP CONSTRAINT submission_score_check;

ALTER TABLE submission
  ALTER COLUMN score TYPE NUMERIC(3, 1) USING score::NUMERIC(3, 1);

ALTER TABLE submission
  ADD CONSTRAINT submission_score_check
    CHECK (score BETWEEN 0 AND 10 AND score * 2 = TRUNC(score * 2));
