# Tasks: Sinh bản nháp lộ trình học theo luật từ kết quả test đầu vào

**Input**: `specs/003-rule-based-learning-path/` — plan.md, spec.md, research.md (R-01…R-11), data-model.md, contracts/rest-api.md, quickstart.md, aidlc/unit-of-work.md (U1–U5), aidlc/nfr.md

**Tests**: bắt buộc theo constitution IV (bộ sinh là logic trọng yếu → test bảng ca viết **trước**; IT Testcontainers cho kích hoạt, idempotency, duyệt, quyền).

Viết tắt: `BE` = `backend/src/main/java/com/englishplatform`, `L` = `BE/learning/internal`, `TB` = `backend/src/test/java/com/englishplatform`, `FE` = `frontend/src`. Mỗi task ghi unit ở cuối `(U#)`.

## Format: `[ID] [P?] [Story] Description`

---

## Phase 1: Setup

- [x] T001 Thêm khối cấu hình `app.learning.path-draft` vào `backend/src/main/resources/application.yml`: `max-weak-topics: 10` (1–50), `max-words-per-item: 30` (1–200), `knowledge-reinforce-ratio: 0.50` (khoảng (0, 1]) (U1)

---

## Phase 2: Foundational (U1 — chặn mọi story)

- [x] T002 Migration `backend/src/main/resources/db/migration/V202611301000__learning_path_draft.sql`: đổi CHECK `status` thành ∈ {`DRAFT`,`ACTIVE`,`ARCHIVED`}; `created_by` DROP NOT NULL; thêm `source VARCHAR(20) NOT NULL DEFAULT 'TEACHER' CHECK (source IN ('TEACHER','PLACEMENT'))`, `source_attempt_id UUID`, `source_submitted_at TIMESTAMPTZ`, `diagnosis_snapshot JSONB`, `approved_by UUID`, `approved_at TIMESTAMPTZ`, `archived_at TIMESTAMPTZ`; CHECK `source <> 'PLACEMENT' OR (source_attempt_id IS NOT NULL AND diagnosis_snapshot IS NOT NULL)`; `CREATE UNIQUE INDEX learning_path_one_draft_uq ON learning_path (student_id) WHERE status = 'DRAFT'`. Không sửa V6 (U1)
- [x] T003 [P] `L/path/draft/DiagnosisSnapshot.java`: record theo data-model.md (`attemptId, submittedAt, overallCefr, skills[{skill,cefr,earned,max}], notAssessed[Skill], knowledge[{knowledge,earned,max}], weakTopics[{topicId,name,wrong,total}], vocabLevel, unknownWords[{word,level}]`), tuần tự JSON bằng Jackson; không chứa câu hỏi/đáp án/câu trả lời (U1)
- [x] T004 `L/path/LearningPath.java`: thêm `Status.DRAFT`; trường `source` (enum `Source { TEACHER, PLACEMENT }`), `sourceAttemptId`, `sourceSubmittedAt`, `diagnosisSnapshot` (JSONB, `@JdbcTypeCode(SqlTypes.JSON)`), `approvedBy`, `approvedAt`, `archivedAt`; `createdBy` cho phép null; factory `draftFromPlacement(studentId, createdBy|null, PathSpec, DiagnosisSnapshot)`; `approve(actorId, Instant)` (chỉ từ DRAFT), `archive(Instant)` (chỉ từ ACTIVE); giữ hành vi `apply()` hiện có (U1)
- [x] T005 `L/path/LearningPathRepository.java`: `findByStudentIdAndStatus` dùng được cho DRAFT; thêm `findByStudentIdAndStatusOrderByArchivedAtDesc` (ARCHIVED) và truy vấn danh sách nháp theo tập studentId / tất cả (U1)
- [x] T006 `L/path/LearningPathService.java`: `revisions(pathId)` trả 404 khi path là DRAFT (REL-05); thêm `archived(actor, studentId)` dùng `guard.requireRead` (U1)
- [x] T007 [P] `L/test/scoring/Diagnosis.java`: tách comparator chủ đề (tỷ lệ sai giảm bằng nhân chéo → wrong ↓ → total ↓ → topicId) thành hằng `TOPIC_ORDER` package-public/ public static để reader dùng chung; `DiagnosisTest` vẫn xanh (U1)
- [x] T008 `L/test/delivery/PlacementDiagnosisReader.java` (+ query trong `TestAttemptRepository`): `snapshot(attemptId)` đọc `test_attempt` (overall_cefr, vocab_level, submitted_at, source, status), `test_attempt_skill` (kỹ năng có câu; kỹ năng không có dòng → `notAssessed`, thứ tự enum `Skill`), `test_attempt_knowledge`, `test_attempt_topic` WHERE weak + tên hiện tại của `test_topic` (bỏ chủ đề không còn tên), sắp bằng `Diagnosis.TOPIC_ORDER`, `attempt_unknown_word` (word, cefr); `latestCompletedPlacement(studentId)` = source PLACEMENT, status COMPLETED, chưa hủy, `submitted_at` mới nhất. Số câu SQL cố định, không phụ thuộc số chủ đề/từ (PERF-03) (U1)
- [x] T009 [P] `BE/shared/web/ErrorCode.java`: thêm `PATH_DRAFT_EXISTS` (409, "Học viên đang có bản nháp lộ trình; xác nhận để thay bản nháp"), `NO_PLACEMENT_RESULT` (422, "Học viên chưa có kết quả test đầu vào đã chấm xong"), `PATH_DRAFT_EMPTY` (422, "Bản nháp chưa có chặng nào, chưa thể duyệt") (U1)
- [x] T010 [P] `BE/learning/LearningEvents.java`: thêm `PathDraftReady(UUID pathId, UUID studentId, UUID teacherId /*nullable*/, UUID attemptId, boolean replaced)` và `LearningPathApproved(UUID pathId, UUID studentId)`; cập nhật `specs/002-self-signup-placement-test/contracts/events-and-ports.md` nếu file đó là nơi liệt kê event (U1)
- [x] T011 `L/path/draft/PathDraftAccess.java`: `require(actor, studentId)` = ADMIN, hoặc TEACHER có `EnrollmentApi.isAssigned(actor.id(), studentId)`; ngược lại (kể cả học viên chính chủ) → `BusinessException(NOT_FOUND)`; `requireWrite` thêm `UserDirectory.requireNotAnonymized` (U1)
- [x] T012 `L/web/PathDraftController.java`: `GET /api/v1/students/{studentId}/path-draft` (`@PreAuthorize("isAuthenticated()")` + `PathDraftAccess` để học viên nhận 404, không phải 403 — review-U1 F1) trả `DraftState { draft|null, latestPlacement|null, hasActivePath }` theo contracts/rest-api.md; `DraftDto` gồm `diagnosis` (snapshot) và milestones dạng `PathDto` (U1)
- [x] T013 [P] `L/web/LearningPathController.java`: `PathDto` thêm `source`, `sourceSubmittedAt`, `approvedAt`, `approvedBy`, `archivedAt` (U1)
- [x] T014 IT `TB/learning/PathDraftFoundationIT.java` (extends `ApiTestSupport`): migration chạy; GET path-draft: giáo vụ và GV phụ trách 200 (`draft=null`), học viên chính chủ 404, GV khác 404; revisions của path DRAFT → 404; reader trả snapshot đúng cho một lượt mẫu (dùng `PlacementDrafts`/`AttemptTestSupport`) và không có trường đáp án (U1)
- [x] T015 [P] FE `FE/lib/api/learning.ts`: type `DraftDto`, `DraftState`, `DraftListItem`, `DiagnosisSnapshot`, `PathDto` thêm trường nguồn; hàm `fetchPathDraft`, `regeneratePathDraft(studentId, replace)`, `updatePathDraft(pathId, spec, version)`, `approvePathDraft(pathId, version, reason?)`, `discardPathDraft(pathId, version)`, `fetchPathDrafts()`, `fetchArchivedPaths(studentId)`; thông điệp 3 mã lỗi mới trong bảng lỗi FE (U1)
- [x] T016 [P] FE `FE/mocks/handlers/learning.ts`: MSW cho mọi endpoint của contracts/rest-api.md, dữ liệu mẫu nháp 3 chặng + snapshot, đủ nhánh lỗi 404/409/422 (U1)

