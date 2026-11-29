# Data Model — 002

Quy ước giống 001: bảng thuộc đúng một module, không có FK vật lý giữa các module (chỉ UUID).
Mọi bảng có `id UUID PK`, `created_at`, `updated_at`, `version` (theo `BaseEntity`). Thời gian lưu UTC.
Migration mới đặt tên `V2026111912xx__<mô_tả>.sql`, không sửa migration đã merge.

---

## identity

### `user_account` (sửa)

| Cột | Thay đổi |
|---|---|
| `status` | CHECK thêm `PENDING_EMAIL_VERIFICATION` |
| `signup_source` | **mới** `VARCHAR(10) NOT NULL DEFAULT 'ADMIN'`, CHECK IN (`ADMIN`,`SELF`) |
| `password_hash` | đã có; với `SELF` thì có ngay lúc đăng ký |
| `registered_at` | **mới** `TIMESTAMPTZ NULL`: lúc tự đăng ký (cập nhật khi đăng ký lại lúc còn chờ xác thực); mốc tính tuổi dưới 16 (FR-S04). `NULL` với `ADMIN`; dữ liệu cũ lấy `created_at` (T251) |

Chuyển trạng thái của tài khoản `SELF`:

```text
(đăng ký) ──> PENDING_EMAIL_VERIFICATION ──(bấm link)──> ACTIVE                       (đủ 16 tuổi)
                                          └─(bấm link)──> AWAITING_GUARDIAN_CONSENT ──(giáo vụ ghi đồng ý)──> ACTIVE
ACTIVE <──> INACTIVE (giáo vụ, như 001)
```

Tài khoản `ADMIN` giữ nguyên luồng của 001: INVITED, AWAITING_GUARDIAN_CONSENT, rồi ACTIVE.
"Học viên tiềm năng" là trạng thái suy ra: `role = STUDENT ∧ status = ACTIVE ∧ không có ghi danh nào từng được kích hoạt` (R-01, spec M-1).

### `auth_token` (sửa)

`type` CHECK thêm `EMAIL_VERIFY`, TTL 24 giờ (`app.auth.email-verify-ttl`). Có token mới thì gọi `revokeAll` để thu hồi token cũ; khi dùng token thì gọi `markUsedIfUnused`.

### `policy_consent`

Không đổi. Tự đăng ký ghi một bản ghi ngay lúc tạo tài khoản (FR-S01).

---

## catalog

### `package` (sửa)

`open_for_self_enrollment BOOLEAN NOT NULL DEFAULT false`

### `enrollment` (sửa)

| Cột | Thay đổi |
|---|---|
| `teacher_id` | bỏ NOT NULL |
| `source` | **mới** `VARCHAR(10) NOT NULL DEFAULT 'ADMIN'`, CHECK IN (`ADMIN`,`SELF`) |
| CHECK mới | `status IN ('PENDING_PAYMENT','CANCELLED') OR teacher_id IS NOT NULL`: chỉ ghi danh chờ thanh toán hoặc đã hủy (tự hủy khi chưa phân công) mới được trống giáo viên |
| Unique một phần | `(student_id) WHERE source='SELF' AND status='PENDING_PAYMENT'`: tối đa một ghi danh tự đăng ký đang chờ (FR-S22) |

Quy tắc:
- `activateOnFirstPayment` từ chối khi `teacher_id IS NULL` với lỗi `ENROLLMENT_TEACHER_REQUIRED` (FR-S23).
- `assignTeacher` lần đầu (khi `teacher_id` đang null) ghi `teacher_assignment_history` với `from_teacher_id = NULL` và phát `TeacherReassigned(from = null)`. Mọi listener phải chịu được `from = null`.

