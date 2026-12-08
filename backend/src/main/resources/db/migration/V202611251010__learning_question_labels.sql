-- Module learning: nhãn chẩn đoán của câu hỏi, danh mục chủ đề, từ vựng phân mức (002 U9,
-- FR-S29, FR-S30, R-20, R-21). FK chỉ trong module learning.
--
-- level/knowledge cho phép NULL: bản nháp còn dở và bài Dạy học không bắt buộc nhãn; TestValidator
-- chặn xuất bản bài PLACEMENT/BOTH thiếu nhãn (FR-S12).

ALTER TABLE test_question
  ADD COLUMN level     VARCHAR(2) CHECK (level IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
  ADD COLUMN knowledge VARCHAR(16) CHECK (knowledge IN ('GRAMMAR', 'VOCAB', 'COMPREHENSION'));

-- Danh mục chung do giáo vụ quản lý; không xóa cứng (chỉ ngừng dùng)
CREATE TABLE test_topic
(
  id         UUID         NOT NULL PRIMARY KEY,
  name       VARCHAR(100) NOT NULL CHECK (length(btrim(name)) > 0),
  active     BOOLEAN      NOT NULL DEFAULT true,
  created_at TIMESTAMPTZ  NOT NULL,
  updated_at TIMESTAMPTZ  NOT NULL
);
CREATE UNIQUE INDEX test_topic_name_lower_uidx ON test_topic (lower(name));

CREATE TABLE test_question_topic
(
  question_id UUID NOT NULL REFERENCES test_question (id) ON DELETE CASCADE,
  topic_id    UUID NOT NULL REFERENCES test_topic (id),
  PRIMARY KEY (question_id, topic_id)
);
CREATE INDEX test_question_topic_topic_idx ON test_question_topic (topic_id);

-- Dữ liệu tham chiếu (không dùng BaseEntity); nạp ở V202611251011 từ db/data/cefrj-vocab.csv
CREATE TABLE vocab_word
(
  word   VARCHAR(64) NOT NULL PRIMARY KEY CHECK (word = lower(word)),
  cefr   VARCHAR(2)  NOT NULL CHECK (cefr IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
  source VARCHAR(20) NOT NULL
);
