# Reverse Engineering (bản ngắn) — 003 Sinh bản nháp lộ trình theo luật

**Stage**: AI-DLC 2.1 (brownfield, delta) · **Ngày**: 2026-11-30 · **Nhánh**: `feat/003-rule-based-learning-path` @ `38fc489`

Viết tắt: `BE` = `backend/src/main/java/com/englishplatform`, `L` = `BE/learning/internal`, `MIG` = `backend/src/main/resources/db/migration`, `FE` = `frontend/src`, `T` = `backend/src/test/java/com/englishplatform`.

**Phần chung** (stack, build, CI, module map, public API liên module): xem `specs/002-self-signup-placement-test/aidlc/reverse-engineering.md` §1–§3. **Không đổi** từ 002: vẫn Spring Boot 4.1.1 / Modulith, chỉ `shared` có `package-info.java` (`BE/shared/package-info.java:5`), `ModularityTests` chạy `ApplicationModules.verify()` (`T/ModularityTests.java`). Điểm mới từ 002 liên quan 003: các bảng chẩn đoán (§2), event `TestAttemptCompleted`/`TestAttemptResultUpdated` (`BE/learning/LearningEvents.java:26-35`), event `StudentTeacherChanged` (`BE/catalog/CatalogEvents.java:44-49`), bất biến 1 HV 1 GV (`MIG/V202611251020__catalog_single_teacher_check.sql:1-3`).

---

## 1. Lộ trình 001 (`L/path/`)

### Mô hình và bảng

| Thành phần | Sự thật | Nguồn |
|---|---|---|
| `LearningPath` | `student_id`, `created_by` (NOT NULL, không sửa), `title`, `status` ∈ {ACTIVE, ARCHIVED}, `@Version version`, `milestones` cascade ALL + orphanRemoval, `@OrderBy position` | `L/path/LearningPath.java:32-54`; `MIG/V6__learning_profile.sql:38-48` |
| Unique ACTIVE | `CREATE UNIQUE INDEX learning_path_one_active_uq ON learning_path (student_id) WHERE status = 'ACTIVE'` — partial, **không deferrable** | `MIG/V6__learning_profile.sql:50` |
| CHECK status | `CHECK (status IN ('ACTIVE','ARCHIVED'))` — thêm trạng thái mới phải ALTER CHECK | `MIG/V6__learning_profile.sql:44` |
| `Milestone` | `position` unique (deferrable), `title`, `target_date`, `status` PLANNED/IN_PROGRESS/DONE; FK `path_id ON DELETE CASCADE`; topics cascade PERSIST/MERGE, **không** orphanRemoval, `@BatchSize(100)` | `L/path/Milestone.java:28-60`; `MIG/V6:52-63` |
| `Topic` | `title`, `objective TEXT`, `status` PLANNED/DONE; FK `milestone_id ON DELETE CASCADE` | `L/path/Topic.java:18-37`; `MIG/V6:65-76` |
| `PathRevision` | `path_id` (CASCADE), `changed_by`, `reason` NOT NULL, `summary` NOT NULL | `L/path/PathRevision.java:10-24`; `MIG/V6:79-89` |
| `PathSpec` | record `title` + `MilestoneSpec(id, title, targetDate, status, topics≤100)` + `TopicSpec(id, title, objective≤2000)`; `id == null` = phần tử mới | `L/path/PathSpec.java:12-23` |

### Hành vi