**Checkpoint**: nền xong — U2 và U4 chạy song song.

---

## Phase 3: User Story 1 — Tự sinh bản nháp (P1) 🎯 MVP (U2)

**Goal**: lượt test đầu vào chấm xong → nháp đúng luật xuất hiện ≤ 1 phút; GV + giáo vụ được báo; học viên không thấy.

**Independent Test**: lượt mẫu A2, 2 chủ đề yếu, vocab A2, 12 từ đánh dấu → nháp đúng FR-P03–P07; học viên GET → 404.

### Tests (viết trước, phải đỏ trước khi code)

- [x] T017 [US1] Unit bảng ca `TB/learning/internal/path/draft/PathDraftGeneratorTest.java` — tối thiểu 10 ca (SC-P02): (1) mẫu chuẩn A2 + 2 chủ đề yếu + vocab A2 + từ ở A1/B1 → 3 chặng đúng tên/thứ tự/objective; (2) không chủ đề yếu → bỏ chặng 1; (3) vocabLevel null → bỏ chặng 2; (4) BELOW_A1 → mục tiêu A1; (5) C2 → "Duy trì và củng cố mức C2"; (6) mọi chặng rỗng → chặng "Lên mức Y" + mục "Mục tiêu học tập (giáo viên điền)"; (7) kỹ năng chưa đánh giá (SPEAKING) → "Đánh giá kỹ năng Nói trong buổi học đầu"; (8) loại kiến thức < 0.50 → "Củng cố <loại>" cuối chặng 3, đúng 0.50 thì không; (9) 12 chủ đề yếu với max 10 → 10 mục đúng thứ tự; 35 từ một mức với max 30 → 30 từ theo chữ cái; (10) vocab B2 và ABOVE_B2 → M = "trên B2"; không mức nào có từ → "Mở rộng từ vựng mức M"; (11) gọi 2 lần cùng snapshot → `PathSpec` bằng nhau (tất định); kỹ năng cùng mức sắp theo enum (U2)
- [x] T018 [P] [US1] Unit `TB/learning/internal/path/draft/PathDraftPropertiesTest.java`: giá trị ngoài khoảng làm khởi động thất bại (theo mẫu `DiagnosisPropertiesTest`) (U2)