### `consultation_request` (mới)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `student_id` | UUID NOT NULL | |
| `phone` | VARCHAR(20) | bắt buộc ở ứng dụng; cột cho phép NULL vì ẩn danh hóa xóa giá trị (U7) |
| `preferred_time` | VARCHAR(200) | |
| `note` | VARCHAR(1000) | |
| `status` | VARCHAR(12) NOT NULL | `NEW` → `CONTACTED` → `CLOSED` (hoặc `NEW` → `CLOSED`) |
| `handled_by` | UUID | |
| `handled_at` | TIMESTAMPTZ | |
| `handler_note` | VARCHAR(1000) | |

Unique một phần `(student_id) WHERE status IN ('NEW','CONTACTED')`: mỗi người chỉ có một yêu cầu đang mở (FR-S21).
Ẩn danh hóa: xóa `phone`, `preferred_time`, `note`, `handler_note`.

---

## learning (bài kiểm tra)

### `test` (mới)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `title` | VARCHAR(200) NOT NULL | |
| `purpose` | VARCHAR(12) NOT NULL | `PLACEMENT`, `TEACHING`, `BOTH` |
| `scope` | VARCHAR(10) NOT NULL | `LIBRARY` (giáo vụ soạn) hoặc `PRIVATE` (giáo viên soạn, chỉ người đó dùng) |
| `owner_id` | UUID NOT NULL | người tạo |
| `status` | VARCHAR(12) NOT NULL | `DRAFT`, `PUBLISHED`, `UNPUBLISHED` |
| `current_version_id` | UUID | bản đã xuất bản mới nhất |
| `draft_version_id` | UUID | bản nháp đang soạn (null khi không có) |

Không có xóa cứng khi đã có lượt làm. Bài chưa từng xuất bản thì xóa được.

### `test_version` (mới)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `test_id` | UUID NOT NULL | |
| `number` | INT NOT NULL | 1, 2, …, unique `(test_id, number)` |
| `description` | TEXT | hướng dẫn cho người làm |
| `duration_minutes` | INT | bắt buộc khi purpose có PLACEMENT (kiểm lúc xuất bản) |
| `cefr_bands` | INT[5] NOT NULL DEFAULT `{20,40,60,75,90}` | cận dưới của A2, B1, B2, C1, C2; tăng dần |
| `shuffle_options` | BOOLEAN NOT NULL DEFAULT false | |
| `published_at` | TIMESTAMPTZ | null nghĩa là bản nháp, khác null là đã đóng băng |

### `test_group` (mới): nhóm câu theo thứ tự trong phiên bản

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `version_id` | UUID NOT NULL | |
| `position` | INT NOT NULL | |
| `kind` | VARCHAR(10) NOT NULL | `SINGLE` (một câu đứng riêng), `LISTENING`, `READING` |
| `passage` | TEXT | đoạn đọc (READING) hoặc lời dẫn |
| `audio_asset_id` | UUID | LISTENING, bắt buộc khi xuất bản |
| `max_plays` | INT | null = không giới hạn |

### `test_question` (mới)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `group_id` | UUID NOT NULL | |
| `position` | INT NOT NULL | |
| `type` | VARCHAR(12) NOT NULL | `SINGLE_CHOICE`, `MULTI_CHOICE`, `ESSAY` |
| `prompt` | TEXT NOT NULL | |
| `skill` | VARCHAR(16) NOT NULL | `LISTENING`, `SPEAKING`, `READING`, `WRITING`, `GRAMMAR_VOCAB` |
| `points` | NUMERIC(6,2) NOT NULL CHECK > 0 | |
| `explanation` | TEXT | giải thích đáp án |
| `rubric` | TEXT | hướng dẫn chấm, chỉ người chấm thấy (ESSAY) |
| `word_limit` | INT | ESSAY |

### `test_option` (mới)

`question_id`, `position`, `text` NOT NULL, `correct BOOLEAN NOT NULL`. Số lựa chọn: 2–6 với SINGLE, 2–8 với MULTI (kiểm lúc lưu và lúc xuất bản).

### `test_audio_asset` (mới)