- `LearningPath.apply(spec)` thay cả cây, giữ id/trạng thái phần tử cũ, trả `Changes(lines, removedTopics)` (mô tả thay đổi tiếng Việt) — `L/path/LearningPath.java:76-129`. Constructor gọi luôn `apply` (`:58-62`).
- `completionPercent()` = số Topic DONE / tổng Topic, làm tròn; 0 khi không có chủ đề — `L/path/LearningPath.java:131-142`. `ProgressService.pathCompletion` trả null khi không có chủ đề — `L/progress/ProgressService.java:61-71`.
- `LearningPathService`:
  - `active()` → `findByStudentIdAndStatus(ACTIVE)`, 404 "Học viên chưa có lộ trình" — `L/path/LearningPathService.java:41-47` (`active` ở `:42`).
  - `create()` chặn khi đã có ACTIVE + bắt `DataIntegrityViolationException` từ unique index — `:50-65`.
  - `update()`: lý do bắt buộc, so `version` → `CONCURRENT_MODIFICATION`, chỉ ACTIVE, `OPTIMISTIC_FORCE_INCREMENT` vì đổi chặng/chủ đề không làm bẩn dòng cha, ghi `PathRevision` — `:71-97`.
  - `revisions(pathId)` — `:99-105`.
- **Không có code nào chuyển sang `ARCHIVED`**: grep `ARCHIVED` trong `BE` chỉ thấy enum tại `L/path/LearningPath.java:34`. Cũng không có API đọc lộ trình đã lưu trữ.
- `Topic.DONE` chỉ set ở `SessionReportService` khi nộp phiếu: kiểm GV còn phụ trách, chủ đề phải thuộc lộ trình ACTIVE, rồi `markDone()` — `L/report/SessionReportService.java:208-226`; ngoài ra seed demo `L/report/ReportDemoSeed.java:98`.
- Các nơi đọc `findByStudentIdAndStatus(ACTIVE)`: `LearningPathService.java:45,53`, `SessionReportService.java:215`, `ProgressService.java:63`. Xóa toàn bộ theo học viên: `LearningPathRepository.deleteByStudent` (mọi trạng thái) — `L/path/LearningPathRepository.java:14-17`.

### Web (`L/web/LearningPathController.java`)

| Endpoint | Quyền annotation | Ghi chú | Dòng |
|---|---|---|---|
| `GET /api/v1/students/{studentId}/learning-path` | `isAuthenticated()` + `guard.requireRead` | `PathDto` gồm `completionPercent`, `version` | `:108-114`, DTO `:50-88` |
| `POST /api/v1/students/{studentId}/learning-path` | ADMIN, TEACHER | tạo, 201 | `:116-122` |
| `PUT /api/v1/learning-paths/{pathId}` | ADMIN, TEACHER | `reason` + `version` | `:95-99`, `:124-136` |
| `GET /api/v1/learning-paths/{pathId}/revisions` | ADMIN, TEACHER | | `:138-142` |

### FE

- `FE/features/learning/path/`: `LearningPathView.tsx` (query key `['learning-path', studentId]`, prop `canEdit`, `:11-20`), `LearningPathEditor.tsx` (447 dòng), `RevisionHistory.tsx`, `StudentLearningPathPage.tsx`, test `LearningPathEditor.test.tsx`.
- Trình sửa **gắn cứng** vào `createLearningPath`/`updateLearningPath` trong `useMutation`, luôn mở hộp lý do khi sửa, id tạm `ms-new*`/`top-new*` → `undefined` — `LearningPathEditor.tsx:59-100`. Không gửi `status` chặng.
- API client: `FE/lib/api/learning.ts:39-60` (types), `:165-212` (fetch/create/update/revisions). MSW: `FE/mocks/handlers/learning.ts:45`, `:193`.
- Route: học viên `/student/learning-path` (`FE/app/router.tsx:156`, menu `FE/app/AppLayout.tsx:50`) → `LearningPathView canEdit={false}` (`StudentLearningPathPage.tsx`). GV/giáo vụ: tab "path" trong `StudentProfilePage` (`/teacher/students/:id`, `/admin/students/:id` — `router.tsx:101,134`), `canEdit = isAdmin || isTeacher` (`FE/features/catalog/profiles/StudentProfilePage.tsx:38-40,336`).
- Danh sách học viên của GV: `/teacher/students` → `StudentsListPage` lấy dữ liệu từ `fetchStudents` của **catalog** (`FE/features/catalog/profiles/StudentsListPage.tsx:5,17-20`).

## 2. Chẩn đoán 002

### Tính toán (`L/test/scoring/`)

