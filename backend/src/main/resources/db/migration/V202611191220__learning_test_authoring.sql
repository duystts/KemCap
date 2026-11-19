-- Module learning: ngân hàng đề, soạn bài, phiên bản, âm thanh, test đầu vào công khai (002 U3)
-- FK chỉ trong module learning (không FK sang module khác).
--
-- Bản nháp được lưu cả khi còn dở (FR-S11 tự lưu); lỗi chặn xuất bản do TestValidator báo (FR-S12:
-- "câu thiếu kỹ năng hoặc điểm"). Vì vậy test_question.skill và test_question.points cho phép NULL
-- ở bản nháp; điểm có giá trị thì phải > 0 (CHECK), câu trống/0 điểm bị chặn ở bước xuất bản.

CREATE TABLE test
(
  id                 UUID         NOT NULL PRIMARY KEY,
  title              VARCHAR(200) NOT NULL,
  purpose            VARCHAR(12)  NOT NULL CHECK (purpose IN ('PLACEMENT', 'TEACHING', 'BOTH')),
  scope              VARCHAR(10)  NOT NULL CHECK (scope IN ('LIBRARY', 'PRIVATE')),
  owner_id           UUID         NOT NULL,
  status             VARCHAR(12)  NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'UNPUBLISHED')),
  current_version_id UUID,
  draft_version_id   UUID,
  created_at         TIMESTAMPTZ  NOT NULL,
  updated_at         TIMESTAMPTZ  NOT NULL,
  version            BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX test_scope_status_idx ON test (scope, status);
CREATE INDEX test_owner_idx ON test (owner_id);

CREATE TABLE test_version
(
  id               UUID        NOT NULL PRIMARY KEY,
  test_id          UUID        NOT NULL REFERENCES test (id),
  number           INT         NOT NULL CHECK (number > 0),
  description      TEXT,
  duration_minutes INT CHECK (duration_minutes > 0),
  cefr_bands       INT[]       NOT NULL DEFAULT '{20,40,60,75,90}'
    CHECK (array_length(cefr_bands, 1) = 5),
  shuffle_options  BOOLEAN     NOT NULL DEFAULT false,
  published_at     TIMESTAMPTZ,
  created_at       TIMESTAMPTZ NOT NULL,
  updated_at       TIMESTAMPTZ NOT NULL,
  version          BIGINT      NOT NULL DEFAULT 0,
  UNIQUE (test_id, number)
);

CREATE TABLE test_audio_asset
(
  id               UUID         NOT NULL PRIMARY KEY,
  owner_id         UUID         NOT NULL,
  storage_key      VARCHAR(200) NOT NULL UNIQUE,
  content_type     VARCHAR(100) NOT NULL,
  size_bytes       BIGINT       NOT NULL CHECK (size_bytes >= 0 AND size_bytes <= 20971520),
  original_name    VARCHAR(255),
  duration_seconds INT,
  created_at       TIMESTAMPTZ  NOT NULL,
  updated_at       TIMESTAMPTZ  NOT NULL,
  version          BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX test_audio_asset_owner_idx ON test_audio_asset (owner_id);

CREATE TABLE test_group
(
  id             UUID        NOT NULL PRIMARY KEY,
  version_id     UUID        NOT NULL REFERENCES test_version (id) ON DELETE CASCADE,
  position       INT         NOT NULL,
  kind           VARCHAR(10) NOT NULL CHECK (kind IN ('SINGLE', 'LISTENING', 'READING')),
  passage        TEXT,
  audio_asset_id UUID REFERENCES test_audio_asset (id),
  max_plays      INT CHECK (max_plays > 0),
  created_at     TIMESTAMPTZ NOT NULL,
  updated_at     TIMESTAMPTZ NOT NULL,
  version        BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX test_group_version_position_idx ON test_group (version_id, position);
CREATE INDEX test_group_audio_asset_idx ON test_group (audio_asset_id);

CREATE TABLE test_question
(
  id          UUID          NOT NULL PRIMARY KEY,
  group_id    UUID          NOT NULL REFERENCES test_group (id) ON DELETE CASCADE,
  position    INT           NOT NULL,
  -- VARCHAR(16): 'SINGLE_CHOICE' dài 13 ký tự (tasks.md T076 ghi 12 là thiếu)
  type        VARCHAR(16)   NOT NULL CHECK (type IN ('SINGLE_CHOICE', 'MULTI_CHOICE', 'ESSAY')),
  prompt      TEXT          NOT NULL,
  skill       VARCHAR(16)
    CHECK (skill IN ('LISTENING', 'SPEAKING', 'READING', 'WRITING', 'GRAMMAR_VOCAB')),
  points      NUMERIC(6, 2) CHECK (points > 0),
  explanation TEXT,
  rubric      TEXT,
  word_limit  INT CHECK (word_limit > 0),
  created_at  TIMESTAMPTZ   NOT NULL,
  updated_at  TIMESTAMPTZ   NOT NULL,
  version     BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX test_question_group_position_idx ON test_question (group_id, position);

CREATE TABLE test_option
(
  id          UUID        NOT NULL PRIMARY KEY,
  question_id UUID        NOT NULL REFERENCES test_question (id) ON DELETE CASCADE,
  position    INT         NOT NULL,
  text        TEXT        NOT NULL,
  correct     BOOLEAN     NOT NULL,
  created_at  TIMESTAMPTZ NOT NULL,
  updated_at  TIMESTAMPTZ NOT NULL,
  version     BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX test_option_question_idx ON test_option (question_id);

-- Một dòng duy nhất: bài đang là test đầu vào công khai (FR-S15)
CREATE TABLE placement_setting
(
  id         UUID        NOT NULL PRIMARY KEY,
  singleton  BOOLEAN     NOT NULL DEFAULT true UNIQUE CHECK (singleton),
  test_id    UUID REFERENCES test (id),
  updated_by UUID,
  created_at TIMESTAMPTZ NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL,
  version    BIGINT      NOT NULL DEFAULT 0
);
INSERT INTO placement_setting (id, singleton, test_id, updated_by, created_at, updated_at, version)
VALUES (gen_random_uuid(), true, NULL, NULL, now(), now(), 0);
