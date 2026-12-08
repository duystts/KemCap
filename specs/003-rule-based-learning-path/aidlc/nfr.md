# NFR Requirements & Design — Sinh bản nháp lộ trình học theo luật (003)

**Nguồn**: spec.md (SC-P01..P05, FR-P01..P18, Clarifications M-1..M-7, OQ-3..OQ-9), plan.md, research.md (R-01..R-11),
data-model.md, contracts/rest-api.md, quickstart.md, aidlc/stories.md, aidlc/reverse-engineering.md (RE), constitution 1.1.0
(`const`). **Kế thừa** NFR của 002 (`specs/002-self-signup-placement-test/aidlc/nfr.md`, viết tắt `NFR002`) khi không nói khác.
**Ngày**: 2026-11-30 · **Trạng thái**: Draft, chờ người dùng review.

Quy ước: `BE` = `backend/src/main/java/com/englishplatform`, `L` = `BE/learning/internal`, `T` = `backend/src/test/java/com/englishplatform`.
**Must** = bắt buộc trước khi merge · **Should** = cắt được nếu thiếu thời gian (hạn 2026-12-10). **(đề xuất)** = architect suy ra, chưa có số trong spec/plan.
Không thêm hạ tầng, không thêm phụ thuộc BE/FE (plan.md, Technical Context; const III).

**NFR 002 áp dụng nguyên, không viết lại**: `NFR-PERF-01` (submit p95 < 500 ms), `NFR-SEC-01` (mọi endpoint mới có dòng `AuthorizationMatrixIT`),
`NFR-PRIV-03` (log không chứa dữ liệu cá nhân), `NFR-MAINT-01/03` (ranh giới module, migration mới), `NFR-REL-08` (event qua Event Publication Registry, `dedupe_key`),
`NFR-SCAL-01` (200 VU trên VPS 4 GB), `NFR-COST-01` (hosting ≤ ~300.000 đ/tháng, dịch vụ khác gói free).

---

## 1. NFR Requirements