### Implementation

- [x] T019 [P] [US1] `L/path/draft/PathDraftProperties.java`: `@ConfigurationProperties("app.learning.path-draft")` + `@Validated`, ràng buộc như T001 (U2)
- [x] T020 [US1] `L/path/draft/PathDraftGenerator.java`: hàm thuần `PathSpec generate(DiagnosisSnapshot, PathDraftProperties)` theo bảng luật data-model.md; nhãn tiếng Việt: kỹ năng Nghe/Nói/Đọc/Viết/"Ngữ pháp và từ vựng" (khớp `frontend/src/features/tests/shared/labels.ts`), loại Ngữ pháp/Từ vựng/Hiểu nghĩa, "Dưới A1", "trên B2"; objective chủ đề "Sai x/y câu ở test đầu vào; ôn và luyện đến khi làm đúng ổn định"; mọi chặng/mục PLANNED, `targetDate = null`; làm T017 xanh (U2)
- [x] T021 [US1] `L/path/draft/PathDraftService.java` — `generateFromAttempt(attemptId, actorId|null)`: đọc snapshot (T008); bỏ qua khi học viên đã ẩn danh, lộ trình mọi trạng thái cùng `source_attempt_id` (review-U2 F6), nháp hiện tại có `source_submitted_at` muộn hơn (OQ-9), hoặc ACTIVE đã duyệt từ đúng lượt; nếu có nháp cũ: xóa + `flush` rồi tạo mới (unique index không deferrable); lưu `draftFromPlacement`; phát `PathDraftReady(pathId, studentId, teacherId từ EnrollmentApi.findAssignedTeacherIds (0..1), attemptId, replaced)` (U2)
- [x] T022 [US1] `L/path/draft/PathDraftListener.java`: `@ApplicationModuleListener` cho `TestAttemptCompleted` có `source == "PLACEMENT"` → gọi `generateFromAttempt` trong `REQUIRES_NEW`; vi phạm `learning_path_one_draft_uq` → thử lại đúng 1 lần (P-1). Không nghe `TestAttemptResultUpdated` (M-1) (U2)
- [x] T023 [P] [US1] `BE/notification/internal/LearningNotificationListener.java`: handler `PathDraftReady` → `DispatchService.notify` cho giáo viên (nếu `teacherId` khác null) và mọi `findAdmins()`; `aboutStudentId = studentId`; link `/teacher/students/{id}?tab=path` / `/admin/students/{id}?tab=path`; tiêu đề "Có bản nháp lộ trình cho <tên học viên>" (thêm "(đã thay bản cũ)" khi `replaced`); dedupe `path-draft:{pathId}:{userId}`; template `backend/src/main/resources/templates/email/path-draft-ready.html` theo mẫu `test-result-ready.html`; email không ghi ngày — P-4 chỉ áp cho lý do/email duyệt ở U3 (review-U2 F6) (U2)
- [x] T024 [US1] P-2: `TB/learning/AttemptSubmitQueryCountIT.java` thêm `@MockitoBean PathDraftListener` để đếm SQL không bị listener async làm nhiễu (U2)
- [x] T025 [US1] IT `TB/learning/PathDraftGenerationIT.java` (`@RecordApplicationEvents`): (a) nộp lượt PLACEMENT toàn trắc nghiệm → có DRAFT trong ≤ 5 s, thông báo `PATH_DRAFT_READY` có trong bảng `notification` (review-U2 F6), nội dung khớp luật; (b) lượt có tự luận: nộp → chưa có nháp; chấm câu cuối → có nháp; (c) phát lại cùng event → không tạo thêm, không phát thêm `PathDraftReady` (REL-01); (d) lượt mới hơn → thay nháp, `replaced=true`; lượt cũ hoàn tất muộn → không đè (OQ-9); (e) lượt ASSIGNMENT → không sinh; (f) `TestAttemptResultUpdated` → không sinh lại; (g) học viên GET path-draft → 404, GET learning-path vẫn như cũ; (h) ẩn danh học viên → nháp bị xóa (PRIV-01) (U2)
- [x] T026 [P] [US1] Unit `TB/notification/internal/LearningNotificationListenerTest.java`: thêm ca `PathDraftReady` có/không teacherId, `replaced` đổi tiêu đề, học viên không nhận (U2)