- `Diagnosis.evaluate` — hàm thuần: mức kỹ năng/mức tổng theo `levelPassRatio`, loại kiến thức, chủ đề (sai khi không trọn điểm, yếu khi `total ≥ minQuestions` và sai ≥ `weakTopicRatio`), sắp theo tỷ lệ sai giảm dần → wrong ↓ → total ↓ → topicId — `L/test/scoring/Diagnosis.java:85-198`. Mức từ vựng `vocabLevel` A1…ABOVE_B2 / BELOW_A1 / null khi không hiển thị từ nào — `:204-227`.
- Danh sách kỹ năng chỉ gồm kỹ năng **có câu** trong bài (EnumMap theo item) — `:89-104`. "Chưa đánh giá" = kỹ năng không có dòng.
- `DiagnosisProperties` `app.placement.diagnosis.*` (0.70 / 0.50 / 2 / 0.90), validate khi khởi động — `L/test/scoring/DiagnosisProperties.java:20-37`. Đây là mẫu cấu hình cho các tham số FR-P08.
- Enum: `Skill` LISTENING/SPEAKING/READING/WRITING/GRAMMAR_VOCAB (`L/test/authoring/Skill.java:4-10`), `Knowledge` GRAMMAR/VOCAB/COMPREHENSION (`L/test/authoring/Knowledge.java:7-11`), `VocabLevel` A1…ABOVE_B2 (`L/test/vocab/VocabLevel.java:6-12`).

### Bảng lưu kết quả

| Bảng | Cột chính | Nguồn |
|---|---|---|
| `test_attempt` | `source` PLACEMENT/ASSIGNMENT (CHECK gắn `assignment_id`), `status` IN_PROGRESS/AWAITING_GRADING/COMPLETED, `submitted_at`, `overall_cefr`, `vocab_level` | `MIG/V202611191230__learning_test_attempts.sql:8-39` |
| `test_attempt_skill` | `(attempt_id, skill)` unique, `earned`, `max`, `pending`, `cefr` (null khi pending) | `:79-91` |
| `test_attempt_knowledge` | `(attempt_id, knowledge)` unique, `earned`, `max` — chú thích "chẩn đoán có cấu trúc cho feature 003" | `:93-102` |
| `test_attempt_topic` | `(attempt_id, topic_id)` unique, `wrong`, `total`, `weak`; **không lưu tên chủ đề**, không FK | `:104-113` |
| `attempt_unknown_word` | `word`, `cefr` A1…ABOVE_B2, `marked_after_submit` | `:116-127` |
| `test_topic` | `name`, `active` (không xóa cứng, chỉ ngừng dùng); `TestTopic.rename()` tồn tại | `MIG/V202611251010__learning_question_labels.sql:11-20`; `L/test/topic/TestTopic.java:30` |

Ghi: `AttemptResultWriter.write` upsert skill/knowledge/topic bằng một câu SQL CTE, chạy lại mỗi lần chấm — `L/test/delivery/AttemptResultWriter.java:30-133`.

### Điểm "chấm xong toàn bộ"

| Tình huống | Điểm phát | Payload |
|---|---|---|
| Nộp tay / tự nộp (job `AutoSubmitJob.java:35`, mở lại lượt quá hạn) không còn tự luận chờ | `AttemptService.doSubmit` → `markSubmitted` (đặt AWAITING_GRADING) → `applyResult` trả `true` → publish `TestAttemptCompleted(hadEssay=false)` | `L/test/delivery/AttemptService.java:547-562`; `TestAttempt.java:117-125,134-151` |
| Chấm câu tự luận cuối | `AttemptService.grade` → `TestAttemptCompleted(hadEssay=true)` | `AttemptService.java:444-486` |
| Chấm lại lượt đã COMPLETED, điểm đổi | `TestAttemptResultUpdated(attemptId, studentId, source, updatedAt)` | `AttemptService.java:470-491` |
| Đánh dấu từ không hiểu **sau khi nộp/hoàn tất** | **Không phát event**; ghi `attempt_unknown_word` + `changeVocabLevel` | `AttemptService.java:379-421`, `TestAttempt.java:153-155` |