| ID | Loại | Yêu cầu đo được | Nguồn | Ưu tiên |
|----|------|-----------------|-------|---------|
| NFR-PERF-01 | Timeliness | 100% lượt PLACEMENT chấm xong (nộp không tự luận, hoặc chấm câu tự luận cuối) có bản nháp **≤ 1 phút** sau commit; IT khẳng định **≤ 5 s** | SC-P01, FR-P01, R-05, R-11 | Must |
| NFR-PERF-02 | Latency | Nộp bài không chậm đi: `AttemptSubmitQueryCountIT` vẫn **≤ 10** câu SQL khi nộp 60 câu; k6 `perf/placement-attempt.js` vẫn đạt `NFR002 PERF-01` (p95 < 500 ms). Việc sinh **không** chạy trong transaction nộp/chấm | plan.md (Performance Goals), SC-S04 (002), R-11 | Must |
| NFR-PERF-03 | Chi phí sinh | **(đề xuất)** Một lần sinh: số câu SQL đọc chẩn đoán **không phụ thuộc** số chủ đề/từ (≤ 8 câu đọc), ghi cả cây trong 1 transaction; `GET /students/{id}/path-draft` p95 < 500 ms | R-11 (~6 câu đọc), NFR001 PERF-01 | Should |
| NFR-REL-01 | Idempotent | Phát lại `TestAttemptCompleted` cùng `attemptId` (registry republish khi khởi động, `backend/src/main/resources/application.yml:47`) → **0** nháp mới, `id`/`version` nháp không đổi, **0** thông báo thêm; đã duyệt từ đúng lượt đó → không sinh lại | R-05, RE R12 | Must |
| NFR-REL-02 | Lượt cũ không đè | Lượt có `submitted_at` **sớm hơn** `source_submitted_at` của nháp hiện tại → nháp giữ nguyên; bằng hoặc muộn hơn → thay. `TestAttemptResultUpdated` và đánh dấu từ sau hoàn tất → **0** lần sinh lại | OQ-9, M-1, R-05 | Must |
| NFR-REL-03 | Duy nhất | Mọi lúc tối đa **1** `DRAFT` và **1** `ACTIVE` mỗi học viên (unique partial index); 2 lần sinh song song (listener + nút Sinh lại) → đúng 1 nháp còn lại, **0** lỗi 500; duyệt khi đã có ACTIVE → **0** vi phạm `learning_path_one_active_uq` | FR-P02, R-01, R-05, R-06, RE R1 | Must |
| NFR-REL-04 | Chống sửa chồng | `PUT`/`approve`/`DELETE` với `version` cũ → **409 `CONCURRENT_MODIFICATION`**, dữ liệu không đổi; thao tác trên nháp đã bị thay (id cũ) → 404, FE xử lý như xung đột (báo tải lại) | FR-P12, M-4, US2 kịch bản 5, contracts | Must |
| NFR-REL-05 | Nguyên tử & cách ly | Duyệt là **1 transaction** (ARCHIVED cũ + DRAFT→ACTIVE + 1 `path_revision` + event); lỗi giữa chừng → 0 thay đổi. Nháp **không** lọt vào `GET /students/{id}/learning-path`, % tiến độ, phiếu buổi học; `GET /learning-paths/{draftId}/revisions` → 404 | FR-P13, R-01, R-06, RE R2 | Must |
| NFR-SEC-01 | AuthZ 404 | Ma trận {học viên chính chủ, GV phụ trách, GV khác, giáo vụ} × {xem, sửa, duyệt, bỏ, sinh lại, list}: **100%** ô đúng; ai không được phép → **404 `NOT_FOUND`** (không 403, không lộ tồn tại). Riêng `GET /path-drafts` (list, chặn theo vai trò, không theo id) trả 403 cho học viên — quyết định T042, verify --all R4 | SC-P04, FR-P10, OQ-8, const V | Must |
| NFR-SEC-02 | Đổi giáo viên | Sau khi đổi GV: GV cũ nhận 404 **ngay request kế tiếp**, GV mới 200 (không cache quyền); học viên chưa có GV: chỉ giáo vụ | Edge "đổi giáo viên", R-07, RE §4 | Must |
| NFR-SEC-03 | Không lộ đáp án | `diagnosis_snapshot` và `DraftDto` có **0** khóa `correct`, `correctOptionIds`, `explanation`, `rubric`, `answers`, `paper`; chỉ các trường ở data-model.md (`DiagnosisSnapshot`) | FR-P11, R-04, NFR002 SEC-03 | Must |
| NFR-SEC-04 | Học viên không thấy dấu hiệu | Học viên nhận **0** thông báo `PathDraftReady`; `GET /path-drafts` với học viên → bị chặn; trang lộ trình/hồ sơ học viên không có trường nào về nháp | FR-P09, FR-P10, US1 kịch bản 5, S-US2.5 #3 | Must |
| NFR-PRIV-01 | Ẩn danh hóa | Sau `StudentAnonymized`: **0** dòng `learning_path` mọi trạng thái (gồm DRAFT/ARCHIVED, kèm snapshot có từ đánh dấu) và **0** thông báo `aboutStudentId` = học viên ở GV/giáo vụ; listener và nút Sinh lại với học viên đã ẩn danh → bỏ qua / 409 `ANONYMIZED` | FR-P18, Edge "ẩn danh hóa", const V, RE §5 | Must |
| NFR-PRIV-02 | Audit & log | 100% lần duyệt ghi `approved_by`, `approved_at`, 1 `path_revision`; nháp tự sinh `created_by = null`, sinh lại ghi người bấm. Log chỉ chứa id (pathId, attemptId, studentId), **0** từ đánh dấu/tên chủ đề | FR-P13, R-02, NFR002 PRIV-03 | Must |
| NFR-TEST-01 | Bảng ca luật | Unit test bảng **≥ 8 ca** viết **trước** code, khớp **100%** bản nháp viết tay; phủ đủ edge: không chủ đề yếu, > 10 chủ đề, > 30 từ, Dưới A1, C2, vocab null, vocab B2/trên B2, kỹ năng chưa đánh giá, loại kiến thức < 50%, mọi chặng rỗng | SC-P02, FR-P03..P07, const IV | Must |
| NFR-TEST-02 | Tất định | Cùng snapshot → `PathSpec` **bằng nhau** (`equals`) qua 2 lần gọi và sau vòng JSON ghi/đọc snapshot; bộ sinh **0** I/O, **0** `Clock`/random, **0** gọi AI/dịch vụ ngoài | FR-P08, M-1, R-03, const II | Must |
| NFR-TEST-03 | Thứ tự chủ đề | Thứ tự chủ đề yếu đọc lại từ bảng đã lưu **trùng 100%** thứ tự của `Diagnosis.evaluate` trên cùng dữ liệu, kể cả ca hòa tỷ lệ | R-04, RE R8 | Must |
| NFR-CFG-01 | Cấu hình | 3 tham số `app.learning.path-draft.*` đổi bằng biến môi trường, không build lại; giá trị ngoài miền (data-model.md) → ứng dụng **không khởi động** | FR-P08, R-03, data-model.md | Must |
| NFR-UX-01 | Thời gian duyệt | Giáo viên xem, sửa, duyệt nháp điển hình (3 chặng, 10–15 mục) **< 10 phút**; đo tay ≥ 1 lần theo quickstart "Kiểm tay" | SC-P03, quickstart.md | Must (demo) |
| NFR-UX-02 | Truy nguồn | **100%** mục có tiêu đề/mục tiêu chứa dữ liệu sinh ra nó (tên chủ đề + x/y; danh sách từ; mức kỹ năng a → b; tên loại kiến thức) và tóm tắt chẩn đoán hiện cạnh cây | SC-P05, FR-P11 | Must |
| NFR-UX-03 | Tiếng Việt | 3 mã lỗi mới có thông điệp tiếng Việt ở FE; 2 template email tiếng Việt; ngày trong lý do lịch sử/thông báo theo giờ `Asia/Ho_Chi_Minh` | const (Giao diện tiếng Việt), OQ-6, contracts | Must |
| NFR-COST-01 | Email | Mỗi lần sinh/thay: ≤ (1 GV + số giáo vụ) email; mỗi lần duyệt: 1 email; với 100–200 học viên vẫn trong gói email free | OQ-7, NFR002 COST-01 | Must |
| NFR-MAINT-01 | Ranh giới | `ModularityTests` xanh; **0** module mới, **0** phụ thuộc mới (`pom.xml`, `package.json` không đổi); notification không gọi catalog cho nháp (`teacherId` trong event); 1 migration mới, 0 migration cũ bị sửa | const I, III, V, plan.md (Constitution Check) | Must |