**Checkpoint**: US1 chạy độc lập (nháp xem được qua GET của U1).

---

## Phase 4: User Story 2 — Giáo viên xem, sửa, duyệt (P1) (U3 BE + U4 FE)

**Goal**: GV/giáo vụ sửa nháp không lý do, duyệt → ACTIVE (lộ trình cũ → ARCHIVED kèm lý do), học viên nhận thông báo và thấy lộ trình.

**Independent Test**: với nháp sẵn, GV sửa một mục, đặt mốc, duyệt → học viên thấy lộ trình có dòng nguồn; lịch sử có dòng duyệt.

### Tests

- [x] T027 [US2] IT `TB/learning/PathDraftApprovalIT.java`: (a) PUT nháp đúng version → 200, không tạo `path_revision`; sai version → 409; nháp đã bị thay → 404; (b) duyệt khi chưa có ACTIVE → ACTIVE, `approved_by/at` đúng, 1 `path_revision` reason "Duyệt lộ trình lập từ test đầu vào ngày dd/MM/yyyy" (giờ VN); (c) có ACTIVE: thiếu reason → 400 `VALIDATION_FAILED` field `reason`; có reason → cũ ARCHIVED + `archived_at`, nháp ACTIVE, không vỡ unique index; (d) nháp không chặng → 422 `PATH_DRAFT_EMPTY`; (e) hai lần duyệt chen nhau → một thành công, một 409; (f) `LearningPathApproved` phát; GET archived trả lộ trình cũ cho học viên chính chủ (U3)

### Implementation BE (U3)