- Payload `source` là `String` (`"PLACEMENT"`/`"ASSIGNMENT"`) — `BE/learning/LearningEvents.java:26-35`. Chỉ một vị trí publish mỗi event (grep).
- Phân biệt lượt test đầu vào: `AttemptSource.PLACEMENT` (tạo bởi `createPlacement`, `AttemptService.java:148-153`) vs `ASSIGNMENT` (`:159-165`). Bài mục đích PLACEMENT/BOTH được **giao** vẫn là `ASSIGNMENT` → theo FR-P01 không sinh nháp.
- Chấm tay lượt PLACEMENT chỉ giáo vụ hoặc người được giao chấm — `L/test/grading/GradingService.java:230-240`.

### Đọc lại kết quả đã lưu

- `AttemptService.result(attempt, staffViewer)` (private) dựng `Outcome.stored(skills, knowledge, topics)` + tên chủ đề + từ đánh dấu → `ResultView` — `AttemptService.java:229-252`; public `staffResult(attempt)` (`:224-227`), người gọi tự kiểm quyền.
- `ResultView.DiagnosisView(knowledge, weakTopics(name, wrong, total), vocabLevel, vocabCorrect, unknownWords)` chỉ có với PLACEMENT — `L/test/delivery/ResultView.java:57-73`; `ResultAssembler.java:184-209`. Từ đánh dấu sắp theo mức rồi chữ — `ResultAssembler.java:237-247`.
- Tên chủ đề yếu lấy **tên hiện tại** từ `test_topic` (`AttemptService.java:636-647`); chủ đề không còn trong danh mục bị lọc khỏi weakTopics (`ResultAssembler.java:198`).
- `ResultView` còn mang `answers`, `paper` (đề) — nặng hơn mức cần cho 003.
- Lượt đầu vào gần nhất: `findLatestSubmittedPlacement` = `submittedAt is not null`, **gồm cả AWAITING_GRADING** — `L/test/delivery/TestAttemptRepository.java:35-48`. Chưa có query "PLACEMENT + COMPLETED gần nhất".
- `PlacementService` (`L/test/placement/PlacementService.java:88-180`): info/start/grantRetake; không liên quan kết quả.

## 3. Thông báo trong hệ thống

- Mẫu: `notification/internal/LearningNotificationListener` nghe `LearningEvents.*` bằng `@ApplicationModuleListener` (async sau commit, có event publication registry), lấy người nhận qua `UserDirectory`, gọi `DispatchService.notify(dedupeKey, userId, email, subject, template, model, InApp(type, title, body, link, aboutStudentId))` — `BE/notification/internal/LearningNotificationListener.java:29-53, 142-175`.
- Ví dụ learning → notification: `TestAttemptCompleted` → `TEST_RESULT_READY` cho học viên, link `/student/attempts/{id}/result`, dedupe `attempt:{id}:completed` — `:142-175`; `AssignmentSubmitted` báo GV kèm `aboutStudentId` (`:100-105`).
- Gửi giáo vụ: lặp `userDirectory.findAdmins()` (`CatalogNotificationListener.java:52`).
- **`DispatchService.notify` luôn tạo bản ghi email và gửi** (`DispatchService.java:95-118`); không có đường "chỉ trong hệ thống" — `new Notification(...)` chỉ xuất hiện ở `DispatchService.java:110`. A-6 (chỉ in-app) cần API mới trong module notification.
- `aboutStudentId` để `NotificationAnonymizationListener` xóa thông báo GV/admin nhắc tới học viên — `DispatchService.java:51-53,105-107`; `NotificationAnonymizationListener.java:25-30`.

## 4. Giáo viên phụ trách và quyền

