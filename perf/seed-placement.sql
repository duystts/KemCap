-- Dữ liệu thử tải T207 (002 NFR-PERF-01, 02, 04): một bài test đầu vào 60 câu đã xuất bản, đặt làm test
-- công khai, và 300 học viên ảo chưa làm test. Độc lập với seed.sql (có thể chạy cùng hoặc riêng).
--
-- Bài 60 câu:  40 câu một đáp án (đứng riêng)       — Ngữ pháp/Từ vựng
--              10 câu nhiều đáp án (đứng riêng)      — Ngữ pháp/Từ vựng
--               2 nhóm nghe × 2 câu một đáp án       — Nghe
--               2 nhóm đọc  × 2 câu một đáp án       — Đọc
--               2 câu tự luận                        — Viết
-- Mọi câu có mức, loại kiến thức và một chủ đề (FR-S29) để phần chẩn đoán khi nộp chạy đủ.
-- Tệp âm thanh chỉ có bản ghi trong DB (k6 không tải tệp). Chỉ chạy trên CSDL thử tải: mật khẩu là
-- chuỗi công khai trong k6.
--
-- psql -v policy_version=2026-12 (phải bằng app.privacy.policy-version của backend).
CREATE EXTENSION IF NOT EXISTS pgcrypto;

BEGIN;

CREATE TEMP TABLE pp_hash AS SELECT crypt('Perf@1234', gen_salt('bf', 10)) AS h;

CREATE FUNCTION pg_temp.pp_id(k TEXT) RETURNS UUID LANGUAGE SQL IMMUTABLE AS
$$ SELECT md5('perf-placement-' || k)::uuid $$;

-- Người soạn (giáo vụ) và học viên ảo
INSERT INTO user_account (id, email, password_hash, full_name, role, date_of_birth, status,
                          created_at, updated_at)
VALUES (pg_temp.pp_id('admin'), 'perf-pa@test.local', (SELECT h FROM pp_hash), 'Giáo vụ thử tải',
        'ADMIN', NULL, 'ACTIVE', now(), now());

INSERT INTO user_account (id, email, password_hash, full_name, role, date_of_birth, status,
                          created_at, updated_at)
SELECT pg_temp.pp_id('s' || i), format('perf-p%s@test.local', i), (SELECT h FROM pp_hash),
       'Học viên test ' || i, 'STUDENT', DATE '2000-01-01', 'ACTIVE', now(), now()
FROM generate_series(1, 300) i;

INSERT INTO policy_consent (id, user_id, policy_version, accepted_at, created_at, updated_at)
SELECT gen_random_uuid(), id, :'policy_version', now(), now(), now()
FROM user_account
WHERE email LIKE 'perf-p%@test.local';

INSERT INTO student_profile (user_id, created_at, updated_at)
SELECT pg_temp.pp_id('s' || i), now(), now()
FROM generate_series(1, 300) i;

-- Chủ đề
INSERT INTO test_topic (id, name, active, created_at, updated_at)
SELECT pg_temp.pp_id('topic' || i), 'Chủ đề thử tải ' || i, true, now(), now()
FROM generate_series(1, 5) i;

-- Bài và phiên bản 1 (đã xuất bản, 60 phút để lượt không hết giờ trong 5 phút đo)
INSERT INTO test (id, title, purpose, scope, owner_id, status, current_version_id, draft_version_id,
                  created_at, updated_at)
VALUES (pg_temp.pp_id('test'), 'Test đầu vào thử tải (60 câu)', 'PLACEMENT', 'LIBRARY',
        pg_temp.pp_id('admin'), 'DRAFT', NULL, NULL, now(), now());

INSERT INTO test_version (id, test_id, number, description, duration_minutes, shuffle_options,
                          published_at, created_at, updated_at)
VALUES (pg_temp.pp_id('v1'), pg_temp.pp_id('test'), 1, 'Bài thử tải T207', 60, false, now(), now(),
        now());

UPDATE test
SET status = 'PUBLISHED', current_version_id = pg_temp.pp_id('v1')
WHERE id = pg_temp.pp_id('test');

INSERT INTO test_audio_asset (id, owner_id, storage_key, content_type, size_bytes, original_name,
                              duration_seconds, created_at, updated_at)
SELECT pg_temp.pp_id('audio' || i), pg_temp.pp_id('admin'), 'perf/audio-' || i || '.mp3', 'audio/mpeg',
       1024, 'perf-' || i || '.mp3', 30, now(), now()