- [x] T028 [US2] `PathDraftService.update(actor, pathId, PathSpec, version)`: `PathDraftAccess.requireWrite`; chỉ DRAFT (khác/không có → 404); so version → 409; `apply(spec)` + `OPTIMISTIC_FORCE_INCREMENT` như `LearningPathService.update`; xóa topic bị bỏ; **không** ghi `PathRevision` (U3)
- [x] T029 [US2] `PathDraftService.approve(actor, pathId, version, reason)`: chỉ DRAFT; version; không chặng → `PATH_DRAFT_EMPTY`; có ACTIVE → reason bắt buộc (trim, không rỗng), `archive(now)` + **flush** trước; `approve(actor, now)`; ghi `PathRevision(reason = lý do nhập hoặc mặc định, summary "Duyệt bản nháp từ test đầu vào" [+ "; lưu trữ lộ trình \"<tên cũ>\""])`; bắt `DataIntegrityViolationException` → 409 `CONCURRENT_MODIFICATION`; phát `LearningPathApproved` (U3)
- [x] T030 [US2] `PathDraftController`: `PUT /api/v1/path-drafts/{pathId}` `{spec, version}` → `DraftDto`; `POST /api/v1/path-drafts/{pathId}/approve` `{version, reason?}` → `PathDto` (U3)
- [x] T031 [P] [US2] `LearningPathController`: `GET /api/v1/students/{studentId}/learning-paths/archived` → `PathDto[]` mới lưu trữ trước (`requireRead`) (U3)
- [x] T032 [P] [US2] `LearningNotificationListener`: handler `LearningPathApproved` → học viên, "Lộ trình học của bạn đã sẵn sàng", link `/student/learning-path`, dedupe `path:{pathId}:approved`; template `templates/email/learning-path-approved.html`; unit test thêm ca (U3)

### Implementation FE (U4)

- [x] T033 [US2] `FE/features/learning/path/LearningPathEditor.tsx`: tách phần lưu thành prop `onSave(spec) => Promise<void>` và `askReason: boolean`; lộ trình 001 giữ hành vi cũ (tạo/sửa + hộp lý do); `LearningPathEditor.test.tsx` vẫn xanh (U4)
- [x] T034 [US2] `FE/features/learning/path/draft/DiagnosisSummary.tsx`: hiện mức tổng, mức từng kỹ năng ("Chưa đánh giá"), chủ đề yếu (sai/tổng), mức từ vựng, ngày làm test (giờ VN); không icon trang trí (U4)
- [x] T035 [US2] `FE/features/learning/path/draft/PathDraftPanel.tsx`: nhãn "Bản nháp — học viên chưa thấy", `DiagnosisSummary` + editor (`askReason=false`, `onSave=updatePathDraft`), nút **Duyệt** (hộp lý do bắt buộc khi `hasActivePath`), xử lý 404/409 cùng thông điệp "Bản nháp vừa thay đổi, vui lòng tải lại" (P-3) (U4)
- [x] T036 [US2] `FE/features/catalog/profiles/StudentProfilePage.tsx`: tab Lộ trình (đọc `?tab=path`) hiện `PathDraftPanel` phía trên lộ trình đang dùng khi có nháp (chỉ ADMIN/TEACHER) (U4)
- [x] T037 [P] [US2] `FE/features/learning/path/StudentLearningPathPage.tsx` + `LearningPathView.tsx`: dòng "Lập từ kết quả test đầu vào ngày …" khi `source='PLACEMENT'`; `ArchivedPaths.tsx` danh sách gập, chỉ đọc — gắn trong `LearningPathView` nên học viên và GV/giáo vụ đều thấy (review-U4 F9) (U4)
- [x] T038 [P] [US2] `FE/features/catalog/profiles/StudentsListPage.tsx`: nhãn "Có lộ trình chờ duyệt" ghép từ `fetchPathDrafts()` (FR-P17) (U4)
- [x] T039 [US2] Vitest `FE/features/learning/path/draft/PathDraftPanel.test.tsx`: hiện tóm tắt; lưu không hỏi lý do; duyệt khi có/không lộ trình cũ; 409/404 → thông điệp tải lại; học viên không render panel (U4)

---

## Phase 5: User Story 3 — Bỏ và sinh lại (P2) (U3 BE + U4 FE)

**Goal**: bỏ nháp không ảnh hưởng lộ trình đang dùng; sinh lại từ kết quả gần nhất có xác nhận.

**Independent Test**: bỏ nháp → ACTIVE giữ nguyên; sinh lại → nháp giống lần đầu.