- `EnrollmentApi.isAssigned(teacherId, studentId)`: có ghi danh PENDING_PAYMENT/ACTIVE/EXHAUSTED/EXPIRED — `BE/catalog/EnrollmentApi.java:60-61`; impl `catalog/internal/enrollment/EnrollmentApiImpl.java:146-149`, `Enrollment.java:37-42`.
- `findAssignedTeacherIds(studentId)` trả `List<UUID>` (0..1 nhờ bất biến FR-S32) — `EnrollmentApi.java:23-24`; `findAssignedStudentIds(teacherId)` — `:20-21`. Bất biến kiểm ở EnrollmentService, migration chỉ chặn dữ liệu cũ — `MIG/V202611251020__catalog_single_teacher_check.sql:1-3`.
- `StudentAccessGuard` (`L/StudentAccessGuard.java`): `requireRead` = ADMIN | STUDENT chính mình | TEACHER `isAssigned`, sai → 404 (`:28-38`); `requireWrite` = requireRead + học viên → **403** + `requireNotAnonymized` (`:40-46`).
- Đổi GV: `CatalogEvents.StudentTeacherChanged(changeId, studentId, fromTeacherId, toTeacherId, enrollments)` phát một lần mỗi lần đổi, `fromTeacherId` null khi phân công lần đầu — `BE/catalog/CatalogEvents.java:37-49`. Quyền theo `isAssigned` nên tự chuyển cho GV mới, không cần listener.
- SPI catalog → learning đã có tiền lệ: `catalog/GoalStatusProvider` dùng qua `ObjectProvider` trong `ProfileService` (`BE/catalog/GoalStatusProvider.java:12`, `catalog/internal/profile/ProfileService.java:41-49`).

## 5. Ẩn danh hóa (`StudentAnonymized`)

| Listener | Xóa/sửa | Nguồn |
|---|---|---|
| `ProfileAnonymizationListener` | xóa đánh giá năng lực, mục tiêu, **mọi** `learning_path` (chặng, chủ đề, revision theo CASCADE) | `L/ProfileAnonymizationListener.java:28-34` |
| `ReportAnonymizationListener` | xóa bài tập; phiếu: xóa điểm/nhận xét/chủ đề; feedback: xóa nhận xét | `L/ReportAnonymizationListener.java:34-39` |
| `TestAnonymizationListener` | ẩn danh câu trả lời, lượt; xóa `attempt_unknown_word`; hủy lần giao mở; **giữ** điểm, kỹ năng, chẩn đoán | `L/test/TestAnonymizationListener.java:12-17,40-46` |

## 6. Test hiện có

- IT base: `T/support/ApiTestSupport.java:35-39` (`@SpringBootTest`, `@AutoConfigureMockMvc`, `@Import(PostgresContainerConfig, TestClockConfig)`); container `postgres:16` reuse — `T/support/PostgresContainerConfig.java`. Dữ liệu bài đầu vào: `T/support/PlacementDrafts.java:12-44` (chủ đề cố định `TOPIC`). Chuỗi kế thừa cho lượt làm: `AttemptTestSupport extends TestAuthoringSupport` (`T/learning/AttemptTestSupport.java:16`).
- Event được kiểm bằng `@RecordApplicationEvents` + `ApplicationEvents` (`T/learning/GradingIT.java:22,57,124,205-224`).
- Path: `T/learning/LearningPathServiceTest.java` (unit Mockito, 7 test), `T/learning/LearningPathQueryCountIT.java` (2 test), `T/learning/LearningAccessIT.java` (quyền), FE `LearningPathEditor.test.tsx`.
- Diagnosis: `T/learning/internal/test/scoring/DiagnosisTest.java` (24 test), `DiagnosisPropertiesTest.java`; luồng: `GradingIT` (6 test, có chấm lại), `AttemptConcurrencyIT`, `AttemptClockIT`, `AttemptSubmitQueryCountIT`, `PlacementRetakeIT`.
- Ẩn danh: `T/privacy/AnonymizationIT.java`. Notification: `T/notification/internal/LearningNotificationListenerTest.java`. E2E: `frontend/e2e/self-signup-placement.spec.ts`, `placement-attempt.spec.ts`.