`owner_id`, `storage_key` NOT NULL, `content_type`, `size_bytes` (≤ 20 MB), `original_name`, `duration_seconds` (tùy chọn).
Nhân bản bài thì dùng chung asset; không xóa asset còn được tham chiếu.

### `placement_setting` (mới, một dòng)

`test_id` (bài đang là test đầu vào công khai, có thể null), `updated_by`, `updated_at`.
Thời hạn làm lại lấy từ cấu hình `app.placement.retake-days` (mặc định 30).

### `placement_retake_override` (mới)

`student_id`, `granted_by`, `granted_at`, `used_at`. Giáo vụ cho làm lại sớm; dùng một lần (FR-S15).

### `test_assignment` (mới): lần giao bài trong dạy học

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `test_id` | UUID NOT NULL | |
| `version_id` | UUID NOT NULL | phiên bản hiện hành lúc giao |
| `student_id` | UUID NOT NULL | |
| `assigned_by` | UUID NOT NULL | |
| `due_at` | TIMESTAMPTZ | tùy chọn |
| `reveal_answers` | BOOLEAN NOT NULL DEFAULT false | |
| `cancelled_at` | TIMESTAMPTZ | |

Index `(student_id, cancelled_at)`, `(assigned_by)`. FK `test_id → test`, `version_id → test_version`; migration
U8 (`V202611191250`) thêm FK `test_attempt.assignment_id → test_assignment`. Hủy chỉ khi chưa có lượt làm.

### `test_attempt` (mới)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `version_id` | UUID NOT NULL | |
| `student_id` | UUID NOT NULL | |
| `source` | VARCHAR(12) NOT NULL | `PLACEMENT` hoặc `ASSIGNMENT` |
| `assignment_id` | UUID | khi `source = ASSIGNMENT` |
| `started_at` | TIMESTAMPTZ NOT NULL | |
| `deadline_at` | TIMESTAMPTZ | `started_at + duration`; null nếu bài không giới hạn giờ |
| `submitted_at` | TIMESTAMPTZ | |
| `auto_submitted` | BOOLEAN NOT NULL DEFAULT false | |
| `late` | BOOLEAN NOT NULL DEFAULT false | nộp sau `due_at` |
| `status` | VARCHAR(16) NOT NULL | `IN_PROGRESS` → `AWAITING_GRADING` → `COMPLETED`, hoặc `IN_PROGRESS` → `COMPLETED` khi không có tự luận |
| `grader_id` | UUID | người được giao chấm tự luận (R-16) |
| `score` / `max_score` | NUMERIC(8,2) | tổng |
| `score10` | NUMERIC(3,1) | thang 0–10 (ASSIGNMENT) |
| `audio_issue_reported` | BOOLEAN NOT NULL DEFAULT false | |
| `overall_cefr` | VARCHAR(8) | mức tổng tham khảo (research R-20); có thể `BELOW_A1` |
| `vocab_level` | VARCHAR(8) | mức từ vựng ước lượng (R-21), chỉ PLACEMENT |

Unique một phần:
- `(student_id) WHERE status='IN_PROGRESS' AND source='PLACEMENT'`: mỗi học viên chỉ có một lượt test đầu vào đang mở, bất kể phiên bản (nfr P-2).
- `(assignment_id) WHERE assignment_id IS NOT NULL`: mỗi lần giao chỉ có một lượt làm.

### `test_answer` (mới)

`attempt_id`, `question_id`, `selected_option_ids UUID[]`, `text_answer TEXT`, `points NUMERIC(6,2)` (null = chưa chấm), `grader_comment TEXT`, `graded_by`, `graded_at`. Unique `(attempt_id, question_id)`.

### `test_attempt_play` (mới)

`attempt_id`, `group_id`, `plays INT NOT NULL`. PK `(attempt_id, group_id)`. Đếm số lần nghe ở hệ thống (spec M-13).

### `test_attempt_skill` (mới)