- [x] T040 [US3] IT `TB/learning/PathDraftRegenerateIT.java`: DELETE đúng version → 204, ACTIVE không đổi, sai version → 409; POST path-draft không có nháp → 201 (`created_by` = người bấm) giống nháp tự sinh cùng lượt; có nháp + `replace=false` → 409 `PATH_DRAFT_EXISTS`; `replace=true` → thay; chưa có lượt COMPLETED (chỉ AWAITING_GRADING; 002 không có trạng thái hủy lượt — review-U1 F2) → 422 `NO_PLACEMENT_RESULT`; hai POST chen nhau → một 201, một 409 (P-1); `GET /path-drafts`: giáo vụ thấy tất cả, GV chỉ học viên mình (U3)
- [x] T041 [US3] `PathDraftService.discard(actor, pathId, version)`, `regenerate(actor, studentId, replace)` (dùng `latestCompletedPlacement`, bắt `DataIntegrityViolationException` → `PATH_DRAFT_EXISTS`), `list(actor)` (ADMIN tất cả; TEACHER theo `EnrollmentApi.findAssignedStudentIds`) (U3)
- [x] T042 [US3] `PathDraftController` (endpoint theo học viên/pathId: `isAuthenticated()` + `PathDraftAccess`; `GET /path-drafts`: `hasAnyRole('ADMIN','TEACHER')`): `DELETE /api/v1/path-drafts/{pathId}?version=`, `POST /api/v1/students/{studentId}/path-draft` `{replace}`, `GET /api/v1/path-drafts` (U3)
- [x] T043 [US3] `PathDraftPanel`: nút **Bỏ** (xác nhận), **Sinh lại** (cảnh báo mất chỉnh sửa khi đang có nháp; vô hiệu kèm giải thích khi `latestPlacement = null`); khi chưa có nháp mà có `latestPlacement` thì tab Lộ trình hiện nút "Sinh bản nháp từ test đầu vào"; thêm ca Vitest (U4)

---

## Phase 6: Polish & tích hợp (U5 + chung)

- [x] T044 [P] `TB/security/AuthorizationMatrixIT.java` (hoặc file ma trận hiện có): thêm 7 endpoint mới × vai trò (ADMIN, TEACHER phụ trách, TEACHER khác, STUDENT chính chủ, STUDENT khác, ẩn danh) — người không có quyền nhận 404/401 đúng contract (SC-P04) (U3)
- [x] T045 Chạy `./mvnw verify` (gồm `ModularityTests`) và `npm run lint && npm test && npm run build`; sửa đến khi xanh (U5) — BE verify xanh ở lượt U3 (464 unit + 382 IT); FE lint 0 lỗi, Vitest 426/426, build xanh (U5 2026-12-01)
- [x] T046 Playwright `frontend/e2e/self-signup-placement.spec.ts`: mở rộng tới giáo vụ phân công GV → GV thấy nhãn, duyệt nháp → học viên thấy lộ trình có dòng nguồn (U5) — 2/2 xanh trên stack local 2026-12-01
- [ ] T047 [P] Chạy lại `perf/placement-attempt.js` (nộp bài p95 < 500 ms không đổi, PERF-02), ghi `perf/results/` (U5) — 2026-12-08 chạy trên laptop: p95 998–1.210 ms, trượt (đã trượt từ 29/11, kịch bản không chạy tới code 003); đo lại trên VPS cùng T241 (002)
- [x] T048 [P] Cập nhật `specs/003-rule-based-learning-path/quickstart.md` theo lệnh thực tế; thêm 003 vào `notes/thong-tin-demo.md` / kịch bản demo nếu có mục lộ trình (U5)

---

## Dependencies & Execution Order

- Phase 1 → Phase 2 (U1) chặn tất cả.
- Sau U1: **U2** (T017–T026) ‖ **U4 phần US2** (T033–T039, chạy trên MSW).
- **U3** (T027–T032, T040–T042, T044) sau U2 (sinh lại dùng bộ sinh; IT duyệt cần nháp).
- T043 (FE US3) sau T035.
- **U5** (T045–T048) sau U3 + U4.

### Parallel

- U1: T003, T007, T009, T010, T013, T015, T016 song song (khác file).
- U2: T018, T019, T023, T026 song song sau khi có T017.
- U3/U4: T031, T032, T037, T038 song song.

## Implementation Strategy

1. **MVP** = U1 + U2: nháp tự sinh đúng luật, xem được qua API (chứng minh góp ý giảng viên).
2. U3 + U4: vòng duyệt đầy đủ, học viên thấy lộ trình.
3. U5: e2e + đo lại, sẵn sàng demo 10/12.