---

## Rủi ro cho 003

| # | Rủi ro | Căn cứ |
|---|---|---|
| R1 | Unique index ACTIVE không deferrable: duyệt (ARCHIVED cũ + DRAFT→ACTIVE) trong một transaction phải flush lưu trữ trước, nếu không vỡ index | `MIG/V6:50` |
| R2 | Thêm DRAFT vào `learning_path` cần migration ALTER CHECK + partial unique index mới; mọi chỗ đọc đều lọc `ACTIVE` nên ít ảnh hưởng, nhưng endpoint theo `pathId` (`PUT`, `revisions`) không lọc trạng thái — `update` chặn non-ACTIVE (`LearningPathService.java:83`), `revisions` thì không | `MIG/V6:44`; `LearningPathController.java:138-142` |
| R3 | `created_by` NOT NULL: bản nháp sinh tự động không có người thao tác | `MIG/V6:42` |
| R4 | `PathRevision.reason` NOT NULL — dòng lịch sử "duyệt" khi chưa có lộ trình cũ cần văn bản lý do mặc định | `MIG/V6:84` |
| R5 | Học viên đọc qua `requireRead` → nếu endpoint nháp dùng guard chung, học viên đọc được hoặc nhận 403 (lộ sự tồn tại) thay vì 404 | `StudentAccessGuard.java:28-46` |
| R6 | Từ đánh dấu sau khi hoàn tất đổi `vocab_level`/danh sách từ **không phát event** → bản nháp tự sinh có thể lệch kết quả hiện tại; "sinh lại" cho kết quả khác (vẫn tất định theo dữ liệu tại thời điểm) | `AttemptService.java:379-421` |
| R7 | Tên chủ đề không lưu trong kết quả; đổi tên `test_topic` làm đổi tên khi sinh lại; spec giả định "tên đã lưu trong kết quả" | `MIG/...attempts.sql:104-113`; `TestTopic.java:30` |
| R8 | Hai cách sắp chủ đề: `Diagnosis` so nhân chéo, `Outcome.stored` chia 4 chữ số HALF_UP và không có tie-break `total` — thứ tự đọc lại có thể khác lúc chấm ở ca biên | `Diagnosis.java:174-196`; `ResultAssembler.java:50-60` |
| R9 | Không có đường thông báo chỉ in-app; dùng `notify` sẽ gửi email (trái A-6, tốn hạn mức Brevo) | `DispatchService.java:95-118` |
| R10 | Nhãn "Có lộ trình chờ duyệt" trên danh sách của catalog: catalog không được phụ thuộc learning (learning đã phụ thuộc catalog qua `EnrollmentApi`) → cần SPI kiểu `GoalStatusProvider` hoặc FE gọi endpoint learning riêng | `StudentsListPage.tsx:5`; `GoalStatusProvider.java:12` |
| R11 | Trình sửa FE gắn cứng create/update + hộp lý do; tái dùng cho nháp cần tách phần lưu ra prop | `LearningPathEditor.tsx:59-100` |
| R12 | Listener async: `TestAttemptCompleted` có thể đến trước/sau `TestAttemptResultUpdated`; listener chạy lại khi registry phát lại → cần idempotent | `LearningEvents.java:26-35` |

## Điểm plan phải tính đến

- **Lưu bản nháp**: hai lựa chọn chính —
  (a) thêm `DRAFT` vào `learning_path.status` + cột nguồn/`source_attempt_id`/`approved_by`/`approved_at`, unique partial `WHERE status='DRAFT'`; duyệt = đổi trạng thái tại chỗ (giữ id chặng/chủ đề), tái dùng `apply()`, `@Version`, CASCADE xóa khi ẩn danh (`LearningPathRepository.deleteByStudent` đã xóa mọi trạng thái).
  (b) bảng nháp riêng (JSON hoặc cây riêng) rồi copy sang `LearningPath` khi duyệt — cô lập hơn nhưng nhân đôi mô hình và cần thêm xóa khi ẩn danh.
  Plan phải chọn và nêu cách chặn nháp lọt vào `revisions`/`SessionReportService`/`ProgressService`.
