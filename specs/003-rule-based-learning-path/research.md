# Research — 003 Sinh bản nháp lộ trình theo luật

Ngày 2026-11-30. Căn cứ: `spec.md` (gồm Clarifications 2026-11-30), `aidlc/reverse-engineering.md` (viết tắt RE), constitution 1.1.0. Không có mục NEEDS CLARIFICATION còn mở.

## R-01 Lưu bản nháp ở đâu

- **Decision**: thêm trạng thái `DRAFT` vào chính `learning_path` (cùng cây `milestone` → `topic`). Một nháp mỗi học viên bằng unique partial index `WHERE status = 'DRAFT'`. Duyệt = đổi trạng thái tại chỗ `DRAFT → ACTIVE`, giữ nguyên id chặng/mục.
- **Rationale**: tái dùng `LearningPath.apply()`, `@Version`, `PathSpec`, trình sửa FE và xóa khi ẩn danh (`deleteByStudent` xóa mọi trạng thái, RE §1). Mọi chỗ đọc lộ trình đều lọc `ACTIVE` (RE §1) nên nháp không lọt vào phiếu đánh giá hay % tiến độ.
- **Alternatives**: bảng nháp riêng (JSON hoặc cây riêng), copy khi duyệt → nhân đôi mô hình, thêm code ẩn danh hóa; loại.
- **Chặn rò rỉ**: `PUT /learning-paths/{id}` đã chặn khác `ACTIVE`; `GET /learning-paths/{id}/revisions` thêm kiểm: nháp → 404 (nháp không có lịch sử).

## R-02 Cột mới của `learning_path`

- `source` `TEACHER | PLACEMENT` (mặc định `TEACHER` cho dữ liệu cũ).
- `source_attempt_id` UUID, `source_submitted_at` TIMESTAMPTZ (so lượt mới/cũ, OQ-9), `diagnosis_snapshot` JSONB (bản chụp chẩn đoán lúc sinh, M-1, OQ-4).
- `approved_by` UUID, `approved_at` TIMESTAMPTZ, `archived_at` TIMESTAMPTZ.
- `created_by` bỏ NOT NULL: nháp tự sinh có `created_by = null` (OQ-5); nháp do người bấm "Sinh lại" ghi id người đó.
- CHECK `status` thêm `DRAFT`. Không sửa V6; migration mới `V202611301000__learning_path_draft.sql`.

## R-03 Bộ sinh

- **Decision**: hàm thuần `PathDraftGenerator.generate(DiagnosisSnapshot, PathDraftProperties) → PathSpec`, không I/O, như `Diagnosis` (RE §2). Unit test bảng ca ≥ 8 ca (SC-P02).
- Tham số `app.learning.path-draft.*`: `max-weak-topics=10`, `max-words-per-item=30`, `knowledge-reinforce-ratio=0.50`; `@ConfigurationProperties` có validate theo mẫu `DiagnosisProperties`.
- Nhãn tiếng Việt kỹ năng/loại kiến thức/mức nằm trong bộ sinh (hằng số), khớp nhãn FE hiện có: Nghe, Nói, Đọc, Viết, Ngữ pháp và từ vựng; Ngữ pháp, Từ vựng, Hiểu nghĩa; "Dưới A1", "trên B2".
- Thứ tự kỹ năng cùng mức: theo thứ tự enum `Skill` (tất định).

## R-04 Đọc kết quả chẩn đoán

- **Decision**: thêm `PlacementDiagnosisReader` trong `learning/internal/test/delivery` đọc thẳng các bảng đã lưu (`test_attempt`, `test_attempt_skill`, `test_attempt_knowledge`, `test_attempt_topic` + tên hiện tại của `test_topic`, `attempt_unknown_word`) → `DiagnosisSnapshot`. Không dùng `ResultView` (mang cả đề và câu trả lời, RE §2).
- Thứ tự chủ đề yếu: dùng **cùng comparator** với `Diagnosis` (tách thành hằng số dùng chung) để tránh lệch ca biên (RE R8).
- Query mới "lượt PLACEMENT, COMPLETED, nộp gần nhất" cho sinh lại (M-5; `test_attempt` của 002 không có trạng thái hủy nên điều kiện "chưa hủy" luôn đúng — review-U1 F2); không dùng `findLatestSubmittedPlacement` (gồm cả AWAITING_GRADING).
- Chủ đề đã bị xóa khỏi danh mục (không có tên) bị bỏ qua, như kết quả hiện tại.

## R-05 Kích hoạt và idempotency