`attempt_id`, `skill`, `earned`, `max`, `pending BOOLEAN` (còn câu tự luận chưa chấm), `cefr VARCHAR(2)` (PLACEMENT, null khi pending). Unique `(attempt_id, skill)`.

### Ẩn danh hóa (FR-S28)

`learning` nghe `StudentAnonymized` và làm các việc sau với mọi lượt làm của học viên:
- xóa `text_answer`, `grader_comment`, `selected_option_ids`;
- đặt `audio_issue_reported = false`;
- giữ `points`, `score` và kết quả kỹ năng ở dạng không định danh;
- hủy `test_assignment` còn mở (chưa hủy, chưa có lượt làm; lần giao đã có lượt giữ nguyên cùng điểm).

---

## shared

### Port `FileStorage`

```java
public interface FileStorage {
  StoredFile put(String key, InputStream in, long size, String contentType);
  Resource open(String key);   // không có → BusinessException NOT_FOUND (mã có sẵn)
  void delete(String key);
}
```

Adapter: `local` (mặc định, `app.storage.local-dir`) và `fake` (bộ nhớ, dùng cho test). Chọn qua `app.providers.storage`.

### `RateLimiter`

`boolean tryAcquire(String bucket, String key, int limit, Duration window)`, lưu trong bộ nhớ (R-05).

---

## Bổ sung 2026-11-25 (FR-S29–S32, FR-012 của 001)

Migration mới dùng tiền tố `V20261125xxxx__`, mỗi unit một dải (unit-of-work.md).

### learning

`test_question` (sửa): thêm `level VARCHAR(2)` (A1…C2, null được ở bài Dạy học) và `knowledge VARCHAR(16)` CHECK IN (`GRAMMAR`,`VOCAB`,`COMPREHENSION`) (null được). Bắt buộc có cả hai + ≥ 1 chủ đề khi xuất bản bài PLACEMENT/BOTH (`TestValidator`). Phiên bản đã xuất bản vẫn bất biến.

`test_topic` (mới): `name VARCHAR(100) NOT NULL`, `active BOOLEAN NOT NULL DEFAULT true`; unique `lower(name)`. Không xóa cứng khi đã gán.

`test_question_topic` (mới): `question_id`, `topic_id`; PK `(question_id, topic_id)`. Sao chép cùng câu khi tạo bản nháp mới.

`vocab_word` (mới, dữ liệu tham chiếu): `word VARCHAR(64) PK` (viết thường), `cefr VARCHAR(2) NOT NULL`, `source VARCHAR(20) NOT NULL` (`CEFR-J`). Không dùng `BaseEntity`.

`attempt_unknown_word` (mới): `attempt_id`, `question_id`, `word VARCHAR(64)`, `cefr VARCHAR(8)` (gồm `ABOVE_B2`), `marked_after_submit BOOLEAN`, `created_at`; unique `(attempt_id, question_id, word)`.

`test_attempt_knowledge` (mới): `attempt_id`, `knowledge`, `earned`, `max`; unique `(attempt_id, knowledge)`.

`test_attempt_topic` (mới): `attempt_id`, `topic_id`, `wrong INT`, `total INT`, `weak BOOLEAN`; unique `(attempt_id, topic_id)`.

Ẩn danh hóa (bổ sung): xóa mọi `attempt_unknown_word` của học viên; giữ `test_attempt_knowledge`, `test_attempt_topic`, `vocab_level`.

### catalog

`enrollment` (bất biến mới, kiểm ở service, R-22): mọi ghi danh có `status <> 'CANCELLED'` của một `student_id` cùng `teacher_id` (hoặc cùng null). Lỗi `TEACHER_MISMATCH` (409).

`teacher_profile` (sửa): `meeting_url VARCHAR(500)` (null được; chỉ `https://`).

### scheduling

`VideoRoomProvider.JoinInfo` (sửa): thêm `kind` (`EMBEDDED` | `EXTERNAL`) và `url`; adapter `external-link` đọc `meeting_url` qua API catalog.