## 2. NFR Design

| NFR | Cơ chế thiết kế | Module / Port | Cách kiểm chứng |
|-----|-----------------|---------------|-----------------|
| PERF-01 | `PathDraftListener` `@ApplicationModuleListener` (async sau commit) nghe `TestAttemptCompleted` có `source="PLACEMENT"` → `PathDraftService.generateFromAttempt` | `L/path/draft/PathDraftListener`, `PathDraftService` | `PathDraftGenerationIT`: nộp bài trắc nghiệm / chấm tự luận cuối → Awaitility ≤ 5 s có DRAFT |
| PERF-02 | Không thêm code vào `AttemptService.doSubmit`/`grade`; chỉ nghe event đã có (`BE/learning/LearningEvents.java:26-35`) | `learning` | `AttemptSubmitQueryCountIT` (≤ 10) không đổi ngưỡng; chạy lại `perf/placement-attempt.js` |
| PERF-03 | `PlacementDiagnosisReader` đọc theo `attempt_id`: 1 câu mỗi bảng (`test_attempt`, `_skill`, `_knowledge`, `_topic` join `test_topic`, `attempt_unknown_word`); ghi cây cascade | `L/test/delivery/PlacementDiagnosisReader` | IT đếm câu SQL (mẫu `LearningPathQueryCountIT`): 1 vs 13 chủ đề cho cùng số câu |
| REL-01 | Trước khi sinh: bỏ qua nếu nháp hiện tại hoặc ACTIVE có `source_attempt_id` = lượt này; dedupe thông báo `path-draft:{pathId}` | `PathDraftService`, `notification/internal/LearningNotificationListener` | IT gọi listener 2 lần cùng event → 1 nháp, 1 bản ghi thông báo mỗi người nhận |
| REL-02 | So `attempt.submitted_at` với `source_submitted_at`; không nghe `TestAttemptResultUpdated` | `PathDraftService` | IT: lượt B nộp sau, lượt A (tự luận) chấm xong sau B → nháp vẫn từ B |
| REL-03 | Index `learning_path_one_draft_uq`; thay = xóa nháp cũ + `flush` + tạo mới; bắt `DataIntegrityViolationException` (xem §4 P-1) | migration `V202611301000__learning_path_draft.sql`, `PathDraftService` | IT 2 luồng song song (mẫu `AttemptConcurrencyIT`) → 1 DRAFT, 0 lỗi 500 |
| REL-04 | `@Version` + `OPTIMISTIC_FORCE_INCREMENT` như `LearningPathService.update` (RE §1); FE coi 404/409 của `/path-drafts/{id}` là "bản nháp đã thay đổi, tải lại" | `PathDraftService`; FE `PathDraftPanel` | IT version cũ → 409; Vitest MSW trả 409/404 → hiện thông báo tải lại |
| REL-05 | Một `@Transactional approve`: archive cũ + `flush` (RE R1) → `approve()` → `PathRevision` → publish `LearningPathApproved`; `revisions()` kiểm `status != DRAFT` | `LearningPath`, `PathDraftService`, `LearningPathService` | IT duyệt có ACTIVE; IT `GET /students/{id}/learning-path` khi chỉ có DRAFT → 404; revisions nháp → 404 |
| SEC-01 | `@PreAuthorize("isAuthenticated()")` + `PathDraftAccess` (riêng `GET /path-drafts`: `hasAnyRole('ADMIN','TEACHER')`; review-U1 F1) (ADMIN, hoặc TEACHER `EnrollmentApi.isAssigned`) ném `NOT_FOUND`; không dùng `StudentAccessGuard.requireWrite` (403, RE R5) | `L/path/draft/PathDraftAccess`, `L/web/PathDraftController` | `AuthorizationMatrixIT` dòng mới cho 7 endpoint; `PathDraftAccessIT` ma trận 4×6 |
| SEC-02 | Quyền tính mỗi request qua `isAssigned` (`BE/catalog/EnrollmentApi.java:60-61`), không lưu GV vào nháp | `PathDraftAccess` | IT đổi GV rồi gọi lại bằng GV cũ/mới |
| SEC-03 | `DiagnosisSnapshot` là record chỉ có trường của data-model; reader không dùng `ResultView` (RE §2) | `L/path/draft/DiagnosisSnapshot`, reader | IT: JSON `GET path-draft` và cột JSONB không chứa các khóa cấm (mẫu `T/learning/AnswerLeakIT.java`) |
| SEC-04 | Event `PathDraftReady` chỉ gửi GV + `findAdmins()`; `GET /path-drafts` chỉ ADMIN/TEACHER | `LearningNotificationListener`, `PathDraftController` | `LearningNotificationListenerTest`: người nhận không gồm học viên; matrix |
| PRIV-01 | Dựa `ProfileAnonymizationListener` → `deleteByStudent` (mọi trạng thái, `L/path/LearningPathRepository.java:14-17`); thông báo có `aboutStudentId`; `UserDirectory.requireNotAnonymized` ở service | `learning`, `notification` | Mở rộng `T/privacy/AnonymizationIT.java`: có DRAFT + ARCHIVED → 0 dòng sau ẩn danh |
| PRIV-02 | Cột `approved_by/at`, `created_by` nullable (migration); log `info` chỉ id | `LearningPath`, `PathDraftService` | IT kiểm cột sau duyệt; review log |
| TEST-01/02 | `PathDraftGenerator.generate(snapshot, props) → PathSpec` hàm thuần static/không bean phụ thuộc, nhãn tiếng Việt là hằng số; thứ tự kỹ năng theo mức rồi enum `Skill` | `L/path/draft/PathDraftGenerator` | `PathDraftGeneratorTest` (bảng ≥ 8 ca, viết trước); test round-trip JSON snapshot |
| TEST-03 | Tách comparator chủ đề của `Diagnosis` (`L/test/scoring/Diagnosis.java:174-196`) thành hằng số dùng chung; reader sắp bằng comparator đó | `Diagnosis`, `PlacementDiagnosisReader` | IT: dữ liệu hòa tỷ lệ, so thứ tự reader với `Diagnosis.evaluate` |
| CFG-01 | `PathDraftProperties` `@Validated @ConfigurationProperties("app.learning.path-draft")` theo mẫu `L/test/scoring/DiagnosisProperties.java:20-26` | `L/path/draft/PathDraftProperties`, `application.yml` | `PathDraftPropertiesTest` (mẫu `DiagnosisPropertiesTest`): giá trị sai → context lỗi |
| UX-01 | Panel một màn: tóm tắt chẩn đoán + trình sửa 001 (tách `onSave`/`askReason`, RE R11); lưu nháp không hỏi lý do; Duyệt 1 nút (hộp lý do chỉ khi `hasActivePath`) | FE `features/learning/path/draft/PathDraftPanel.tsx`, `LearningPathEditor.tsx` | Đo tay quickstart bước 2–5, ghi thời gian vào audit |
| UX-02 | Chuỗi mục tiêu sinh từ dữ liệu snapshot (FR-P04..P06) | `PathDraftGenerator`; FE `DiagnosisSummary` | Kiểm trong `PathDraftGeneratorTest` (khẳng định chuỗi đầy đủ) |
| UX-03 | Thông điệp mã lỗi ở `frontend/src/components/useApiErrorToast.ts`; ngày định dạng `dd/MM/yyyy` theo `Asia/Ho_Chi_Minh` (như `L/proficiency/ProficiencyService.java:24`) | FE, `PathDraftService`, template mail | Vitest thông điệp; unit test lý do duyệt lúc 23:30 UTC |
| COST-01 | Dùng `DispatchService.notify` sẵn có (`BE/notification/internal/DispatchService.java:62`), không kênh mới | `notification` | Đếm bản ghi email trong IT (1 GV + giáo vụ) |
| MAINT-01 | Code mới trong `learning`; event public `LearningEvents` mang `teacherId` (lấy qua `EnrollmentApi.findAssignedTeacherIds`) | `learning`, `notification` | `ModularityTests`; diff `pom.xml`/`package.json` rỗng |