FROM generate_series(1, 2) i;

-- Nhóm: 1–40 một đáp án, 41–50 nhiều đáp án, 51–52 nghe, 53–54 đọc, 55–56 tự luận
INSERT INTO test_group (id, version_id, position, kind, passage, audio_asset_id, max_plays,
                        created_at, updated_at)
SELECT pg_temp.pp_id('g' || g),
       pg_temp.pp_id('v1'),
       g,
       CASE WHEN g BETWEEN 51 AND 52 THEN 'LISTENING' WHEN g BETWEEN 53 AND 54 THEN 'READING' ELSE 'SINGLE' END,
       CASE WHEN g BETWEEN 53 AND 54 THEN 'Tom lives in Hanoi with his family. He works at a school '
                                             || 'near the lake and walks there every morning.' END,
       CASE WHEN g BETWEEN 51 AND 52 THEN pg_temp.pp_id('audio' || (g - 50)) END,
       CASE WHEN g BETWEEN 51 AND 52 THEN 2 END,
       now(), now()
FROM generate_series(1, 56) g;

-- Câu: q1–q50 một câu mỗi nhóm; q51–q58 hai câu mỗi nhóm 51–54; q59–q60 tự luận (nhóm 55, 56)
CREATE TEMP TABLE pp_q AS
SELECT q,
       CASE WHEN q <= 50 THEN q
            WHEN q <= 58 THEN 51 + (q - 51) / 2
            ELSE q - 4 END                                         AS g,
       CASE WHEN q <= 50 THEN 0 WHEN q <= 58 THEN (q - 51) % 2 ELSE 0 END AS pos,
       CASE WHEN q <= 40 THEN 'SINGLE_CHOICE' WHEN q <= 50 THEN 'MULTI_CHOICE'
            WHEN q <= 58 THEN 'SINGLE_CHOICE' ELSE 'ESSAY' END     AS type,
       CASE WHEN q <= 50 THEN 'GRAMMAR_VOCAB' WHEN q <= 54 THEN 'LISTENING'
            WHEN q <= 58 THEN 'READING' ELSE 'WRITING' END         AS skill,
       (ARRAY['A1', 'A2', 'B1', 'B2'])[1 + q % 4]                  AS level,
       CASE WHEN q <= 50 AND q % 2 = 0 THEN 'GRAMMAR' WHEN q <= 50 THEN 'VOCAB'
            ELSE 'COMPREHENSION' END                               AS knowledge
FROM generate_series(1, 60) q;

INSERT INTO test_question (id, group_id, position, type, prompt, skill, points, explanation, rubric,
                           word_limit, level, knowledge, created_at, updated_at)
SELECT pg_temp.pp_id('q' || q), pg_temp.pp_id('g' || g), pos, type,
       'Question ' || q || ': choose the best answer for "She ___ to school every day."',
       skill,
       CASE WHEN type = 'ESSAY' THEN 5 WHEN type = 'MULTI_CHOICE' THEN 2 ELSE 1 END,
       CASE WHEN type <> 'ESSAY' THEN 'Giải thích câu ' || q END,
       CASE WHEN type = 'ESSAY' THEN 'Ngữ pháp, từ vựng, mạch lạc' END,
       CASE WHEN type = 'ESSAY' THEN 150 END,
       level, knowledge, now(), now()
FROM pp_q;

INSERT INTO test_question_topic (question_id, topic_id)
SELECT pg_temp.pp_id('q' || q), pg_temp.pp_id('topic' || (1 + q % 5))
FROM pp_q;

-- 4 lựa chọn cho câu trắc nghiệm: một đáp án đúng ở vị trí 0; nhiều đáp án đúng ở vị trí 0 và 2
INSERT INTO test_option (id, question_id, position, text, correct, created_at, updated_at)
SELECT pg_temp.pp_id('q' || q || 'o' || o), pg_temp.pp_id('q' || q), o,
       (ARRAY['goes', 'go', 'going', 'gone'])[o + 1],
       o = 0 OR (type = 'MULTI_CHOICE' AND o = 2),
       now(), now()
FROM pp_q, generate_series(0, 3) o
WHERE type <> 'ESSAY';

UPDATE placement_setting SET test_id = pg_temp.pp_id('test'), updated_at = now();

COMMIT;