- `PathDraftListener` (`@ApplicationModuleListener`, trong learning) nghe `TestAttemptCompleted` có `source = "PLACEMENT"` → `PathDraftService.generateFromAttempt(attemptId, actor = null)`.
- Bỏ qua khi: học viên đã ẩn danh; nháp hiện tại đã từ đúng lượt này; nháp hiện tại từ lượt có `source_submitted_at` muộn hơn (OQ-9); lộ trình ACTIVE đã được duyệt từ đúng lượt này.
- `TestAttemptResultUpdated` và đánh dấu từ sau khi hoàn tất: **không** sinh lại (M-1).
- Thay nháp: xóa nháp cũ, `flush`, rồi tạo nháp mới (unique index không deferrable, RE R1).
- (U3, review-U2 F5) Listener là `@Async @TransactionalEventListener` không có transaction riêng; `PathDraftService` `@Transactional` → một transaction/kết nối mỗi lần sinh. (review-U2 F1) Sinh nháp và `ProfileAnonymizationListener` cùng lấy advisory lock theo học viên nên chạy tuần tự.
- Hai lần sinh chen nhau (P-1, nfr): nút Sinh lại bắt `DataIntegrityViolationException` → 409 `PATH_DRAFT_EXISTS`; listener chạy phần quyết định trong `REQUIRES_NEW` và thử lại **một** lần khi vi phạm unique index.
- `AttemptSubmitQueryCountIT` đếm SQL toàn cục → test đó `@MockitoBean PathDraftListener` (P-2).

## R-06 Duyệt

- Khóa ghi bằng `version` (409 `CONCURRENT_MODIFICATION`). Nháp không có chặng → 422 `PATH_DRAFT_EMPTY`.
- Có ACTIVE: `reason` bắt buộc; ACTIVE cũ → `ARCHIVED` + `archived_at`, **flush** trước khi nháp → ACTIVE (RE R1).
- Ghi `PathRevision`: reason = lý do người duyệt nhập, hoặc mặc định "Duyệt lộ trình lập từ test đầu vào ngày dd/MM/yyyy" (OQ-6); summary = "Duyệt bản nháp từ test đầu vào" (+ "; lưu trữ lộ trình \"…\"" khi thay).
- Phát `LearningEvents.LearningPathApproved(pathId, studentId)`.
- Ngày trong lý do mặc định và email định dạng theo giờ `Asia/Ho_Chi_Minh` như `ProficiencyService` (P-4).

## R-07 Quyền

- `PathDraftAccess`: ADMIN, hoặc TEACHER có `EnrollmentApi.isAssigned(teacherId, studentId)`; mọi người khác (kể cả học viên chính chủ) → 404 `NOT_FOUND` (OQ-8). Ghi thêm `UserDirectory.requireNotAnonymized`.
- Quyền tự chuyển khi đổi giáo viên (RE §4), không cần listener.
- Endpoint theo học viên/pathId đánh dấu `@PreAuthorize("isAuthenticated()")` + `PathDraftAccess` (học viên nhận 404, không phải 403); `GET /path-drafts` dùng `hasAnyRole('ADMIN','TEACHER')` (review-U1 F1).

## R-08 Thông báo

- Event mới trong `LearningEvents`: `PathDraftReady(pathId, studentId, teacherId, attemptId, replaced)` (teacherId nullable — notification không phụ thuộc catalog) và `LearningPathApproved(pathId, studentId)`.
- `LearningNotificationListener` thêm 2 handler, dùng `DispatchService.notify` sẵn có (in-app + email, OQ-7). Người nhận nháp: giáo viên (nếu có) + `findAdmins()`, `aboutStudentId` = học viên, link `/teacher/students/{id}?tab=path` hoặc `/admin/students/{id}?tab=path`. Học viên: link `/student/learning-path`. Dedupe `path-draft:{pathId}` và `path:{pathId}:approved`.
- 2 template email Thymeleaf mới theo mẫu sẵn có.

## R-09 Lộ trình đã lưu trữ và nhãn chờ duyệt

- `GET /students/{id}/learning-paths/archived` (requireRead; học viên xem được lộ trình cũ của mình): FE hiện danh sách gập, chỉ đọc.
- Nhãn "Có lộ trình chờ duyệt": FE gọi `GET /path-drafts` (danh sách nháp actor thấy được) và ghép vào `StudentsListPage`; không thêm SPI catalog → learning (RE R10).

## R-10 FE

- Tách `LearningPathEditor`: nhận `onSave(spec)`/`askReason` qua prop; bản 001 giữ hành vi cũ (bắt lý do).
- `PathDraftPanel` trong tab "Lộ trình" của `StudentProfilePage`: tóm tắt chẩn đoán từ `diagnosisSnapshot`, trình sửa nháp, nút Duyệt (hộp lý do khi đã có lộ trình), Bỏ, Sinh lại (cảnh báo khi đang có nháp; vô hiệu kèm giải thích khi chưa có kết quả đầu vào).
- MSW handler mới; Vitest cho panel; Playwright: mở rộng `self-signup-placement.spec.ts` tới bước giáo viên duyệt và học viên thấy lộ trình.

## R-11 Hiệu năng

- Sinh nháp: ~6 câu đọc + 1 lần ghi cây (≤ 3 chặng, ≤ 50 mục), chạy async sau commit; không ảnh hưởng thời gian nộp bài (SC-S04 của 002). SC-P01 (≤ 1 phút) thỏa với listener async.
