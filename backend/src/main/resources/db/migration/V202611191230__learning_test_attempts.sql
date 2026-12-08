-- Module learning: lượt làm bài, câu trả lời, chấm điểm, test đầu vào, chẩn đoán (002 U5;
-- data-model.md test_attempt…placement_retake_override và "Bổ sung 2026-11-25"). FK chỉ trong module
-- learning. Số 1230 nhỏ hơn migration 2026-11-25 đã có: chạy được nhờ flyway.out-of-order.
--
-- Bảng test_topic (V202611251010) có thể chưa tồn tại khi migration này chạy trên DB mới, nên
-- test_attempt_topic.topic_id không có FK (giữ toàn vẹn ở ứng dụng; chủ đề không bao giờ bị xóa).

CREATE TABLE test_attempt
(
  id                   UUID        NOT NULL PRIMARY KEY,
  version_id           UUID        NOT NULL REFERENCES test_version (id),
  student_id           UUID        NOT NULL,
  source               VARCHAR(12) NOT NULL CHECK (source IN ('PLACEMENT', 'ASSIGNMENT')),
  -- U8 (test_assignment) tạo sau; chưa có FK
  assignment_id        UUID,
  started_at           TIMESTAMPTZ NOT NULL,
  deadline_at          TIMESTAMPTZ,
  submitted_at         TIMESTAMPTZ,
  auto_submitted       BOOLEAN     NOT NULL DEFAULT false,
  late                 BOOLEAN     NOT NULL DEFAULT false,
  status               VARCHAR(16) NOT NULL
    CHECK (status IN ('IN_PROGRESS', 'AWAITING_GRADING', 'COMPLETED')),
  grader_id            UUID,
  score                NUMERIC(8, 2),
  max_score            NUMERIC(8, 2),
  score10              NUMERIC(3, 1),
  audio_issue_reported BOOLEAN     NOT NULL DEFAULT false,
  -- mức tổng tham khảo (R-20), có thể BELOW_A1
  overall_cefr         VARCHAR(8)
    CHECK (overall_cefr IN ('BELOW_A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
  -- mức từ vựng ước lượng (R-21)
  vocab_level          VARCHAR(8)
    CHECK (vocab_level IN ('BELOW_A1', 'A1', 'A2', 'B1', 'B2', 'ABOVE_B2')),
  created_at           TIMESTAMPTZ NOT NULL,
  updated_at           TIMESTAMPTZ NOT NULL,
  version              BIGINT      NOT NULL DEFAULT 0,
  CHECK ((source = 'PLACEMENT' AND assignment_id IS NULL)
    OR (source = 'ASSIGNMENT' AND assignment_id IS NOT NULL)),
  CHECK ((status = 'IN_PROGRESS') = (submitted_at IS NULL))
);
-- mỗi học viên một lượt test đầu vào đang mở, bất kể phiên bản (nfr P-2, NFR-REL-09)
CREATE UNIQUE INDEX test_attempt_open_placement_uidx ON test_attempt (student_id)
  WHERE status = 'IN_PROGRESS' AND source = 'PLACEMENT';
-- mỗi lần giao một lượt làm (U8)
CREATE UNIQUE INDEX test_attempt_assignment_uidx ON test_attempt (assignment_id)
  WHERE assignment_id IS NOT NULL;
CREATE INDEX test_attempt_status_deadline_idx ON test_attempt (status, deadline_at);
CREATE INDEX test_attempt_student_source_submitted_idx
  ON test_attempt (student_id, source, submitted_at);
CREATE INDEX test_attempt_grader_idx ON test_attempt (grader_id) WHERE grader_id IS NOT NULL;
CREATE INDEX test_attempt_version_idx ON test_attempt (version_id);

CREATE TABLE test_answer
(
  id                  UUID        NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
  attempt_id          UUID        NOT NULL REFERENCES test_attempt (id) ON DELETE CASCADE,
  question_id         UUID        NOT NULL REFERENCES test_question (id),
  selected_option_ids UUID[],
  text_answer         TEXT,
  -- null = chưa chấm (tự luận)
  points              NUMERIC(6, 2) CHECK (points >= 0),
  grader_comment      TEXT,
  graded_by           UUID,
  graded_at           TIMESTAMPTZ,
  created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (attempt_id, question_id)
);

-- số lần nghe theo lượt làm (spec M-13)
CREATE TABLE test_attempt_play
(
  attempt_id UUID NOT NULL REFERENCES test_attempt (id) ON DELETE CASCADE,
  group_id   UUID NOT NULL REFERENCES test_group (id),
  plays      INT  NOT NULL CHECK (plays >= 0),
  PRIMARY KEY (attempt_id, group_id)
);

CREATE TABLE test_attempt_skill
(
  id         UUID          NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
  attempt_id UUID          NOT NULL REFERENCES test_attempt (id) ON DELETE CASCADE,
  skill      VARCHAR(16)   NOT NULL
    CHECK (skill IN ('LISTENING', 'SPEAKING', 'READING', 'WRITING', 'GRAMMAR_VOCAB')),
  earned     NUMERIC(8, 2) NOT NULL,
  max        NUMERIC(8, 2) NOT NULL,
  pending    BOOLEAN       NOT NULL,
  -- null khi pending; BELOW_A1 theo R-20
  cefr       VARCHAR(8) CHECK (cefr IN ('BELOW_A1', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2')),
  UNIQUE (attempt_id, skill)
);

-- chẩn đoán có cấu trúc cho feature 003 (R-20)
CREATE TABLE test_attempt_knowledge
(
  id         UUID          NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
  attempt_id UUID          NOT NULL REFERENCES test_attempt (id) ON DELETE CASCADE,
  knowledge  VARCHAR(16)   NOT NULL CHECK (knowledge IN ('GRAMMAR', 'VOCAB', 'COMPREHENSION')),
  earned     NUMERIC(8, 2) NOT NULL,
  max        NUMERIC(8, 2) NOT NULL,
  UNIQUE (attempt_id, knowledge)
);

CREATE TABLE test_attempt_topic
(
  id         UUID    NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
  attempt_id UUID    NOT NULL REFERENCES test_attempt (id) ON DELETE CASCADE,
  topic_id   UUID    NOT NULL,
  wrong      INT     NOT NULL CHECK (wrong >= 0),
  total      INT     NOT NULL CHECK (total > 0),
  weak       BOOLEAN NOT NULL,
  UNIQUE (attempt_id, topic_id)
);

-- từ người làm đánh dấu không hiểu (FR-S30); bị xóa khi ẩn danh hóa (FR-S28)
CREATE TABLE attempt_unknown_word
(
  id                  UUID        NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
  attempt_id          UUID        NOT NULL REFERENCES test_attempt (id) ON DELETE CASCADE,
  question_id         UUID        NOT NULL REFERENCES test_question (id),
  word                VARCHAR(64) NOT NULL,
  cefr                VARCHAR(8)  NOT NULL
    CHECK (cefr IN ('A1', 'A2', 'B1', 'B2', 'ABOVE_B2')),
  marked_after_submit BOOLEAN     NOT NULL,
  created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (attempt_id, question_id, word)
);

-- giáo vụ cho làm lại sớm; mỗi lần cho dùng cho một lượt (FR-S15, M-10)
CREATE TABLE placement_retake_override
(
  id         UUID        NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
  student_id UUID        NOT NULL,
  granted_by UUID        NOT NULL,
  granted_at TIMESTAMPTZ NOT NULL,
  used_at    TIMESTAMPTZ
);
CREATE UNIQUE INDEX placement_retake_override_open_uidx ON placement_retake_override (student_id)
  WHERE used_at IS NULL;