## 3. Rủi ro & đánh đổi

- **Listener lỗi khi sinh** (vd. va unique index) → publication chưa hoàn tất, chỉ phát lại khi **khởi động lại** (`application.yml:47`) → nháp có thể không có tới lần restart (vi phạm SC-P01). Giảm: xử lý va chạm ngay trong service (P-1); nút Sinh lại là đường dự phòng.
- **Đếm SQL toàn cục**: `AttemptSubmitQueryCountIT` dùng `Statistics` của Hibernate (`T/learning/AttemptSubmitQueryCountIT.java:69-77`); listener async có thể chạy song song và cộng câu SQL → test chập chờn. Giảm: P-2.
- **Snapshot lệch dữ liệu hiện tại** (học viên đánh dấu thêm từ sau khi sinh, M-1): chấp nhận; tóm tắt hiển thị đúng snapshot, giáo viên bấm Sinh lại khi cần.
- **Email tăng** do OQ-7 (in-app + email): chấp nhận, số lượng nhỏ (COST-01).
- Không vi phạm nguyên tắc constitution nào; không cần mục Complexity Tracking.

## 4. Đề xuất sửa plan (chưa sửa plan.md)

- **P-1** (REL-03): R-05 chưa nói cách xử lý 2 lần sinh song song khi **chưa có nháp** (không có dòng để khóa; lần sau vỡ `learning_path_one_draft_uq`). Đề xuất: `PathDraftService` bắt `DataIntegrityViolationException` — nhánh nút Sinh lại trả 409 `PATH_DRAFT_EXISTS`; nhánh listener chạy lại quyết định một lần trong transaction mới (`REQUIRES_NEW`) để áp luật REL-01/02, không ném lỗi ra registry.
- **P-2** (PERF-02): trong `AttemptSubmitQueryCountIT` thay `PathDraftListener` bằng `@MockitoBean` để số câu SQL chỉ đo phần nộp bài.
- **P-3** (REL-04): contracts ghi `PUT /path-drafts/{id}` trên nháp đã bị thay trả 404, còn M-4 nói "như xung đột phiên bản". Đề xuất giữ 404 ở BE, ghi rõ FE xử lý 404 và 409 cùng một thông điệp "Bản nháp đã thay đổi, vui lòng tải lại".
- **P-4** (UX-03): ghi vào R-06/R-08 múi giờ `Asia/Ho_Chi_Minh` cho chuỗi ngày được **lưu** (lý do `path_revision`) và trong email.
- **P-5**: stories.md S-US1.6 tiêu chí 3 ("không có email gửi đi (A-6)") đã lỗi thời theo OQ-7; cần sửa stories khi review.