- **Lưu trữ lộ trình cũ**: transition ACTIVE→ARCHIVED là code mới; thêm API đọc lộ trình đã lưu trữ (FR-P13 "vẫn xem được").
- **Kích hoạt sinh**: listener trong learning nghe `TestAttemptCompleted` lọc `source == "PLACEMENT"`; đọc kết quả từ bảng đã lưu (nên có query/DTO gọn riêng thay vì `ResultView` đầy đủ); hàm sinh thuần (như `Diagnosis`) để unit test ≥8 ca SC-P02; tham số qua `@ConfigurationProperties` có validate (mẫu `DiagnosisProperties`).
- **Idempotency**: khóa theo `source_attempt_id` (không sinh lại nếu nháp hiện tại đã từ đúng lượt đó); lượt cũ hoàn tất muộn (tự luận chấm sau khi đã có lượt mới hơn) không được đè nháp của lượt mới hơn — so `submitted_at`.
- **`TestAttemptResultUpdated`**: quyết định có sinh lại/không (spec không nói) — xem OQ-1.
- **Quyền**: guard riêng cho nháp: ADMIN | TEACHER `isAssigned`; học viên → 404; ghi kèm `requireNotAnonymized`.
- **Nháp chưa có giáo viên**: người nhận = `findAssignedTeacherIds` (0..1) + `findAdmins()`.
- **Thông báo**: thêm API in-app-only ở notification (hoặc template email + chấp nhận email); event mới trong `LearningEvents` (vd. `PathDraftGenerated`, `PathDraftReplaced`, `LearningPathApproved`); đặt `aboutStudentId`.
- **Sinh lại**: query mới "PLACEMENT + COMPLETED gần nhất" (không dùng `findLatestSubmittedPlacement`).
- **FE**: màn nháp dùng lại cây của `LearningPathEditor` (tách callback lưu, bỏ hộp lý do khi nháp, hộp lý do khi duyệt đè), panel tóm tắt chẩn đoán, chỉ dấu trên `StudentProfilePage` và `StudentsListPage`; MSW handler mới.
- **Migration**: chỉ thêm file mới (không sửa V6 — constitution "MUST NOT sửa migration đã merge").

## Open questions

1. OQ-1: Chấm lại lượt đã COMPLETED (`TestAttemptResultUpdated`) có sinh lại/thay bản nháp chưa duyệt không? Spec chỉ nói "kết quả mới chấm xong".
2. OQ-2: Từ đánh dấu sau khi hoàn tất (không có event) — bản nháp dùng ảnh chụp lúc sinh, hay sinh lại khi học viên đánh dấu thêm?
3. OQ-3: "Kỹ năng" trong FR-P06 có gồm `GRAMMAR_VOCAB` không (enum có 5 giá trị)? Tên hiển thị tiếng Việt của từng kỹ năng/loại kiến thức lấy từ đâu?
4. OQ-4: Tên chủ đề yếu: dùng tên hiện tại của `test_topic` hay cần chụp tên vào bản nháp/kết quả lúc sinh (spec nói "tên đã lưu trong kết quả" nhưng kết quả không lưu tên)?
5. OQ-5: `created_by` của nháp tự sinh là gì (null cho phép, id hệ thống, hay người duyệt)?
6. OQ-6: Lý do ghi vào lịch sử khi duyệt lần đầu (không có lộ trình cũ) — văn bản cố định?
7. OQ-7: Có chấp nhận gửi email kèm thông báo (dùng `DispatchService.notify` sẵn) hay bắt buộc thêm API in-app-only theo A-6?
8. OQ-8: Học viên mở thẳng đường dẫn nháp: trả 404 (như guard cho người lạ) hay 403?
9. OQ-9: Lượt PLACEMENT cũ hoàn tất muộn hơn lượt mới (tự luận chấm chậm) có được thay bản nháp của lượt mới hơn không?
