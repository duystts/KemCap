# Data Model — 003

Chỉ mô tả phần **thêm/đổi** so với 001 (`learning_path`, `milestone`, `topic`, `path_revision`) và 002 (bảng kết quả `test_attempt*`, chỉ đọc).

## `learning_path` (sửa, migration `V202611301000__learning_path_draft.sql`)

| Cột | Kiểu | Ràng buộc | Ghi chú |
|---|---|---|---|
| `status` | VARCHAR(20) | CHECK ∈ {`DRAFT`, `ACTIVE`, `ARCHIVED`} | thêm `DRAFT` |
| `created_by` | UUID | **bỏ NOT NULL** | null = hệ thống tự sinh |
| `source` | VARCHAR(20) | NOT NULL DEFAULT `'TEACHER'`, CHECK ∈ {`TEACHER`, `PLACEMENT`} | |
| `source_attempt_id` | UUID | NULL; NOT NULL khi `source='PLACEMENT'` (CHECK) | không FK (khác module bảng vẫn trong learning, nhưng lượt có thể bị ẩn danh) |
| `source_submitted_at` | TIMESTAMPTZ | NULL | so lượt mới/cũ (OQ-9) |
| `diagnosis_snapshot` | JSONB | NULL; NOT NULL khi `source='PLACEMENT'` | bản chụp lúc sinh |
| `approved_by` | UUID | NULL | |
| `approved_at` | TIMESTAMPTZ | NULL | |
| `archived_at` | TIMESTAMPTZ | NULL | |

Index mới: `CREATE UNIQUE INDEX learning_path_one_draft_uq ON learning_path (student_id) WHERE status = 'DRAFT'`. Giữ `learning_path_one_active_uq`.

### Trạng thái

```
(sinh tự động / sinh lại) ──► DRAFT ──duyệt──► ACTIVE ──duyệt nháp mới──► ARCHIVED
                               │                 ▲
                               └──bỏ / thay──► (xóa)   ACTIVE do giáo viên tự tạo (001, source=TEACHER)
```

- `DRAFT`: sửa không lý do, không ghi `path_revision`; `version` tăng mỗi lần lưu.
- `DRAFT → ACTIVE`: ghi `approved_by`, `approved_at`, một `path_revision`.
- `ACTIVE → ARCHIVED`: chỉ khi duyệt nháp mới; ghi `archived_at`. Không có đường ngược.

## `DiagnosisSnapshot` (JSON trong `diagnosis_snapshot`, record Java)

```json
{
  "attemptId": "uuid",
  "submittedAt": "2026-11-30T03:00:00Z",
  "overallCefr": "A2",              // A1..C2 | BELOW_A1
  "skills": [{ "skill": "READING", "cefr": "A2", "earned": 7, "max": 10 }],
  "notAssessed": ["SPEAKING"],      // kỹ năng không có câu
  "knowledge": [{ "knowledge": "GRAMMAR", "earned": 3, "max": 8 }],
  "weakTopics": [{ "topicId": "uuid", "name": "Hiện tại hoàn thành", "wrong": 3, "total": 4 }],
  "vocabLevel": "A2",               // A1..B2 | ABOVE_B2 | BELOW_A1 | null
  "unknownWords": [{ "word": "reluctant", "level": "B2" }]
}
```

Không chứa đáp án, câu hỏi hay câu trả lời (FR-P11).

## `PathDraftProperties` (`app.learning.path-draft.*`)

| Khóa | Mặc định | Ràng buộc |
|---|---|---|
| `max-weak-topics` | 10 | 1–50 |
| `max-words-per-item` | 30 | 1–200 |
| `knowledge-reinforce-ratio` | 0.50 | (0, 1] |

## Luật sinh (FR-P03–P07) → `PathSpec`

| Bước | Đầu vào | Kết quả |
|---|---|---|
| Mức | `overallCefr` | hiện tại = overall; mục tiêu = kế tiếp (BELOW_A1→A1, C2→C2); title "Lộ trình X → Y" |
| Chặng 1 | `weakTopics` (đã sắp) | "Khắc phục chủ đề yếu"; ≤ max mục; objective "Sai x/y câu ở test đầu vào; ôn và luyện đến khi làm đúng ổn định" |
| Chặng 2 | `vocabLevel`, `unknownWords` | bỏ nếu vocabLevel null; M = kế tiếp trên thang A1<A2<B1<B2<ABOVE_B2; mỗi mức A1..M có từ → mục "Từ vựng <mức>" objective "Từ cần học: w1, w2, …" (chữ cái, ≤ max); không có → một mục "Mở rộng từ vựng mức M" |
| Chặng 3 | `skills`, `notAssessed`, `knowledge` | "Nâng kỹ năng lên Y" (C2: "Duy trì và củng cố mức C2"); kỹ năng < Y theo mức tăng dần rồi thứ tự enum; kỹ năng chưa đánh giá → "Đánh giá kỹ năng <tên> trong buổi học đầu"; loại kiến thức earned/max < ratio → "Củng cố <loại>" ở cuối |
| Dự phòng | mọi chặng rỗng | một chặng "Lên mức Y", một mục "Mục tiêu học tập (giáo viên điền)" |

Mọi chặng/mục `PLANNED`, `targetDate = null`.

## Event mới (`learning.LearningEvents`)

| Event | Payload | Người nghe |
|---|---|---|
| `PathDraftReady` | `pathId, studentId, teacherId (nullable), attemptId, replaced` | notification → GV + giáo vụ |
| `LearningPathApproved` | `pathId, studentId` | notification → học viên |
