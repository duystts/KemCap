---
description: "Danh sách task cho feature 002: tự đăng ký, test thử trình độ, công cụ soạn bài kiểm tra (8 unit, 4 bolt)"
---

# Tasks: Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra

**Input**: Design documents from `/specs/002-self-signup-placement-test/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/rest-api.md](./contracts/rest-api.md),
[contracts/events-and-ports.md](./contracts/events-and-ports.md), [quickstart.md](./quickstart.md),
[aidlc/unit-of-work.md](./aidlc/unit-of-work.md) (cấu trúc chính: 8 unit, 4 bolt), [aidlc/nfr.md](./aidlc/nfr.md),
[aidlc/stories.md](./aidlc/stories.md), [aidlc/reverse-engineering.md](./aidlc/reverse-engineering.md) (viết tắt RE)

**Tests**: Có. Constitution IV bắt buộc **test trước** cho logic trọng yếu: chấm điểm và quy đổi CEFR/0–10
(`TestScoring`, `CefrBands`), đồng hồ và tự nộp, chống lộ đáp án, phân quyền mọi endpoint mới, tự ghi danh
(một ghi danh chờ, chặn thanh toán khi chưa có giáo viên, tự hủy), rate limit, xác thực email (token một lần,
link cũ mất hiệu lực), ẩn danh hóa dữ liệu mới. Trong mỗi phase, task test đứng **trước** task cài đặt tương ứng
và phải chạy đỏ trước khi viết code. IT dùng PostgreSQL Testcontainers (`*IT`, failsafe), unit test thuần (`*Test`);
cấm H2. FE: Vitest `*.test.ts(x)` + MSW.

**Organization**: Phase 1–2 = U1 (bolt B1). Mỗi phase sau là **một unit** theo thứ tự bolt: U2, U3, U4 (B2) ·
U5, U6, U7 (B3) · U8 (B4). Phase cuối là Polish. Thứ tự ID = thứ tự thực hiện gợi ý trong một agent;
các unit cùng bolt chạy song song được (xem Dependencies).

## Format: `- [ ] T### [P?] [USx] Mô tả kèm đường dẫn (Ux)`

- **[P]**: làm song song được (khác file, không phụ thuộc task chưa xong trong cùng phase).
- **[USx]**: user story của spec.md mà task phục vụ (US1 tự đăng ký, US2 soạn bài, US3 làm test thử,
  US4 tư vấn/tự ghi danh, US5 giao bài dạy học). Task U1 và Polish không có nhãn story.
- **(Ux)**: unit trong `aidlc/unit-of-work.md`, để `speckit-aidlc-map-tasks` đọc; task Polish mang tag `(Polish)` (xuyên suốt, chạy sau B4).

## Path Conventions

- `B/` = `backend/src/main/java/com/englishplatform/` · `BT/` = `backend/src/test/java/com/englishplatform/`
- `MIG/` = `backend/src/main/resources/db/migration/` · `TPL/` = `backend/src/main/resources/templates/email/`
- `RES/` = `backend/src/main/resources/` · `TRES/` = `backend/src/test/resources/`
- `F/` = `frontend/src/` · `E2E/` = `frontend/e2e/` · `MSW/` = `frontend/src/mocks/handlers/`
- Package theo plan.md: `B/<module>/internal/...`; event, public API, port đặt ở package gốc `B/<module>/`.
  Bài kiểm tra: `B/learning/internal/test/{authoring,delivery,scoring,placement,assignment,grading,jobs,web}/`.
- Bảng mã lỗi → thông điệp FE hiện nằm ở `F/components/useApiErrorToast.ts` (unit-of-work gọi là `lib/errorMessages`).
- **Migration**: tiền tố `V20261119`, dải số theo unit (unit-of-work.md): U1 `1200–1209` (dự phòng, không dùng) ·
  U2 `1210–1219` · U3 `1220–1229` · U5 `1230–1239` · U7 `1240–1249` · U8 `1250–1259`. Không sửa migration đã merge.
  CHECK inline cũ có tên mặc định của PostgreSQL (`<bảng>_<cột>_check`), ví dụ `user_account_status_check`,
  `auth_token_type_check`.
- Mọi bảng mới có `id UUID PK`, `created_at`, `updated_at`, `version BIGINT NOT NULL DEFAULT 0` (theo `BaseEntity`),
  trừ bảng có PK ghép (`test_attempt_play`). Không FK vật lý giữa các module.

## Ghi chú chung

- **Style FE** (áp dụng cho mọi màn mới, không nhắc lại ở từng task): theo style đã duyệt — nền ngà, nhấn đất nung,
  tiêu đề serif, dùng token có sẵn trong `F/app/theme.ts`; **không** icon trang trí, **không** emoji; ưu tiên chữ.
  Trang người làm bài, đăng ký, trang chào, ghi danh/tư vấn dùng được ở viewport 360 px (NFR-UX-04);
  trình soạn tối ưu desktop ≥ 1280 px.
- Mọi endpoint mới khai `@PreAuthorize` và có dòng trong `BT/security/AuthorizationMatrixIT.java` ở phương thức
  vùng của unit (U1 tách sẵn). Endpoint public mới chỉ nằm dưới `/api/v1/auth/`; diff `B/shared/security/SecurityConfig.java`
  và `B/identity/internal/ConsentGateFilter.java` phải rỗng (NFR-SEC-11).
- Truy cập dữ liệu của người khác trả **404 `NOT_FOUND`** (không 403) theo mẫu `B/learning/internal/StudentAccessGuard.java`.
- Log không chứa mật khẩu, token thô, link xác thực, nội dung tự luận, nhận xét chấm, SĐT tư vấn (NFR-PRIV-03).
- Service ghi dữ liệu mới cho học viên gọi `userDirectory.requireNotAnonymized(studentId)` trước.
- Điểm số dùng `BigDecimal`/`NUMERIC`, không `double` (NFR-REL-01).
- Unit sau **không** thêm mã lỗi, khóa cấu hình, route hay tệp MSW mới; U1 làm sẵn (unit-of-work.md, Tệp dùng chung).

---

## Phase 1: Setup — U1 Nền tảng chung (B1)

**Purpose**: cấu hình và khung thư mục cho cả feature. Không có migration, không có nghiệp vụ.

- [x] T001 Thêm vào `RES/application.yml` mọi khóa ở quickstart.md §1 kèm mặc định: `app.providers.storage: local`, `app.storage.local-dir: ./data/files`, `spring.servlet.multipart.max-file-size: 20MB`, `spring.servlet.multipart.max-request-size: 21MB`, `app.auth.email-verify-ttl: PT24H`, `app.placement.retake-days: 30`, `app.enrollment.payment-instructions` (văn bản mẫu tiếng Việt: số tài khoản, nội dung chuyển khoản = email), nhóm `app.ratelimit` theo research R-05: `register-per-ip-hour: 5`, `register-per-email-hour: 3`, `resend-per-email-hour: 3`, `resend-min-interval: PT60S`, `forgot-per-email-hour: 3`, `forgot-min-interval: PT60S`, `login-failed-per-email-15m: 10`, `login-per-ip-15m: 30`, `max-keys: 100000`; `app.jobs.attempt-auto-submit-cron: "0 * * * * *"`; ghi chú `server.forward-headers-strategy` (không đặt, đặt `framework` khi chạy sau proxy) (U1)
- [x] T002 [P] Thêm vào `TRES/application-test.yml`: `app.providers.storage: fake`, `app.jobs.attempt-auto-submit-cron: "-"` (test tự gọi job), giữ ngưỡng rate limit mặc định (U1)
- [x] T003 [P] Thêm `data/` và `backend/data/` vào `.gitignore` ở gốc repo (thư mục tệp âm thanh của adapter `local`) (U1)

---

## Phase 2: Foundational — U1 Nền tảng chung & walking skeleton (B1)

**Purpose**: mọi mảnh hạ tầng dùng chung có mặt và chạy thật end-to-end: `forgot-password` bị giới hạn tần suất
(429 + `Retry-After`) và FE hiện thông điệp tiếng Việt; port `FileStorage` có 2 adapter; cờ `essential`; 19 mã lỗi;
khung FE (route, client API, MSW) cho cả feature; `AuthorizationMatrixIT` tách theo vùng.

**Independent Test**: `POST /api/v1/auth/forgot-password` cùng email lần 2 trong 60 s → 429 `RATE_LIMITED` có header
`Retry-After`; trang `/forgot-password` hiện thông điệp tiếng Việt; `./mvnw -B spotless:apply verify` xanh
(gồm `AuthorizationMatrixIT` sau tái cấu trúc, `ModularityTests`); FE lint/prettier/test/build xanh.

**⚠️ CRITICAL**: chưa xong phase này thì không bắt đầu U2, U3, U4.

### Tests trước (U1)

- [x] T004 [P] Unit test cửa sổ trượt `BT/shared/ratelimit/InMemoryRateLimiterTest.java` với `Clock` giả (`BT/support/TestClockConfig.java` hoặc `Clock.fixed` tự tiến): cho phép đúng `limit` lần trong `window`, lần `limit+1` bị từ chối, sau khi cửa sổ trôi thì được lại; bucket khác nhau đếm độc lập; `retryAfter` trả số giây tới khi lần cũ nhất rời cửa sổ (≥ 1); min-interval (limit 1, window 60 s) chặn lần 2 trong 60 s; nạp 200.000 khóa giả → số khóa giữ ≤ `max-keys` (100.000), không ném lỗi, khi đầy thì xóa khóa cũ nhất (LRU, research R-18 P-7) (U1)
- [x] T005 [P] Contract test `FileStorage`: lớp trừu tượng `BT/shared/storage/FileStorageContractTest.java` (put rồi open đọc đúng byte và `contentType`; `StoredFile.size` đúng; open key không tồn tại → `BusinessException` mã `NOT_FOUND`; delete rồi open → `NOT_FOUND`; delete key không tồn tại không lỗi) và hai lớp con `BT/shared/storage/LocalDiskFileStorageTest.java` (dùng `@TempDir`; thêm ca key chứa `..`, key tuyệt đối, key có `\` → `IllegalArgumentException`; tệp tạm không còn sau khi put) và `BT/shared/storage/InMemoryFileStorageTest.java` (NFR-PORT-01, SEC-08). Ghi chú: data-model.md ghi `FILE_NOT_FOUND` nhưng mã này không có trong 19 mã của contract nên dùng `NOT_FOUND` có sẵn (U1)
- [x] T006 [P] Mở rộng `BT/shared/web/GlobalExceptionHandlerTest.java`: `BusinessException(RATE_LIMITED).withDetail("retryAfterSeconds", 42)` → 429, header `Retry-After: 42`, body có `code: RATE_LIMITED`; `MaxUploadSizeExceededException` → 413 `code: FILE_TOO_LARGE`; mỗi mã trong 19 mã mới trả đúng HTTP status như bảng ở task `ErrorCode` bên dưới (U1)
- [x] T007 [P] Mở rộng `BT/notification/internal/NotificationDispatchTest.java`: `notify(..., essential=true)` gửi được cho user mà `isAwaitingGuardianConsent` = true; `essential=true` **vẫn** bỏ qua email kết thúc bằng hậu tố ẩn danh và vẫn tôn trọng `dedupeKey`; overload cũ (không tham số) giữ hành vi chặn (NFR-SEC-10) (U1)
- [x] T008 [P] Test quét mã nguồn `BT/notification/internal/EssentialFlagUsageTest.java`: đọc mọi tệp `.java` dưới `backend/src/main/java`, đếm lời gọi `notify(` truyền `true` ở tham số `essential`; khẳng định tối đa 1 lời gọi và chỉ nằm trong `B/notification/internal/IdentityNotificationListener.java` (U2 sẽ thêm đúng lời gọi đó) (NFR-SEC-10) (U1)
- [x] T009 [P] Test quét import `BT/architecture/FileSystemImportTest.java`: không tệp nào dưới `B/identity`, `B/catalog`, `B/learning`, `B/billing`, `B/notification` import `java.nio.file` hoặc `java.io.File` (adapter chỉ ở `B/shared/storage`) (NFR-PORT-01) (U1)
- [x] T010 IT `BT/identity/ForgotPasswordRateLimitIT.java`: `POST /api/v1/auth/forgot-password` cùng email lần 2 trong 60 s → 429 `RATE_LIMITED` + `Retry-After`; tiến `Clock` 61 s → 202; lần 4 trong 1 giờ → 429; email khác vẫn 202; kiểm rate limit chạy **trước** truy vấn DB (dùng email không tồn tại vẫn bị đếm) (NFR-SEC-05) (U1)

### Backend (U1)

- [x] T011 [P] Thêm 19 mã vào `B/shared/web/ErrorCode.java` kèm HTTP status và thông điệp tiếng Việt: `RATE_LIMITED` 429 (`TOO_MANY_REQUESTS`), `EMAIL_NOT_VERIFIED` 403, `GUARDIAN_CONSENT_PENDING` 403, `TOKEN_INVALID` 410 (`GONE`), `SELF_ENROLLMENT_PENDING_EXISTS` 409, `PACKAGE_NOT_OPEN` 422, `ENROLLMENT_NOT_CANCELLABLE` 409, `ENROLLMENT_TEACHER_REQUIRED` 409, `CONSULTATION_OPEN_EXISTS` 409, `TEST_INVALID` 422, `TEST_NOT_EDITABLE` 409, `FILE_TYPE_NOT_ALLOWED` 422, `FILE_TOO_LARGE` 413 (`CONTENT_TOO_LARGE`), `PLACEMENT_UNAVAILABLE` 404, `RETAKE_NOT_YET` 409, `ATTEMPT_CLOSED` 409, `POINTS_OUT_OF_RANGE` 422, `PLAY_LIMIT_REACHED` 409, `REVEAL_NOT_ALLOWED` 422 (422 dùng `HttpStatus.UNPROCESSABLE_CONTENT`) (U1)
- [x] T012 Sửa `B/shared/web/GlobalExceptionHandler.java`: với `RATE_LIMITED` đặt header `Retry-After` lấy từ detail `retryAfterSeconds`; bắt `MaxUploadSizeExceededException` → Problem Details 413 `FILE_TOO_LARGE`; giữ cơ chế `details()` để các unit sau gắn `issues`, `nextAllowedAt`, `existingUserId` (U1)
- [x] T013 [P] Tạo `B/shared/ratelimit/RateLimiter.java` (interface: `boolean tryAcquire(String bucket, String key, int limit, Duration window)`, `Duration retryAfter(String bucket, String key, int limit, Duration window)`, default `void acquireOrThrow(...)` ném `BusinessException(RATE_LIMITED).withDetail("retryAfterSeconds", …)`, `void clear()` cho test), `B/shared/ratelimit/RateLimitProperties.java` (`@ConfigurationProperties("app.ratelimit")`, các khóa ở T001), `B/shared/ratelimit/InMemoryRateLimiter.java` (`ConcurrentHashMap<String, Deque<Instant>>` theo `bucket + ":" + key`, dùng `Clock` bean, trần `max-keys` với loại khóa cũ nhất, dọn khóa hết hạn bằng `@Scheduled(fixedDelay = 5 phút)`); bean chọn bằng `@Component`, nghiệp vụ chỉ inject interface (NFR-SEC-05, SEC-12, PORT-02) (U1)
- [x] T014 [P] Tạo port `B/shared/storage/FileStorage.java` (`StoredFile put(String key, InputStream in, long size, String contentType)`, `Resource open(String key)`, `void delete(String key)`), record `B/shared/storage/StoredFile.java` (`key, size, contentType`), `B/shared/storage/StorageProperties.java` (`app.storage.local-dir`), adapter `B/shared/storage/LocalDiskFileStorage.java` (`@ConditionalOnProperty(name="app.providers.storage", havingValue="local", matchIfMissing=true)`; từ chối key có `..`, tuyệt đối hoặc `\`; ghi tệp tạm cùng thư mục rồi `Files.move(..., ATOMIC_MOVE)`; `open` trả `FileSystemResource`; lưu `contentType` vào tệp phụ `<key>.meta` hoặc trả từ bản ghi DB của module gọi) và `B/shared/storage/InMemoryFileStorage.java` (`havingValue="fake"`) theo mẫu `EmailSender`/`FakeEmailSender` (NFR-PORT-01) (U1)
- [x] T015 Thêm overload `notify(String dedupeKey, UUID userId, String email, String subject, String templateName, Map<String,Object> model, InApp inApp, boolean essential)` vào `B/notification/internal/DispatchService.java`: `essential=true` chỉ bỏ điều kiện `isAwaitingGuardianConsent`, giữ điều kiện hậu tố ẩn danh và dedupe; chữ ký cũ gọi overload với `false` (NFR-SEC-10) (U1)
- [x] T016 Áp rate limit vào `POST /auth/forgot-password` trong `B/identity/internal/web/AuthController.java`: gọi `rateLimiter.acquireOrThrow` cho bucket `forgot-email` (`forgot-per-email-hour`/1 giờ, email `trim().toLowerCase()`) và `forgot-interval` (1 lần / `forgot-min-interval`) **trước** khi gọi `PasswordResetService`; giữ phản hồi 202 như cũ khi không vượt (U1)
- [x] T017 Tái cấu trúc `BT/security/AuthorizationMatrixIT.java` (không đổi hành vi 001): thêm actor `PROSPECT` (STUDENT `ACTIVE` không có ghi danh nào) và `GRADER` (TEACHER không phụ trách học viên S, sẽ được giao chấm ở U5) vào enum `Actor` và `people`; tách `buildMatrix()` thành `rowsBase()` (toàn bộ dòng 001) + `rowsIdentity002()`, `rowsAuthoring002()`, `rowsAttempt002()`, `rowsCatalog002()`, `rowsAssignment002()` (rỗng, mỗi unit chỉ sửa phương thức của mình); actor mới mặc định kỳ vọng như `OTHER_STUDENT`/`OTHER_TEACHER` cho dòng 001 (NFR-SEC-01) (U1)
- [x] T018 [P] Thêm vào `BT/support/ApiTestSupport.java`: `@BeforeEach` gọi `rateLimiter.clear()` để IT 001 không chạm ngưỡng; helper `createProspect()` (STUDENT `ACTIVE` không ghi danh) dùng chung cho U2–U8 (U1)

### Frontend (U1)

- [x] T019 Viết type cho toàn bộ contract 002 trong `F/lib/api/types.ts`: `UserStatus` thêm `PENDING_EMAIL_VERIFICATION`; `Me.signupSource`; `RegisterRequest`, `VerifyEmailResponse`; `StudentStatus {prospect, pendingSelfEnrollmentId}`; `Offering`, `PaymentInstructions`, `EnrollmentDto.source`/`teacherId: string | null`, `ConsultationRequest`; `TestSummary`, `TestDetail`, `TestDraft` (groups/questions/options đầy đủ như body `PUT /tests/{id}/draft`), `ValidationIssue {path, code, message}`, `DraftSaveResult {savedAt, issues}`, `PaperView` (đề cho người làm, không có `correct`/`explanation`/`rubric`), `PreviewScoreResult`, `AudioUpload {assetId, contentType, sizeBytes}`, `PlacementSetting`, `PlacementInfo`, `AttemptView {…, deadlineAt, serverNow, answers}`, `AttemptResult` (đúng shape "Kết quả cho người làm" ở contract), `GradingItem`, `GradingView`, `TestAssignment`, `PreliminaryProficiency`, `ProgressTestResult` (U1)
- [x] T020 [P] Thêm hàm client vào `F/lib/api/auth.ts` (`register`, `verifyEmail`, `resendVerification`) và `F/lib/api/users.ts` (tham số `source` cho danh sách người dùng; đọc `existingUserId` từ lỗi `EMAIL_TAKEN`) theo contract (U1)
- [x] T021 [P] Thêm hàm client vào `F/lib/api/catalog.ts`: `getStudentStatus`, `listOfferings`, `getPaymentInstructions`, `createSelfEnrollment`, `cancelSelfEnrollment`, `createConsultation`, `listMyConsultations`, `listConsultations(status)`, `updateConsultation`, `updatePackage` thêm `openForSelfEnrollment`, `listEnrollments({source, teacherMissing})`, `assignTeacher` (U1)
- [x] T022 [P] Tạo `F/lib/api/tests.ts` với hàm cho mọi endpoint "learning — soạn bài", "làm bài", "chấm và giao bài" của contract (gồm `uploadTestMedia` multipart, `testMediaUrl(assetId)`, `getProficiency` khối `preliminary`, `getProgress` khối `testResults`) (U1)
- [x] T023 [P] Test `F/components/useApiErrorToast.test.ts`: mọi mã trong danh sách 19 mã của `contracts/rest-api.md` có thông điệp tiếng Việt khác chuỗi rỗng (NFR-UX-03) (U1)
- [x] T024 Thêm 19 thông điệp tiếng Việt vào bảng mã lỗi trong `F/components/useApiErrorToast.ts` (ví dụ `RATE_LIMITED`: "Bạn thao tác quá nhiều lần. Vui lòng thử lại sau ít phút."; `RETAKE_NOT_YET`: "Bạn chưa thể làm lại bài test lúc này.") (U1)
- [x] T025 [P] Tạo tệp MSW theo vùng, mỗi tệp export mảng handler rỗng hoặc tối thiểu: `MSW/auth-signup.ts` (U2), `MSW/tests-authoring.ts` (U4), `MSW/tests-taking.ts` (U6), `MSW/prospect.ts` (U7), `MSW/tests-assignment.ts` (U8); đăng ký cả năm trong `MSW/index.ts` (U1)
- [x] T026 [P] Tạo tệp trang placeholder (export default, dùng `F/app/PlaceholderPage.tsx`) đúng thư mục của unit sở hữu: `F/features/auth/{RegisterPage,RegisterSentPage,VerifyEmailPage,GuardianPendingPage,ResendVerificationPage}.tsx`, `F/features/prospect/{ProspectHome,OfferingsPage,ConsultationPage}.tsx`, `F/features/tests/authoring/{TestLibraryPage,TestEditorPage,PreviewPage}.tsx`, `F/features/tests/taking/{PlacementPage,AttemptPage,ResultPage}.tsx`, `F/features/tests/grading/{GradingQueuePage,GradeAttemptPage}.tsx`, `F/features/tests/assignment/MyAssignedTestsPage.tsx`, `F/features/admin/placement/PlacementSettingPage.tsx`, `F/features/admin/consultations/ConsultationsPage.tsx` (U1)
- [x] T027 Đăng ký mọi route mới trong `F/app/router.tsx` bằng `lazy` + `page()`: public `/register`, `/register/sent`, `/verify-email`, `/guardian-pending`, `/resend-verification`; `/admin/tests`, `/admin/tests/:id/edit`, `/admin/tests/:id/preview`, `/admin/placement`, `/admin/consultations`, `/admin/grading`, `/admin/grading/:attemptId`; `/teacher/tests`, `/teacher/tests/:id/edit`, `/teacher/tests/:id/preview`, `/teacher/grading`, `/teacher/grading/:attemptId`; `/student/welcome`, `/student/placement`, `/student/attempts/:id`, `/student/attempts/:id/result`, `/student/offerings`, `/student/consultation`, `/student/tests` (NFR-PERF-08: trình soạn chỉ nằm trong chunk lazy) (U1)
- [x] T028 Thêm mục menu vào `F/app/AppLayout.tsx`: admin "Bài kiểm tra", "Chấm bài", "Test đầu vào", "Yêu cầu tư vấn"; teacher "Bài kiểm tra", "Chấm bài"; student "Test thử trình độ", "Gói mở bán", "Tư vấn", "Bài kiểm tra được giao"; thêm cờ `prospect: boolean` cho từng mục student (true: Trang chào, Test thử, Gói mở bán, Tư vấn, Bài kiểm tra được giao, Gói học) và lọc menu khi `useQuery(['student-status'], getStudentStatus)` trả `prospect: true` (FR-S05, M-14) (U1)
- [x] T029 [P] Test `F/features/auth/ForgotPasswordPage.test.tsx`: MSW trả 429 `RATE_LIMITED` → trang hiện thông điệp tiếng Việt của mã này, nút gửi không treo (U1)
- [x] T030 Sửa `F/features/auth/ForgotPasswordPage.tsx` hiện thông điệp `RATE_LIMITED` (kèm số phút từ `Retry-After` nếu có); thêm handler 429 tùy chọn trong `MSW/auth.ts` để dev thử (U1)

**Checkpoint U1/B1**: `./mvnw -B spotless:apply verify` xanh; FE `npm run lint && npx prettier --check src && npm run test -- --run && npm run build` xanh; forgot-password 429 thật.

---

## Phase 3: U2 — Tự đăng ký & xác thực email (B2) · US1 (P1) 🎯 MVP

**Goal**: người ngoài đăng ký, nhận email, xác thực, đăng nhập thành học viên tiềm năng và thấy trang chào; người dưới
16 tuổi chờ đồng ý người giám hộ; giáo vụ lọc học viên theo nguồn và ghi đồng ý. Story S-US1.1–S-US1.9, S-X.2 (token).

**Independent Test** (quickstart §3 bước 1–6): đăng ký email mới → 202, Mailpit nhận email, đăng nhập trước khi xác thực
→ 403 `EMAIL_NOT_VERIFIED`; bấm link → `ACTIVE`, bấm lại → 410, gửi lại thì link cũ mất hiệu lực; đăng ký lại email đã
hoạt động → 202 giống hệt, chủ email nhận thư; 6 lần/IP/giờ → lần 6 nhận 429; người 14 tuổi → sau xác thực đăng nhập
nhận 403 `GUARDIAN_CONSENT_PENDING`, giáo vụ nhận thông báo, ghi đồng ý → `ACTIVE` + email; `GET /me/student-status`
→ `prospect: true`, đặt lịch bị chặn.

### Tests trước (U2)

- [x] T031 [P] [US1] IT `BT/identity/RegistrationIT.java`: `POST /api/v1/auth/register` với 4 nhánh (email mới, email đang `PENDING_EMAIL_VERIFICATION`, email `ACTIVE` tự đăng ký, email tài khoản giáo vụ tạo) → cùng status 202 và body giống hệt; email mới tạo `user_account(status=PENDING_EMAIL_VERIFICATION, signup_source=SELF, role=STUDENT)` + đúng 1 `policy_consent` trong cùng giao dịch; `acceptedPolicyVersion` khác `app.privacy.policy-version` → 400; đăng ký lại email đang chờ → ghi đè họ tên, ngày sinh, mật khẩu, token cũ bị thu hồi (M-5); email `ACTIVE` → không tạo tài khoản, phát `SignupAttemptOnExistingAccount`; 2 request song song cùng email mới → cả hai 202, đúng 1 tài khoản; lần 6 cùng IP trong 1 giờ → 429 (quickstart bước 4); lần 4 cùng email trong 1 giờ → 429 (P-1); chênh trung vị thời gian phản hồi giữa các nhánh < 50 ms qua 20 lần đo (có dung sai) (NFR-SEC-04, SEC-05, PRIV-01) (U2)
- [x] T032 [P] [US1] IT `BT/identity/EmailVerificationIT.java`: `POST /api/v1/auth/verify-email` token đúng → `{status: "ACTIVE"}` (≥ 16 tuổi) hoặc `{status: "AWAITING_GUARDIAN_CONSENT"}` (< 16 tuổi theo `app.privacy.guardian-consent-under-age`); dùng lại → 410 `TOKEN_INVALID`; token sai → 410; tiến `Clock` 24 h + 1 s → 410; `resend-verification` cấp token mới thì token cũ → 410; 2 luồng song song cùng token → đúng 1 × 200 và 1 × 410; `resend-verification` luôn 202 (email không tồn tại cũng vậy), lần 2 trong 60 s → 429, lần 4 trong 1 giờ → 429; DB chỉ chứa SHA-256 của token (NFR-SEC-06) (U2)
- [x] T033 [P] [US1] Mở rộng `BT/identity/AuthFlowIT.java`: login mật khẩu đúng + `PENDING_EMAIL_VERIFICATION` → 403 `EMAIL_NOT_VERIFIED`, không có access token, không có `Set-Cookie` refresh; mật khẩu đúng + `AWAITING_GUARDIAN_CONSENT` (tự đăng ký) → 403 `GUARDIAN_CONSENT_PENDING`; mật khẩu sai với tài khoản đang chờ → lỗi chung 401 như cũ; login sai lần 11 cùng email trong 15 phút → 429; `GET /api/v1/me` có `signupSource` (NFR-SEC-07, contract `/auth/login` rate limit) (U2)
- [x] T034 [P] [US1] Mở rộng `BT/identity/GuardianConsentIT.java`: `PUT /api/v1/students/{id}/guardian-consent` với tài khoản `SELF` đang `AWAITING_GUARDIAN_CONSENT` → `ACTIVE`, **không** phát `UserInvited`, phát `SelfSignupActivated(viaGuardianConsent=true)`; tài khoản `ADMIN` giữ luồng 001 (→ `INVITED` + lời mời); sau khi xác thực email của người dưới 16 tuổi, trong ≤ 5 s mọi ADMIN có bản ghi `notification` (Awaitility, `GuardianConsentPending`) (NFR-PERF-05) (U2)
- [x] T035 [P] [US1] IT `BT/identity/SelfSignupSecurityIT.java`: ba endpoint `/api/v1/auth/register`, `/verify-email`, `/resend-verification` gọi được không token; body thiếu trường/email sai định dạng → 400 `VALIDATION_FAILED` kèm `errors[]`; không cấp token phiên ở mọi nhánh; mọi endpoint 002 ngoài `/api/v1/auth/` gọi không token → 401 (NFR-SEC-01, SEC-11) (U2)
- [x] T036 [P] [US1] IT `BT/identity/UserSourceFilterIT.java`: `GET /api/v1/users?source=SELF` chỉ trả tài khoản tự đăng ký, `source=ADMIN` ngược lại; `status=PENDING_EMAIL_VERIFICATION` lọc được; `POST /api/v1/users` với email của tài khoản tự đăng ký → 409 `EMAIL_TAKEN` có `existingUserId` (R-10) (U2)
- [x] T037 [P] [US1] IT `BT/catalog/StudentStatusIT.java`: `GET /api/v1/me/student-status` → `prospect: true` khi chưa có ghi danh, vẫn `true` khi có ghi danh `PENDING_PAYMENT` hoặc `CANCELLED` chưa từng kích hoạt (M-1), `false` khi có ghi danh có `activated_at`; `pendingSelfEnrollmentId` = null (U7 bổ sung); học viên tiềm năng `POST` đặt lịch → bị chặn như 001 (quickstart bước 6) (U2)
- [x] T038 [P] [US1] Unit test `BT/notification/internal/IdentityNotificationListenerTest.java`: `EmailVerificationRequested` → template `verify-email`, link `frontendUrl + "/verify-email?token=" + rawToken`, dedupe `user:{id}:verify:{tokenId}`, gọi `notify(..., essential=true)`; `SignupAttemptOnExistingAccount` → template `signup-attempt-existing`, dedupe `user:{id}:signup-existing:{yyyyMMddHH}`; `GuardianConsentPending` → mỗi `findAdmins()` một dispatch template `guardian-pending-admin` + `InApp`; `SelfSignupActivated(viaGuardianConsent=true)` → template `self-signup-ready`, `false` → không gửi (NFR-REL-08) (U2)
- [x] T039 [P] [US1] Mở rộng `BT/identity/LogPrivacyIT.java` với `OutputCaptureExtension`: luồng register → verify → resend không ghi mật khẩu, token thô hay link xác thực ra log (NFR-PRIV-03) (U2)
- [x] T040 [US1] Điền `rowsIdentity002()` trong `BT/security/AuthorizationMatrixIT.java`: `GET /me/student-status` (S, PROSPECT → 200; A, T → 403), `GET /users?source=SELF` (A → 200; còn lại 403), `PUT /students/{id}/guardian-consent` giữ dòng 001 (U2)

### Backend (U2)

- [x] T041 [US1] Migration `MIG/V202611191210__identity_self_signup.sql`: `ALTER TABLE user_account DROP CONSTRAINT user_account_status_check, ADD CONSTRAINT user_account_status_check CHECK (status IN ('AWAITING_GUARDIAN_CONSENT','INVITED','ACTIVE','INACTIVE','PENDING_EMAIL_VERIFICATION'))`; `ADD COLUMN signup_source VARCHAR(10) NOT NULL DEFAULT 'ADMIN' CHECK (signup_source IN ('ADMIN','SELF'))`; index `(role, signup_source, status)`; `ALTER TABLE auth_token DROP CONSTRAINT auth_token_type_check, ADD CONSTRAINT auth_token_type_check CHECK (type IN ('INVITE','PASSWORD_RESET','REFRESH','EMAIL_VERIFY'))` (U2)
- [x] T042 [P] [US1] Thêm `PENDING_EMAIL_VERIFICATION` vào `B/identity/UserStatus.java`; enum `B/identity/SignupSource.java` (`ADMIN`, `SELF`); `Type.EMAIL_VERIFY` trong `B/identity/internal/AuthToken.java` (U2)
- [x] T043 [US1] Sửa `B/identity/internal/UserAccount.java`: cột `signupSource`; factory `selfRegistered(email, fullName, dob, phone, timezone, passwordHash)` (STUDENT, `PENDING_EMAIL_VERIFICATION`, `SELF`); `overwritePendingRegistration(fullName, dob, phone, passwordHash)` chỉ khi đang `PENDING_EMAIL_VERIFICATION`; `verifyEmail(boolean needsGuardianConsent)` → `ACTIVE` hoặc `AWAITING_GUARDIAN_CONSENT`; `activateAfterGuardianConsent()` cho nhánh `SELF` (U2)
- [x] T044 [P] [US1] Tạo 4 event record public: `B/identity/EmailVerificationRequested.java` (`userId, email, fullName, tokenId, rawToken`), `B/identity/SignupAttemptOnExistingAccount.java` (`userId`), `B/identity/GuardianConsentPending.java` (`userId`), `B/identity/SelfSignupActivated.java` (`userId, viaGuardianConsent`) (U2)
- [x] T045 [US1] Tạo `B/identity/internal/EmailVerificationService.java`: `issue(UserAccount)` = `authTokens.revokeAll(user, EMAIL_VERIFY, now)` rồi lưu token 256 bit (SHA-256 qua `TokenHasher`, TTL `app.auth.email-verify-ttl`) và phát `EmailVerificationRequested`; `verify(rawToken)` = `findByTokenHashAndType` + `markUsedIfUnused` (0 dòng → 410 `TOKEN_INVALID`), gọi `user.verifyEmail(needsGuardianConsent)` (tuổi theo `UserAccount.ageAt` và `PrivacyProperties`), phát `GuardianConsentPending` khi chờ; `resend(email, ip)` = rate limit `resend-email` + `resend-interval` rồi chỉ cấp lại khi tài khoản đang `PENDING_EMAIL_VERIFICATION`, luôn trả bình thường (U2)
- [x] T046 [US1] Tạo `B/identity/internal/RegistrationService.java` `@Transactional register(RegisterCommand, ip)`: thứ tự đúng SEC-04 — rate limit `register-ip` (5/giờ) và `register-email` (3/giờ) → validate (`PasswordPolicy.check`, giới hạn 72 byte, `acceptedPolicyVersion` = phiên bản hiện hành, ngày sinh không ở tương lai) → **luôn một** `passwordEncoder.encode` → nhánh: email mới tạo `UserAccount.selfRegistered` + `PolicyConsent` rồi `EmailVerificationService.issue`; email đang chờ thì `overwritePendingRegistration` + thêm `PolicyConsent` nếu phiên bản đổi + `issue`; email đã có ở trạng thái khác thì phát `SignupAttemptOnExistingAccount`; bắt `DataIntegrityViolationException` của `user_account_email_uq` và trả như thường (U2)
- [x] T047 [US1] Thêm endpoint vào `B/identity/internal/web/AuthController.java`: `POST /api/v1/auth/register` (record `RegisterRequest {fullName ≤150, email, dateOfBirth, password, phone? ≤20, acceptedPolicyVersion, timezone}` có `@Valid`, IP từ `request.getRemoteAddr()`) → 202 body rỗng; `POST /api/v1/auth/verify-email` `{token}` → `{status}`; `POST /api/v1/auth/resend-verification` `{email}` → 202 (U2)
- [x] T048 [US1] Sửa `B/identity/internal/AuthService.java` `login`: rate limit `login-ip` (30/15 phút) trước mọi truy vấn; so mật khẩu (giữ `dummyHash` khi không có user); sai → lỗi chung + đếm `login-failed-email` (10/15 phút, vượt → 429); đúng mà `PENDING_EMAIL_VERIFICATION` → `BusinessException(EMAIL_NOT_VERIFIED)`, đúng mà `AWAITING_GUARDIAN_CONSENT` và `signupSource=SELF` → `GUARDIAN_CONSENT_PENDING`, **trước** khi cấp token; không đổi `isActive()`, `recordLogin`, `refresh`, `ConsentGateFilter` (NFR-SEC-07) (U2)
- [x] T049 [US1] Sửa `B/identity/internal/privacy/GuardianConsentService.java` `save`: nhánh `signupSource == SELF` và đang `AWAITING_GUARDIAN_CONSENT` → `user.activateAfterGuardianConsent()` + phát `SelfSignupActivated(userId, true)`, không gọi `issueInvite`; nhánh `ADMIN` giữ nguyên (FR-S04) (U2)
- [x] T050 [P] [US1] Sửa `B/identity/internal/UserAdminService.java`: `create` khi trùng email ném `EMAIL_TAKEN` kèm `withDetail("existingUserId", id)`; `list` nhận `source`; thêm tham số `SignupSource source` (nullable) vào `UserDirectory.search(role, status, source, q)` ở `B/identity/UserDirectory.java` và `B/identity/internal/UserDirectoryImpl.java`, cập nhật chỗ gọi hiện có ở `B/catalog/internal/profile/ProfileService.java` truyền `null`; `B/identity/UserView.java` thêm `signupSource` (U2)
- [x] T051 [US1] Sửa `B/identity/internal/web/UserAdminController.java` (`GET /users?source=SELF|ADMIN`, `status` nhận `PENDING_EMAIL_VERIFICATION`) và `B/identity/internal/web/MeController.java` (`GET /me` thêm `signupSource`) (U2)
- [x] T052 [P] [US1] Tạo `B/catalog/internal/web/StudentStatusController.java` `GET /api/v1/me/student-status` (`@PreAuthorize("hasRole('STUDENT')")`) trả `{prospect, pendingSelfEnrollmentId: null}`; truy vấn `existsByStudentIdAndActivatedAtIsNotNull` trong `B/catalog/internal/enrollment/EnrollmentRepository.java` (R-01, M-1) (U2)
- [x] T053 [US1] Thêm 4 handler `@ApplicationModuleListener` vào `B/notification/internal/IdentityNotificationListener.java` theo `IdentityNotificationListenerTest` (verify gọi `notify(..., essential=true)` — lời gọi `true` duy nhất trong code) (U2)
- [x] T054 [P] [US1] Tạo 4 template email tiếng Việt: `TPL/verify-email.html` (link, hạn 24 giờ, gợi ý kiểm tra thư rác), `TPL/signup-attempt-existing.html` (link `/login` và `/forgot-password`, không nhắc dữ liệu tài khoản), `TPL/guardian-pending-admin.html` (họ tên, link `/admin/users?status=AWAITING_GUARDIAN_CONSENT`), `TPL/self-signup-ready.html` (theo mẫu `TPL/invite.html`) (U2)

### Frontend (U2)

- [x] T055 [P] [US1] Test `F/features/auth/RegisterPage.test.tsx`: validate zod tại từng ô (email, mật khẩu theo chính sách, ngày sinh, ô đồng ý bắt buộc có link `/policy`); gửi thành công → điều hướng `/register/sent`; 429 → thông điệp `RATE_LIMITED` (NFR-UX-02) (U2)
- [x] T056 [P] [US1] Test `F/features/auth/VerifyEmailPage.test.tsx`: `?token=` hợp lệ → `ACTIVE` hiện nút đăng nhập, `AWAITING_GUARDIAN_CONSENT` → điều hướng `/guardian-pending`; 410 → thông báo link hết hiệu lực + link `/resend-verification` (U2)
- [x] T057 [P] [US1] Test `F/features/auth/LoginPage.test.tsx`: 403 `EMAIL_NOT_VERIFIED` → hiện nút "Gửi lại email xác thực"; 403 `GUARDIAN_CONSENT_PENDING` → điều hướng `/guardian-pending`; có link "Đăng ký" (U2)
- [x] T058 [P] [US1] Test `F/app/RequireRole.test.tsx`: STUDENT có `prospect: true` mở `/student` hoặc `/student/book` → chuyển `/student/welcome`; `prospect: false` giữ hành vi cũ (FR-S05) (U2)
- [x] T059 [P] [US1] Viết handler `MSW/auth-signup.ts`: register 202, verify-email (token `expired` → 410), resend 202, login trả 403 hai mã theo email mẫu, `GET /me/student-status` (U2)
- [x] T060 [US1] Thay placeholder `F/features/auth/RegisterPage.tsx` (form react-hook-form + zod: họ tên, email, ngày sinh, mật khẩu, SĐT tùy chọn, ô đồng ý với `PolicyLink`; lấy `acceptedPolicyVersion` từ `GET /auth/policy`, `timezone` từ `Intl`; dùng `AuthCard`) và `F/features/auth/RegisterSentPage.tsx` (thông báo kiểm tra email/thư rác + nút gửi lại) (U2)
- [x] T061 [P] [US1] Thay placeholder `F/features/auth/VerifyEmailPage.tsx`, `F/features/auth/GuardianPendingPage.tsx` (hướng dẫn: trung tâm sẽ liên hệ phụ huynh, không có menu), `F/features/auth/ResendVerificationPage.tsx` (U2)
- [x] T062 [US1] Sửa `F/features/auth/LoginPage.tsx`: link "Đăng ký" cạnh "Quên mật khẩu"; xử lý 403 `EMAIL_NOT_VERIFIED` (nút gửi lại gọi `resendVerification`) và `GUARDIAN_CONSENT_PENDING` (điều hướng) (U2)
- [x] T063 [US1] Sửa `F/app/RequireRole.tsx` thêm nhánh học viên tiềm năng: với STUDENT gọi `getStudentStatus`; `prospect` mà vào route ngoài tập cho phép (`welcome`, `placement`, `attempts/*`, `offerings`, `consultation`, `tests`, `packages`, thông báo, hồ sơ) → `Navigate` tới `/student/welcome` (backend vẫn chặn) (U2)
- [x] T064 [P] [US1] Thay placeholder `F/features/prospect/ProspectHome.tsx`: lời chào, 3 lối vào bằng chữ (Làm test thử, Xem gói mở bán, Yêu cầu tư vấn), chỗ trống cho thẻ ghi danh chờ (U7 điền) (U2)
- [x] T065 [US1] Sửa `F/features/admin/users/UsersPage.tsx` (bộ lọc "Nguồn": Tất cả / Tự đăng ký / Giáo vụ tạo; trạng thái thêm "Chờ xác thực email") và `F/features/admin/users/CreateUserDialog.tsx` (409 `EMAIL_TAKEN` có `existingUserId` → link "Mở hồ sơ hiện có" tới `/admin/students/{id}`) (FR-S06) (U2)

**Checkpoint U2**: quickstart bước 1–6 chạy được; `RegistrationIT`, `EmailVerificationIT`, `AuthFlowIT`, `GuardianConsentIT`, `SelfSignupSecurityIT`, matrix xanh.

---

## Phase 4: U3 — Ngân hàng đề, BE soạn bài, phiên bản, âm thanh (B2) · US2 (P1) 🎯 MVP, S-US5.1

**Goal**: API soạn bài đầy đủ: thư viện, nháp, lưu cả bản nháp, kiểm lỗi, xuất bản tạo phiên bản, gỡ xuất bản,
nhân bản, xóa bài chưa xuất bản, xem trước/chấm thử, tải và phát âm thanh, đặt bài test đầu vào công khai; seed demo.

**Independent Test** (quickstart §3 bước 7, qua API): giáo vụ tạo bài đủ 4 loại câu (một đáp án, nhiều đáp án,
tự luận, nhóm nghe) và tải âm thanh lên; xuất bản bài có lỗi → 422 `TEST_INVALID` kèm `issues`; sửa rồi xuất bản → phiên bản 1.

### Tests trước (U3)

- [x] T066 [P] [US2] Unit test `BT/learning/internal/test/scoring/TestScoringTest.java` (viết trước, ≥ 30 ca, NFR-REL-01): SINGLE đúng = đủ điểm, sai/bỏ trống = 0; MULTI chỉ đủ điểm khi tập chọn = tập đúng (thiếu, thừa, rỗng → 0); ESSAY chưa chấm → pending; điểm theo kỹ năng `earned/max`; kỹ năng 0 câu → không có dòng ("Chưa đánh giá"); kỹ năng còn tự luận chưa chấm → `pending=true`, `cefr=null`; CEFR theo `round(đạt/tối đa×100, 2)` với cận `{20,40,60,75,90}`: 19,99% → A1, 20% → A2, 39,99% → A2, 40% → B1, 74,99% → B2, 75% → C1, 89,99% → C1, 90% → C2; mức tổng (M-20) từ tổng phần trăm các câu **đã chấm**; thang 0–10 làm tròn 0,1 `HALF_UP` (ca x,x5); mọi phép tính `BigDecimal` (U3)
- [x] T067 [P] [US2] Unit test `BT/learning/internal/test/scoring/CefrBandsTest.java`: mặc định `{20,40,60,75,90}`; mảng không đủ 5 phần tử hoặc không tăng ngặt hoặc ngoài 0–100 → không hợp lệ (U3)
- [x] T068 [P] [US2] Unit test `BT/learning/internal/test/authoring/TestValidatorTest.java`: mỗi lỗi FR-S12 (kể cả M-9) sinh đúng một `ValidationIssue{path, code, message}`: `TEST_EMPTY`, `QUESTION_PROMPT_MISSING`, `QUESTION_SKILL_MISSING`, `QUESTION_POINTS_INVALID`, `CHOICE_NO_CORRECT`, `CHOICE_OPTION_EMPTY`, `CHOICE_OPTION_DUPLICATE`, `CHOICE_OPTION_COUNT` (SINGLE 2–6, MULTI 2–8), `SINGLE_MULTIPLE_CORRECT`, `LISTENING_AUDIO_MISSING`, `GROUP_NO_QUESTIONS` (nghe/đọc), `READING_PASSAGE_MISSING`, `PLACEMENT_DURATION_MISSING` (purpose `PLACEMENT`/`BOTH`), `CEFR_BANDS_NOT_ASCENDING`; `path` dạng `groups[1].questions[0].options[2]`; bài hợp lệ → danh sách rỗng (U3)
- [x] T069 [P] [US2] Unit test `BT/learning/internal/test/authoring/AudioFileInspectorTest.java`: nhận mp3 (ID3 hoặc khung MPEG `FF Fx`), m4a (`ftyp` ở byte 4), wav (`RIFF....WAVE`), webm (EBML `1A 45 DF A3`) khi đuôi khớp; tệp `.exe` đổi đuôi `.mp3` → `FILE_TYPE_NOT_ALLOWED`; đuôi `.ogg` → `FILE_TYPE_NOT_ALLOWED`; chỉ đọc ≤ 16 byte đầu (NFR-SEC-08) (U3)
- [x] T070 [P] [US2] Unit test domain `BT/learning/internal/test/authoring/TestVersionTest.java`: `requireDraft()` trên phiên bản có `publishedAt` → `TEST_NOT_EDITABLE`; xuất bản đặt `publishedAt`, `test.currentVersionId`, xóa `draftVersionId`, `number` tăng 1; sao chép sâu sang nháp giữ `audio_asset_id` dùng chung (NFR-REL-06) (U3)
- [x] T071 [US2] IT `BT/learning/TestAuthoringIT.java`: A `POST /tests {title, purpose}` → bài `DRAFT`, scope `LIBRARY`, có nháp v1; T tạo → scope `PRIVATE`, T chọn `PLACEMENT` → 400; `PUT /tests/{id}/draft` lưu cả cây (thứ tự theo mảng), trả `{savedAt, issues}`; >6 lựa chọn SINGLE hoặc >8 MULTI → 400; publish bài lỗi → 422 `TEST_INVALID` + `issues`; publish hợp lệ → phiên bản 1; `GET /tests/{id}/draft` sau xuất bản tạo nháp mới từ bản hiện hành; publish lần 2 → phiên bản 2, nội dung phiên bản 1 không đổi; unpublish bài đang là test công khai → 409 `INVALID_STATE_TRANSITION` (M-8); duplicate: T nhân bản bài thư viện → bài `PRIVATE` của T, A nhân bản bài riêng → `LIBRARY` (M-15); `DELETE` bài chưa từng xuất bản → 204, đã xuất bản → 409 `INVALID_STATE_TRANSITION` (NFR-PRIV-06); `GET /tests` của T không thấy bài riêng của giáo viên khác hay bài thư viện chưa xuất bản (U3)
- [x] T072 [P] [US2] IT `BT/learning/TestMediaIT.java`: `POST /test-media` mp3 hợp lệ → `{assetId, contentType, sizeBytes}`, key lưu dạng `audio/{uuid}`; `.exe` đổi đuôi → 422 `FILE_TYPE_NOT_ALLOWED`; 21 MB → 413 `FILE_TOO_LARGE`; `GET /test-media/{assetId}` với `Range: bytes=0-1023` → 206 + `Content-Range`; header `X-Content-Type-Options: nosniff`, `Content-Disposition: inline`, `Cache-Control: private, no-store`, `Content-Type` lấy từ bản ghi; giáo viên khác (không phải người tải) → 404 (NFR-PERF-03, SEC-08, SEC-09) (U3)
- [x] T073 [P] [US2] IT `BT/learning/TestPreviewIT.java`: `POST /tests/{id}/preview` trả đề của bản nháp không có khóa `correct`, `correctOptionIds`, `explanation`, `rubric`; `POST /tests/{id}/preview/score` trả điểm trắc nghiệm và CEFR, không tạo bản ghi nào trong DB (NFR-SEC-03) (U3)
- [x] T074 [P] [US2] IT `BT/learning/PlacementSettingIT.java`: `PUT /placement/setting {testId}` với bài chưa xuất bản hoặc purpose `TEACHING` → 400 `VALIDATION_FAILED`; bài `PUBLISHED` purpose `PLACEMENT`/`BOTH` → lưu, `GET` trả `{testId, testTitle}`; `{testId: null}` bỏ cài đặt (U3)
- [x] T075 [US2] Điền `rowsAuthoring002()` trong `BT/security/AuthorizationMatrixIT.java` cho mọi endpoint "learning — soạn bài" kể cả `POST /tests/{id}/preview/score` (nfr P-5) và `GET/PUT /placement/setting`: A 200; T chủ 200, T khác 404; S, PROSPECT 403; `GET /test-media/{assetId}` với 6 actor (U3)

### Backend (U3)

- [x] T076 [US2] Migration `MIG/V202611191220__learning_test_authoring.sql` theo data-model.md: `test` (`title VARCHAR(200) NOT NULL`, `purpose VARCHAR(12) NOT NULL CHECK IN ('PLACEMENT','TEACHING','BOTH')`, `scope VARCHAR(10) NOT NULL CHECK IN ('LIBRARY','PRIVATE')`, `owner_id UUID NOT NULL`, `status VARCHAR(12) NOT NULL CHECK IN ('DRAFT','PUBLISHED','UNPUBLISHED')`, `current_version_id UUID`, `draft_version_id UUID`; index `(scope, status)`, `(owner_id)`); `test_version` (`test_id UUID NOT NULL REFERENCES test`, `number INT NOT NULL`, `UNIQUE (test_id, number)`, `description TEXT`, `duration_minutes INT`, `cefr_bands INT[] NOT NULL DEFAULT '{20,40,60,75,90}'` CHECK `array_length(cefr_bands,1) = 5`, `shuffle_options BOOLEAN NOT NULL DEFAULT false`, `published_at TIMESTAMPTZ`); `test_group` (`version_id UUID NOT NULL`, `position INT NOT NULL`, `kind VARCHAR(10) NOT NULL CHECK IN ('SINGLE','LISTENING','READING')`, `passage TEXT`, `audio_asset_id UUID`, `max_plays INT`); `test_question` (`group_id UUID NOT NULL`, `position INT NOT NULL`, `type VARCHAR(12) NOT NULL CHECK IN ('SINGLE_CHOICE','MULTI_CHOICE','ESSAY')`, `prompt TEXT NOT NULL`, `skill VARCHAR(16) NOT NULL CHECK IN ('LISTENING','SPEAKING','READING','WRITING','GRAMMAR_VOCAB')`, `points NUMERIC(6,2) NOT NULL CHECK (points > 0)`, `explanation TEXT`, `rubric TEXT`, `word_limit INT`); `test_option` (`question_id`, `position`, `text TEXT NOT NULL`, `correct BOOLEAN NOT NULL`); `test_audio_asset` (`owner_id UUID NOT NULL`, `storage_key VARCHAR(200) NOT NULL UNIQUE`, `content_type`, `size_bytes BIGINT CHECK (size_bytes <= 20971520)`, `original_name VARCHAR(255)`, `duration_seconds INT`); `placement_setting` một dòng (`test_id UUID`, `updated_by UUID`, `updated_at`; cột `singleton BOOLEAN NOT NULL DEFAULT true UNIQUE CHECK (singleton)` và INSERT dòng duy nhất); index `test_question(group_id, position)`, `test_option(question_id)`, `test_group(version_id, position)` (NFR-PERF-01) (U3)
- [x] T077 [P] [US2] Entity + repository trong `B/learning/internal/test/authoring/`: `Test.java`, `TestVersion.java` (`requireDraft()`, `publish(number, now)`, `deepCopyAsDraft()`), `TestGroup.java`, `TestQuestion.java`, `TestOption.java`, `AudioAsset.java`, enum `TestPurpose`, `TestScope`, `TestStatus`, `GroupKind`, `QuestionType`, `Skill`; repository `TestRepository`, `TestVersionRepository` (fetch join phiên bản → nhóm → câu → lựa chọn trong 1 truy vấn), `AudioAssetRepository` (U3)
- [x] T078 [P] [US2] Tạo `B/learning/internal/test/scoring/CefrBands.java` (record 5 cận dưới, `DEFAULT`, `isAscending()`, `levelOf(BigDecimal percent)`), `B/learning/internal/test/scoring/TestScoring.java` (hàm thuần: đầu vào là cây câu + câu trả lời + điểm tự luận đã chấm; đầu ra `ScoringResult {perQuestionPoints, skills[{skill, earned, max, pending, cefr}], score, maxScore, overallCefr, score10}`), record `ScoringResult`, `SkillResult` (NFR-REL-01) (U3)
- [x] T079 [US2] Tạo `B/learning/internal/test/authoring/TestValidator.java` + record `ValidationIssue` theo bảng mã ở test validator; `TestValidator.validate(TestVersion, TestPurpose)` dùng cho `PUT draft` (trả `issues`) và publish (U3)
- [x] T080 [US2] Tạo `B/learning/internal/test/authoring/TestAuthoringService.java`: `list(purpose, status, scope, q, caller)` lọc theo người gọi trong SQL (A: thư viện + mọi bài riêng; T: thư viện đã xuất bản + bài riêng của mình); `create` (T → `PRIVATE`, cấm `PLACEMENT`); `getDraft` (chưa có nháp → `deepCopyAsDraft` từ bản hiện hành, R-13); `saveDraft` (thay toàn bộ cây của `draft_version_id`, kiểm tối thiểu, trả `issues`); `publish` (422 `TEST_INVALID` + `withDetail("issues", …)`); `unpublish` (chặn khi là `placement_setting.test_id`, M-8); `duplicate` (theo M-15, dùng chung asset); `delete` (chỉ khi chưa từng có `current_version_id`); quyền chủ: không phải chủ và không phải A → 404 (U3)
- [x] T081 [P] [US2] Tạo `B/learning/internal/test/authoring/AudioFileInspector.java` (magic bytes + đuôi) và `B/learning/internal/test/authoring/AudioAssetService.java` (`upload(MultipartFile, owner)`: kiểm → `fileStorage.put("audio/" + UUID, …)` → lưu `AudioAsset`; không lấy phần nào của tên tệp làm key) (NFR-SEC-08) (U3)
- [x] T082 [P] [US2] Tạo `B/learning/internal/test/authoring/MediaAccessPolicy.java`: `canRead(assetId, caller)` = chủ asset hoặc ADMIN hoặc người soạn bài có phiên bản dùng asset; để điểm mở rộng cho người có lượt làm (U5) và lần giao (U8) (NFR-SEC-09) (U3)
- [x] T083 [P] [US2] Tạo DTO trong `B/learning/internal/test/`: `authoring/AuthoringView.java` (đủ nội dung kể cả đáp án, cho người soạn) và `delivery/PaperView.java` (đề cho người làm: nhóm, câu, lựa chọn `{id, text}` theo thứ tự, xáo trộn khi `shuffle_options`; **không** có trường `correct`, `explanation`, `rubric` ở kiểu dữ liệu; U5 dùng lại) (NFR-SEC-03) (U3)
- [x] T084 [P] [US2] Tạo `B/learning/internal/test/placement/PlacementSetting.java`, `PlacementSettingRepository.java`, `PlacementSettingService.java` (`get`, `set(testId, admin)`: bài phải `PUBLISHED` và purpose `PLACEMENT`/`BOTH`; `isPublicPlacement(testId)` cho M-8) (FR-S15) (U3)
- [x] T085 [US2] Tạo `B/learning/internal/test/web/TestController.java`: `GET /api/v1/tests`, `POST /tests`, `GET /tests/{id}`, `GET/PUT /tests/{id}/draft`, `POST /tests/{id}/publish`, `/unpublish`, `/duplicate`, `DELETE /tests/{id}`, `POST /tests/{id}/preview` (trả `PaperView`), `POST /tests/{id}/preview/score` (gọi `TestScoring`, không lưu); `@PreAuthorize("hasAnyRole('ADMIN','TEACHER')")` (U3)
- [x] T086 [US2] Tạo `B/learning/internal/test/web/TestMediaController.java`: `POST /api/v1/test-media` (multipart `file`, A/T) và `GET /api/v1/test-media/{assetId}` (`isAuthenticated()`, kiểm `MediaAccessPolicy` → 404; trả `ResponseEntity<Resource>` để Spring xử lý Range 206; header `nosniff`, `Content-Disposition: inline`, `Cache-Control: private, no-store`, `Content-Type` từ bản ghi) (NFR-PERF-03) (U3)
- [x] T087 [US2] Tạo `B/learning/internal/test/web/PlacementSettingController.java`: `GET/PUT /api/v1/placement/setting` (`hasRole('ADMIN')`) (U3)
- [x] T088 [P] [US2] Seed `B/learning/internal/seed/TestDemoSeed.java` (profile `demo-seed`): bài test đầu vào ~20 câu đã xuất bản (Ngữ pháp/Từ vựng, 1 nhóm đọc, 1 nhóm nghe, 1 câu tự luận Viết, thời gian 30 phút) đặt làm test công khai; một bài mục đích `TEACHING`; tệp mp3 ngắn `RES/demo/audio/listening-1.mp3` đưa qua `FileStorage` (quickstart §2) (U3)

**Checkpoint U3**: quickstart bước 7 chạy qua API; `TestScoringTest`, `TestValidatorTest`, `TestAuthoringIT`, `TestMediaIT`, matrix xanh.

---

## Phase 5: U4 — Trình soạn FE (B2) · US2 (P1) 🎯 MVP, S-US5.1

**Goal**: giáo vụ/giáo viên soạn bài trên giao diện: thư viện, trình soạn kéo thả có tự lưu và hoàn tác, 5 loại câu/nhóm,
tải và nghe thử âm thanh, danh sách lỗi xuất bản, xem trước như người làm, cài đặt test đầu vào công khai.
Làm trên MSW `tests-authoring.ts`, cuối B2 nối API U3.

**Independent Test** (quickstart §3 bước 7 trên giao diện): tạo bài 4 loại câu + âm thanh, bấm Xuất bản khi còn lỗi
→ danh sách lỗi, bấm từng lỗi nhảy tới chỗ sai; sửa xong xuất bản → "Đã xuất bản" phiên bản 1 trong thư viện.

### Tests trước (U4)

- [x] T089 [P] [US2] Test reducer `F/features/tests/authoring/editorReducer.test.ts`: thêm 5 loại (một đáp án, nhiều đáp án, tự luận, nhóm nghe, nhóm đọc) với mặc định `skill=GRAMMAR_VOCAB`, `points=1`, 2 lựa chọn trống; nhân bản câu; xóa rồi hoàn tác khôi phục đúng vị trí; lên/xuống câu và lựa chọn; SINGLE chỉ giữ một `correct`; tổng điểm theo kỹ năng (NFR-UX-01) (U4)
- [x] T090 [P] [US2] Test `F/features/tests/authoring/TestEditorPage.test.tsx` (fake timers): sửa → sau 1,5 s gọi `PUT /tests/{id}/draft` đúng một lần, chỉ báo "Đang lưu" → "Đã lưu"; Xuất bản trả 422 → hiện danh sách `issues`, bấm một lỗi đưa focus tới ô theo `path`; thanh tổng điểm theo kỹ năng luôn hiện (U4)
- [x] T091 [P] [US2] Test `F/features/tests/authoring/SortableQuestionList.test.tsx`: sắp xếp câu và lựa chọn chỉ bằng bàn phím (nút lên/xuống, `KeyboardSensor`), không dùng chuột (NFR-UX-05) (U4)
- [x] T092 [P] [US2] Test `F/features/tests/authoring/AudioUploader.test.tsx`: tệp `.ogg` hoặc > 20 MB bị chặn phía client trước khi gửi; tải thành công hiện trình phát `<audio preload="metadata">`; 422/413 từ server hiện thông điệp tiếng Việt (U4)
- [x] T093 [P] [US2] Test `F/features/tests/shared/QuestionRenderer.test.tsx`: render đủ 3 loại câu và 2 loại nhóm từ `PaperView`; không có phần tử nào hiện đáp án đúng; câu tự luận đếm số từ và cảnh báo khi vượt `wordLimit` (M-21) (U4)

### Implementation (U4)

- [x] T094 [US2] Thêm `@dnd-kit/core` và `@dnd-kit/sortable` (bản ổn định mới nhất, hỗ trợ React 19) vào `frontend/package.json` bằng `npm install`, cập nhật `frontend/package-lock.json`; chỉ import trong `F/features/tests/authoring/` (NFR-MAINT-04, PERF-08) (U4)
- [x] T095 [P] [US2] Viết handler `MSW/tests-authoring.ts` theo contract: danh sách bài, tạo, draft GET/PUT (trả `issues`), publish (bài có tiêu đề chứa "lỗi" → 422 `TEST_INVALID`), unpublish, duplicate, delete, preview, preview/score, upload `test-media`, placement setting (U4)
- [x] T096 [P] [US2] Tạo `F/features/tests/authoring/editorReducer.ts` (state cây nháp + undo stack trong bộ nhớ phiên) (U4)
- [x] T097 [US2] Thay placeholder `F/features/tests/authoring/TestLibraryPage.tsx`: bảng bài với lọc mục đích/trạng thái/phạm vi và ô tìm; nút Tạo bài (giáo viên không có lựa chọn Test đầu vào), Nhân bản, Gỡ xuất bản, Xóa (chỉ bài chưa xuất bản); dùng chung cho `/admin/tests` và `/teacher/tests` (U4)
- [x] T098 [P] [US2] Tạo `F/features/tests/authoring/QuestionEditors.tsx`: `SingleChoiceEditor`, `MultiChoiceEditor`, `EssayEditor` (rubric, giới hạn từ), `GroupEditor` (nghe: `AudioUploader` + `maxPlays`; đọc: đoạn văn), sửa tại chỗ, chọn kỹ năng, điểm, giải thích (U4)
- [x] T099 [P] [US2] Tạo `F/features/tests/authoring/SortableQuestionList.tsx`: `@dnd-kit/sortable` cho câu và lựa chọn, tay kéo kèm nút lên/xuống có `aria-label` tiếng Việt (U4)
- [x] T100 [P] [US2] Tạo `F/features/tests/authoring/AudioUploader.tsx` (kiểm đuôi mp3/m4a/wav/webm và ≤ 20 MB trước khi gửi, gọi `uploadTestMedia`, nghe thử qua `testMediaUrl`) (U4)
- [x] T101 [P] [US2] Tạo `F/features/tests/authoring/SkillTotalsBar.tsx`, `F/features/tests/authoring/CefrBandsEditor.tsx` (5 ô cận dưới, cảnh báo không tăng dần), `F/features/tests/authoring/PublishIssuesPanel.tsx` (danh sách lỗi bấm để nhảy theo `path`) (U4)
- [x] T102 [US2] Thay placeholder `F/features/tests/authoring/TestEditorPage.tsx`: một trang gồm thông tin bài (mô tả, thời gian, xáo trộn lựa chọn, bảng CEFR), thanh "Thêm câu" 5 nút, danh sách nhóm/câu, tự lưu debounce 1,5 s qua hook `F/features/tests/authoring/useAutosave.ts`, nút Xem trước, Xuất bản (U4)
- [x] T103 [US2] Tạo `F/features/tests/shared/QuestionRenderer.tsx` (dùng lại ở U6, U8; render `PaperView`, nhận `value`/`onChange`, chế độ chỉ đọc) và thay placeholder `F/features/tests/authoring/PreviewPage.tsx` (làm thử như người làm, nút "Chấm thử" gọi `preview/score`, không giới hạn lượt nghe, M-13) (U4)
- [x] T104 [P] [US2] Thay placeholder `F/features/admin/placement/PlacementSettingPage.tsx`: chọn bài đã xuất bản purpose Test đầu vào/Cả hai làm test công khai, hoặc bỏ chọn (U4)
- [x] T105 [US2] Nối API (cuối B2, sau khi U3 merge): chạy BE local, `npm run gen:api`, chỉnh `F/lib/api/tests.ts` nếu lệch, bỏ `MSW/tests-authoring.ts` khỏi luồng chạy thật; Playwright smoke `E2E/test-authoring.spec.ts`: đăng nhập admin, tạo bài 4 loại câu + tải mp3, xuất bản lỗi → thấy danh sách lỗi, sửa, xuất bản → phiên bản 1 (U4)
- [ ] T106 [US2] Phiên thử SC-S03/NFR-UX-01 với ≥ 2 người (soạn bài 20 câu có ≥ 1 nhóm nghe, bấm giờ), ghi kết quả vào `specs/002-self-signup-placement-test/aidlc/build-test-U4.md` (U4)

**Checkpoint U4/B2**: U2, U3, U4 xanh CI + review; smoke soạn bài chạy với BE thật; quickstart bước 1–7.

---

## Phase 6: U5 — Làm bài, chấm & test đầu vào, BE (B3) · US3 (P1) 🎯 MVP

**Goal**: học viên (tiềm năng hoặc đang học) làm test đầu vào: bắt đầu, đồng hồ server, lưu từng câu, đếm lượt nghe,
báo lỗi âm thanh, nộp, tự nộp, kết quả CEFR theo kỹ năng + mức tổng, thời hạn làm lại và cho làm lại sớm; giáo vụ
giao chấm, chấm tự luận; kết quả sơ bộ trong hồ sơ năng lực; ẩn danh hóa bài làm.

**Independent Test** (quickstart §3 bước 8–11, 17 phần bài làm, 18): tải lại thì đồng hồ không đặt lại; nghe quá
`maxPlays` → 409; JSON đề không có đáp án; hết giờ → job tự nộp, kết quả có CEFR theo kỹ năng, mức tổng, Viết "Đang
chờ chấm"; giáo vụ giao giáo viên chấm → chấm → `COMPLETED` + email; làm lại ngay → 409 `RETAKE_NOT_YET`, cho làm
lại sớm → làm được một lượt; ẩn danh hóa xóa văn bản tự luận, giữ điểm; `ModularityTests` xanh.

### Tests trước (U5)

- [x] T107 [P] [US3] Mở rộng `BT/learning/internal/test/scoring/TestScoringTest.java`: chấm lại sau khi có điểm tự luận → kỹ năng hết `pending`, có `cefr`; mức tổng cập nhật; `POINTS_OUT_OF_RANGE` khi điểm < 0 hoặc > điểm câu (hàm kiểm thuần) (U5)
- [x] T108 [P] [US3] IT `BT/learning/AttemptClockIT.java` (`Clock` giả): `POST /placement/attempts` → `deadlineAt = startedAt + duration`; `GET /attempts/{id}` trả `serverNow` và câu đã lưu; lưu câu lúc `deadline + 29 s` → 200, lúc `deadline + 31 s` → 409 `ATTEMPT_CLOSED`; mở lại lượt đã quá `deadline + 30 s` → tự nộp ngay trong request (`autoSubmitted=true`) (NFR-REL-02, PERF-07) (U5)
- [x] T109 [P] [US3] IT `BT/learning/AutoSubmitJobIT.java`: tiến `Clock` qua `deadline + 30 s`, gọi `AutoSubmitJob.run()` → lượt `autoSubmitted=true`, đã chấm trắc nghiệm; chạy lại job không đổi `score` (NFR-REL-04) (U5)
- [x] T110 [P] [US3] IT `BT/learning/AnswerLeakIT.java`: duyệt mọi phản hồi tới S/PROSPECT (`GET /placement`, `POST /placement/attempts`, `GET /attempts/{id}` khi mở và sau khi `COMPLETED`, `PUT .../answers/...`, `POST .../submit`, `POST .../play`, `GET /me/attempts`) và khẳng định JSON không chứa khóa `correct`, `correctOptionIds`, `explanation`, `rubric` với mọi lượt `PLACEMENT` (NFR-SEC-03, SC-S05) (U5)
- [x] T111 [P] [US3] IT `BT/learning/PlacementRetakeIT.java`: chưa có bài công khai → `GET /placement` `available=false`, `POST /placement/attempts` → 404 `PLACEMENT_UNAVAILABLE`; sau khi nộp, bắt đầu lại → 409 `RETAKE_NOT_YET` kèm `nextAllowedAt = submittedAt + app.placement.retake-days`; đổi bài công khai không đặt lại thời hạn; A `POST /students/{id}/placement-retake` → bắt đầu được đúng một lượt, 2 request song song → 1 lượt mới (`used_at` đặt có điều kiện); đổi bài công khai khi đang làm → vẫn trả lượt cũ (M-10, NFR-REL-09) (U5)
- [x] T112 [P] [US3] IT `BT/learning/GradingIT.java`: bài có tự luận nộp xong → `AWAITING_GRADING`; A `PUT /attempts/{id}/grader {teacherId}` → phát `EssayGradingRequested`; giáo viên được giao `GET /grading/attempts?status=AWAITING_GRADING` chỉ thấy lượt đó; `GradingView` có `studentName`, `answers`, `wordCount`, `audioIssueReported`, không có `email`/SĐT/ngày sinh; giáo viên được giao gọi `GET /students/{id}/profile` → 404 (NFR-PRIV-04); `PUT /attempts/{id}/answers/{qid}/grade` điểm ngoài `0..points` → 422 `POINTS_OUT_OF_RANGE`; chấm câu cuối → `COMPLETED`, kỹ năng hết pending, `overall_cefr` cập nhật, phát `TestAttemptCompleted(hadEssay=true)`; `graded_by`, `graded_at` được ghi; giáo viên khác → 404 (U5)
- [x] T113 [P] [US3] IT `BT/learning/AttemptConcurrencyIT.java`: 5 request `POST /placement/attempts` song song → cùng `attemptId`, 0 lỗi 500; 2 thẻ lưu cùng câu → giá trị sau cùng thắng; submit tay song song với job → đúng 1 lần chấm; `POST /attempts/{id}/groups/{gid}/play` khi còn 1 lượt, 3 request song song → 1 × 200, 2 × 409 `PLAY_LIMIT_REACHED`; tải lại không đặt lại số lần nghe (NFR-REL-03, REL-05, REL-09) (U5)
- [x] T114 [P] [US3] IT `BT/learning/AttemptSubmitQueryCountIT.java`: bài 60 câu trả lời đủ, `POST /attempts/{id}/submit` chạy ≤ 10 câu SQL (Hibernate statistics) (NFR-PERF-01) (U5)
- [x] T115 [P] [US3] IT `BT/learning/PreliminaryProficiencyIT.java`: `GET /students/{id}/proficiency` có khối `preliminary {attemptId, submittedAt, skills:[{skill, cefr, pending}]}` từ lượt test đầu vào gần nhất đã nộp; bản `proficiency_assessment` chính thức vẫn là "hiện tại"; giáo viên phụ trách đọc được (R-06, FR-S19) (U5)
- [x] T116 [P] [US3] Mở rộng `BT/privacy/AnonymizationIT.java` phần bài làm: sau `StudentAnonymized` mọi `test_answer` của học viên có `text_answer`, `grader_comment`, `selected_option_ids` = null, `test_attempt.audio_issue_reported = false`; `points`, `score`, `test_attempt_skill` còn nguyên; chạy listener 2 lần không lỗi (NFR-PRIV-02) (U5)
- [x] T117 [P] [US3] Mở rộng `BT/notification/internal/LearningNotificationListenerTest.java`: `EssayGradingRequested` → email + in-app cho `graderId` (template `essay-grading-requested`); `TestAttemptCompleted(hadEssay=true)` → email + in-app cho học viên (template `test-result-ready`, M-18), `hadEssay=false` → không gửi (U5)
- [x] T118 [US3] Điền `rowsAttempt002()` trong `BT/security/AuthorizationMatrixIT.java`: `GET /placement`, `POST /placement/attempts` (S, PROSPECT 200/201; A, T 403); `GET /attempts/{id}` (chủ 200, OTHER_STUDENT 404, A 200, GRADER sau khi được giao 200, T không liên quan 404); `PUT answers`, `submit`, `play`, `audio-issue` (chỉ chủ); `GET /me/attempts`; `GET /grading/attempts` (A, T); `PUT /attempts/{id}/grader` (A); `PUT .../grade` (A, GRADER); `POST /students/{id}/placement-retake` (A); `GET /test-media/{assetId}` thêm người có lượt làm (NFR-SEC-01, SEC-02) (U5)

### Backend (U5)

- [x] T119 [US3] Migration `MIG/V202611191230__learning_test_attempts.sql` theo data-model.md: `test_attempt` (`version_id UUID NOT NULL`, `student_id UUID NOT NULL`, `source VARCHAR(12) NOT NULL CHECK IN ('PLACEMENT','ASSIGNMENT')`, `assignment_id UUID` (tạo sẵn cho U8, nullable), `started_at TIMESTAMPTZ NOT NULL`, `deadline_at`, `submitted_at`, `auto_submitted BOOLEAN NOT NULL DEFAULT false`, `late BOOLEAN NOT NULL DEFAULT false`, `status VARCHAR(16) NOT NULL CHECK IN ('IN_PROGRESS','AWAITING_GRADING','COMPLETED')`, `grader_id UUID`, `score`/`max_score NUMERIC(8,2)`, `score10 NUMERIC(3,1)`, `audio_issue_reported BOOLEAN NOT NULL DEFAULT false`, `overall_cefr VARCHAR(2)`; CHECK `(source='PLACEMENT' AND assignment_id IS NULL) OR (source='ASSIGNMENT' AND assignment_id IS NOT NULL)`; unique một phần `(student_id) WHERE status='IN_PROGRESS' AND source='PLACEMENT'` và `(assignment_id) WHERE assignment_id IS NOT NULL`; index `(status, deadline_at)`, `(student_id, source, submitted_at)`); `test_answer` (`attempt_id`, `question_id`, `selected_option_ids UUID[]`, `text_answer TEXT`, `points NUMERIC(6,2)`, `grader_comment TEXT`, `graded_by`, `graded_at`, `UNIQUE (attempt_id, question_id)`); `test_attempt_play` (`attempt_id`, `group_id`, `plays INT NOT NULL`, `PRIMARY KEY (attempt_id, group_id)`); `test_attempt_skill` (`attempt_id`, `skill`, `earned`, `max`, `pending BOOLEAN NOT NULL`, `cefr VARCHAR(2)`, `UNIQUE (attempt_id, skill)`); `placement_retake_override` (`student_id`, `granted_by`, `granted_at`, `used_at`; unique một phần `(student_id) WHERE used_at IS NULL`) (U5)
- [x] T120 [P] [US3] Entity + repository trong `B/learning/internal/test/delivery/`: `TestAttempt.java` (`@Version`, `AttemptSource`, `AttemptStatus`), `TestAnswer.java`, `AttemptSkill.java`, `AttemptPlay.java`; `TestAnswerRepository.upsert(...)` native `INSERT … ON CONFLICT (attempt_id, question_id) DO UPDATE`; `AttemptPlayRepository.increment(attemptId, groupId, max)` native `INSERT … ON CONFLICT DO UPDATE SET plays = plays + 1 WHERE test_attempt_play.plays < :max` trả số dòng; `TestAttemptRepository.markSubmitted(id, now, auto)` = `UPDATE … WHERE id=? AND status='IN_PROGRESS'`; `findExpired(threshold)` (NFR-PERF-02, REL-04, REL-09) (U5)
- [x] T121 [P] [US3] Tạo `B/learning/internal/test/placement/RetakeOverride.java` + `RetakeOverrideRepository.java` (`consume(studentId, now)` = `UPDATE … SET used_at=? WHERE student_id=? AND used_at IS NULL`) (U5)
- [x] T122 [P] [US3] Thêm event vào `B/learning/LearningEvents.java`: `EssayGradingRequested(attemptId, graderId)`, `TestAttemptCompleted(attemptId, studentId, source, hadEssay)` (U5)
- [x] T123 [US3] Tạo `B/learning/internal/test/delivery/AttemptView.java` (`{attemptId, status, paper: PaperView, answers, deadlineAt, serverNow, plays}`), `ResultView.java` (shape "Kết quả cho người làm" ở contract; `correctOptionIds`/`explanation` để null ở U5) và `ResultAssembler.java` (U5)
- [x] T124 [US3] Tạo `B/learning/internal/test/delivery/AttemptService.java`: `startPlacement(student)` (idempotent: trả lượt đang mở, bắt `DataIntegrityViolationException` rồi đọc lại); `view(attemptId, caller)` (chủ/A/grader/phụ trách, khác → 404; gọi `submitIfExpired` trước); `saveAnswer` (kiểm chủ + `IN_PROGRESS` + `now ≤ deadline + 30 s` bằng một truy vấn, upsert); `play` (409 `PLAY_LIMIT_REACHED`); `reportAudioIssue`; `submit` (nạp phiên bản 1 truy vấn, `TestScoring`, ghi `points` + `test_attempt_skill` batch, `COMPLETED` hoặc `AWAITING_GRADING`, phát `TestAttemptCompleted(hadEssay=false)` khi xong ngay); `submitIfExpired`; `listMine(source)` (NFR-PERF-01, REL-02, REL-04) (U5)
- [x] T125 [US3] Tạo `B/learning/internal/test/jobs/AutoSubmitJob.java`: `@Scheduled(cron = "${app.jobs.attempt-auto-submit-cron}")` + `@SchedulerLock(name="attemptAutoSubmit", lockAtMostFor="PT5M")`, chọn lượt `IN_PROGRESS` có `deadline_at + 30 s < now`, gọi `AttemptService.submitIfExpired` từng lượt (nfr P-3, NFR-PERF-07) (U5)
- [x] T126 [US3] Tạo `B/learning/internal/test/placement/PlacementService.java`: `info(student)` → `{available, testTitle, durationMinutes, questionCount, canStart, nextAllowedAt, lastAttemptId, inProgressAttemptId}`; `start(student)` = kiểm bài công khai (404 `PLACEMENT_UNAVAILABLE`), lượt đang mở → trả lại, thời hạn 30 ngày từ `submitted_at` gần nhất (409 `RETAKE_NOT_YET` + `withDetail("nextAllowedAt", …)`) trừ khi `RetakeOverride.consume` thành công, dùng phiên bản hiện hành mới nhất; `grantRetake(studentId, admin)` (M-7, M-10) (U5)
- [x] T127 [US3] Tạo `B/learning/internal/test/grading/GradingService.java` + `GradingView.java`: `queue(status, source, caller)` lọc trong SQL (A tất cả; T: `grader_id = me`); `assignGrader(attemptId, teacherId)` (A; giáo viên phải `ACTIVE`; phát `EssayGradingRequested`); `grade(attemptId, questionId, points, comment, caller)` (A hoặc grader, khác → 404; `POINTS_OUT_OF_RANGE`; ghi `graded_by/at`; chấm câu tự luận cuối → tính lại qua `TestScoring`, `COMPLETED`, phát `TestAttemptCompleted(hadEssay=true)`) (R-16, M-11, NFR-PRIV-04/05) (U5)
- [x] T128 [P] [US3] Mở rộng `B/learning/internal/test/authoring/MediaAccessPolicy.java`: cho phép người có `test_attempt` trên phiên bản có nhóm dùng asset (NFR-SEC-09) (U5)
- [x] T129 [US3] Tạo controller trong `B/learning/internal/test/web/`: `AttemptController.java` (`GET /api/v1/attempts/{id}`, `PUT /attempts/{id}/answers/{questionId}`, `POST /attempts/{id}/submit`, `POST /attempts/{id}/groups/{groupId}/play`, `POST /attempts/{id}/audio-issue`, `GET /me/attempts?source=`), `PlacementController.java` (`GET /placement`, `POST /placement/attempts` cho STUDENT; `POST /students/{id}/placement-retake` cho ADMIN), `GradingController.java` (`GET /grading/attempts`, `PUT /attempts/{id}/grader`, `PUT /attempts/{id}/answers/{questionId}/grade`) (U5)
- [x] T130 [US3] Sửa `B/learning/internal/proficiency/ProficiencyService.java` `profile` và DTO trong `B/learning/internal/web/ProficiencyController.java`: thêm `preliminary` từ lượt `PLACEMENT` gần nhất đã nộp (đọc qua repository của `delivery`, cùng module) (R-06) (U5)
- [x] T131 [P] [US3] Tạo `B/learning/internal/test/TestAnonymizationListener.java` `@ApplicationModuleListener on(StudentAnonymized)`: cập nhật hàng loạt `test_answer` và `test_attempt` theo data-model (Ẩn danh hóa), idempotent (U5)
- [x] T132 [US3] Thêm 2 handler vào `B/notification/internal/LearningNotificationListener.java` (dedupe `attempt:{id}:grader:{graderId}`, `attempt:{id}:completed`) và template `TPL/essay-grading-requested.html`, `TPL/test-result-ready.html` (link `/student/attempts/{id}/result`) (U5)

**Checkpoint U5**: quickstart bước 8–11, 17 (bài làm), 18 qua API; mọi IT trên xanh.

---

## Phase 7: U6 — Làm bài & chấm, FE (B3) · US3 (P1) 🎯 MVP

**Goal**: trang test thử, trang làm bài (đồng hồ theo `serverNow`, hàng đợi lưu chịu mất mạng, nghe có giới hạn, báo
lỗi âm thanh), trang kết quả; hàng đợi chấm và trang chấm; khối "trình độ sơ bộ" ở hồ sơ năng lực; nút cho làm lại sớm.
Làm trên MSW `tests-taking.ts`, cuối B3 nối API U5.

**Independent Test** (quickstart §3 bước 8–11 trên giao diện): bắt đầu test, trả lời, tải lại trang → câu còn, đồng hồ
không đặt lại; mất mạng 30 s rồi có lại → câu được lưu; hết lượt nghe → nút phát khóa; nộp → kết quả CEFR theo kỹ năng,
"Đang chờ chấm"; giáo vụ giao chấm, giáo viên chấm; làm lại sớm sau khi giáo vụ cho phép.

### Tests trước (U6)

- [x] T133 [P] [US3] Test `F/features/tests/taking/useServerClock.test.ts`: giả `Date.now` lệch ±10 phút so với `serverNow`, thời gian còn lại hiển thị sai số ≤ 2 s; về 0 thì gọi callback hết giờ (NFR-REL-02) (U6)
- [x] T134 [P] [US3] Test `F/features/tests/taking/useAnswerQueue.test.ts` (MSW lỗi mạng 3 lần rồi thành công): giá trị mới nhất theo `questionId` thắng; debounce 1 s; thử lại backoff 1, 2, 4… tối đa 10 s; dừng khi 409 `ATTEMPT_CLOSED`; sao lưu vào `sessionStorage` theo `attemptId` (bọc try/catch, research R-18 P-6), khôi phục khi tải lại, xóa khi nộp; trạng thái "Đang lưu / Đã lưu / Chưa lưu, đang thử lại" (NFR-REL-03) (U6)
- [x] T135 [P] [US3] Test `F/features/tests/taking/AttemptPage.test.tsx`: nút phát khóa khi `plays = maxPlays` hoặc nhận 409 `PLAY_LIMIT_REACHED`; nút "Báo lỗi âm thanh" gọi `audio-issue`; nộp chỉ khi hàng đợi rỗng hoặc hết giờ; cảnh báo vượt số từ không chặn nộp (M-21) (U6)
- [x] T136 [P] [US3] Test `F/features/tests/taking/ResultPage.test.tsx`: kỹ năng `pending` hiện "Đang chờ chấm", kỹ năng không có dòng hiện "Chưa đánh giá", có mức tổng và ghi chú "kết quả sơ bộ, chưa phải kiểm tra đầu vào chính thức"; không hiện đáp án đúng với lượt `PLACEMENT` (FR-S20) (U6)
- [x] T137 [P] [US3] Test `F/features/tests/taking/PlacementPage.test.tsx`: `available=false` → thông báo + nút "Yêu cầu tư vấn" tới `/student/consultation`; `canStart=false` → hiện ngày `nextAllowedAt` và link kết quả gần nhất; có `inProgressAttemptId` → nút "Tiếp tục làm bài" (U6)
- [x] T138 [P] [US3] Test `F/features/tests/grading/GradeAttemptPage.test.tsx`: hiện rubric, số từ, cờ báo lỗi âm thanh; điểm ngoài `0..points` bị chặn ở form và 422 `POINTS_OUT_OF_RANGE` hiện thông điệp (U6)

### Implementation (U6)

- [x] T139 [P] [US3] Viết handler `MSW/tests-taking.ts`: placement info, start, attempt view (`serverNow`), lưu câu, play (đếm), audio-issue, submit, `me/attempts`, grading queue, grader, grade, placement-retake, proficiency `preliminary` (U6)
- [x] T140 [P] [US3] Tạo `F/features/tests/taking/useServerClock.ts` (offset = `serverNow − Date.now()` lúc nạp) và `F/features/tests/taking/useAnswerQueue.ts` (U6)
- [x] T141 [US3] Thay placeholder `F/features/tests/taking/PlacementPage.tsx` (U6)
- [x] T142 [US3] Thay placeholder `F/features/tests/taking/AttemptPage.tsx`: layout một cột, lưới số câu cuộn được, đồng hồ, chỉ báo lưu, dùng `F/features/tests/shared/QuestionRenderer.tsx`, `<audio preload="metadata">` gọi `play` trước khi phát, nút báo lỗi âm thanh, xác nhận nộp; hết giờ → gửi phần còn trong hàng đợi rồi điều hướng tới kết quả (NFR-UX-04, PERF-03) (U6)
- [x] T143 [US3] Thay placeholder `F/features/tests/taking/ResultPage.tsx`: bảng kỹ năng (điểm đạt/tối đa, CEFR), mức tổng, câu trả lời của người làm, điểm/nhận xét từng câu; với lượt `PLACEMENT` thêm hai nút "Yêu cầu tư vấn" và "Xem gói mở bán" (U6)
- [x] T144 [P] [US3] Thay placeholder `F/features/tests/grading/GradingQueuePage.tsx` (lọc trạng thái/nguồn; với admin có hộp chọn giáo viên "Giao chấm" gọi `PUT /attempts/{id}/grader`) và `F/features/tests/grading/GradeAttemptPage.tsx` (chấm từng câu tự luận: điểm, nhận xét) (U6)
- [x] T145 [P] [US3] Thêm khối "Trình độ sơ bộ (test thử)" vào `F/features/learning/proficiency/ProficiencyPanel.tsx`: nguồn, ngày làm, CEFR theo kỹ năng, nhãn phụ dưới khối chính thức (FR-S19) (U6)
- [x] T146 [P] [US3] Thêm nút "Cho làm lại test sớm" (admin) gọi `POST /students/{id}/placement-retake` trong `F/features/admin/users/UsersPage.tsx` (hàng học viên) (S-US3.8) (U6)
- [x] T147 [US3] Nối API (cuối B3, sau khi U5 merge): `npm run gen:api`, chỉnh `F/lib/api/tests.ts` nếu lệch; Playwright `E2E/placement-attempt.spec.ts`: làm bài, `context.setOffline(true)` 30 s, trả lời 3 câu, online lại, tải lại trang → 3 câu có trên server; viewport 360×740 các trang làm bài/kết quả có `scrollWidth ≤ clientWidth` (NFR-REL-03, UX-04) (U6)

**Checkpoint U6**: quickstart bước 8–11 trên giao diện với BE U5 thật.

---

## Phase 8: U7 — Tư vấn & tự ghi danh (B3) · US4 (P2)

**Goal**: học viên gửi yêu cầu tư vấn, xem gói mở bán, tự ghi danh "Chờ thanh toán" kèm hướng dẫn thanh toán, tự hủy;
giáo vụ xử lý tư vấn, đánh dấu gói mở bán, phân công giáo viên lần đầu, bị chặn thanh toán khi chưa có giáo viên.

**Independent Test** (quickstart §3 bước 12–14, 17 phần tư vấn): gửi tư vấn → giáo vụ thấy ≤ 5 s kèm thông báo, gửi
lần 2 → 409; tự ghi danh gói mở bán → `PENDING_PAYMENT`, `teacherId` null, có công nợ; ghi danh thêm → 409; thanh toán
khi chưa có giáo viên → 409 `ENROLLMENT_TEACHER_REQUIRED`; phân công rồi thanh toán → `ACTIVE`, `prospect: false`, đặt
lịch được; tự hủy → `CANCELLED`, loại khỏi tổng công nợ; ẩn danh hóa xóa SĐT tư vấn.

### Tests trước (U7)

- [x] T148 [P] [US4] Unit test mở rộng `BT/catalog/EnrollmentTest.java`: `Enrollment.selfEnroll(student, package, now)` → `PENDING_PAYMENT`, `teacherId` null, `source=SELF`, giá sao chép từ gói; `assignTeacher` khi `teacherId == null` không NPE, trả `from = null`; `changeTeacher` trùng giáo viên vẫn lỗi như cũ; `cancelBySelf` chỉ khi `SELF` + `PENDING_PAYMENT`, khác → `ENROLLMENT_NOT_CANCELLABLE` (U7)
- [x] T149 [P] [US4] IT `BT/catalog/SelfEnrollmentIT.java`: `GET /offerings` chỉ gói `ACTIVE` + `openForSelfEnrollment`; `POST /me/enrollments {packageId}` → 201 (`PENDING_PAYMENT`, `teacherId: null`, `source: SELF`) và có `Receivable`; gói không mở bán → 422 `PACKAGE_NOT_OPEN`; ghi danh thứ hai → 409 `SELF_ENROLLMENT_PENDING_EXISTS`; 2 request song song → 1 × 201, 1 × 409; `GET /me/student-status` có `pendingSelfEnrollmentId`; `POST /me/enrollments/{id}/cancel` → `CANCELLED` và bị loại khỏi tổng công nợ (`findCancelledIds`); hủy ghi danh của người khác → 404, ghi danh `ADMIN` → 409 `ENROLLMENT_NOT_CANCELLABLE`; `PUT /enrollments/{id}/teacher` lần đầu → `teacher_assignment_history.from_teacher_id = NULL`; `GET /offerings/payment-instructions` trả văn bản cấu hình; trong ≤ 5 s mọi ADMIN có thông báo (NFR-REL-07, PERF-05) (U7)
- [x] T150 [P] [US4] Mở rộng `BT/billing/BillingFlowTest.java` và `BT/catalog/EnrollmentApiIT.java`: `POST /payments` cho ghi danh chưa có giáo viên → 409 `ENROLLMENT_TEACHER_REQUIRED`, không tạo `Payment` (rollback); phân công rồi thanh toán → `ACTIVE`, `prospect: false`, đặt lịch được (quickstart bước 13) (U7)
- [x] T151 [P] [US4] IT `BT/catalog/ConsultationIT.java`: `POST /consultation-requests {phone, preferredTime?, note?}` → 201 `NEW`; lần 2 khi còn mở → 409 `CONSULTATION_OPEN_EXISTS`, 2 request song song → 1 × 201; sau khi `CLOSED` gửi lại được; `GET /me/consultation-requests` chỉ của mình; A `GET /consultation-requests?status=NEW` kèm tên, email, SĐT; `PATCH {status: CONTACTED|CLOSED, handlerNote?}` ghi `handled_by`, `handled_at`; chuyển ngược (`CLOSED` → `CONTACTED`) → 409 `INVALID_STATE_TRANSITION`; ≤ 5 s mọi ADMIN có thông báo (FR-S21, M-12) (U7)
- [x] T152 [P] [US4] IT `BT/catalog/TeacherReassignedNullFromIT.java`: phân công lần đầu phát `TeacherReassigned(fromTeacherId = null)` và `EnrollmentCreated(teacherId = null)` → listener ở `scheduling` và `notification` không lỗi, `event_publication` hoàn tất (NFR-REL-08) (U7)
- [x] T153 [P] [US4] Mở rộng `BT/privacy/AnonymizationIT.java` phần tư vấn: `consultation_request.phone`, `preferred_time`, `note`, `handler_note` bị xóa; trạng thái giữ nguyên (NFR-PRIV-02, quickstart bước 17) (U7)
- [x] T154 [P] [US4] Mở rộng `BT/notification/internal/CatalogNotificationListenerTest.java`: `ConsultationRequested` → mọi admin (template `consultation-new`); `SelfEnrollmentCreated` → mọi admin (`self-enrollment-new`) + in-app cho học viên kèm hướng dẫn thanh toán; `SelfEnrollmentCancelled` → mọi admin (`self-enrollment-cancelled`); dedupe theo id (U7)
- [x] T155 [US4] Điền `rowsCatalog002()` trong `BT/security/AuthorizationMatrixIT.java`: `GET /offerings`, `/offerings/payment-instructions`, `POST /me/enrollments`, `POST /me/enrollments/{id}/cancel`, `POST /consultation-requests`, `GET /me/consultation-requests` (S, PROSPECT; A, T 403; của người khác 404); `GET /consultation-requests`, `PATCH /consultation-requests/{id}`, `PUT /packages/{id}`, `GET /enrollments?source=&teacherMissing=`, `PUT /enrollments/{id}/teacher` (A) (U7)

### Backend (U7)

- [x] T156 [US4] Migration `MIG/V202611191240__catalog_self_enrollment_consultation.sql`: `ALTER TABLE package ADD COLUMN open_for_self_enrollment BOOLEAN NOT NULL DEFAULT false`; `ALTER TABLE enrollment ALTER COLUMN teacher_id DROP NOT NULL`, `ADD COLUMN source VARCHAR(10) NOT NULL DEFAULT 'ADMIN' CHECK (source IN ('ADMIN','SELF'))`, CHECK mới theo data-model `status = 'PENDING_PAYMENT' OR teacher_id IS NOT NULL` — **lưu ý**: nguyên văn này chặn tự hủy khi chưa có giáo viên (`CANCELLED` + `teacher_id NULL`, FR-S23), nên dùng `status IN ('PENDING_PAYMENT','CANCELLED') OR teacher_id IS NOT NULL` và sửa data-model.md trong cùng PR; `CREATE UNIQUE INDEX enrollment_self_pending_uq ON enrollment (student_id) WHERE source = 'SELF' AND status = 'PENDING_PAYMENT'`; bảng `consultation_request` (`student_id UUID NOT NULL`, `phone VARCHAR(20) NOT NULL`, `preferred_time VARCHAR(200)`, `note VARCHAR(1000)`, `status VARCHAR(12) NOT NULL CHECK IN ('NEW','CONTACTED','CLOSED')`, `handled_by UUID`, `handled_at TIMESTAMPTZ`, `handler_note VARCHAR(1000)`; `CREATE UNIQUE INDEX consultation_open_uq ON consultation_request (student_id) WHERE status IN ('NEW','CONTACTED')`; index `(status, created_at)`) (U7)
- [x] T157 [P] [US4] Sửa `B/catalog/internal/course/CoursePackage.java` (cờ `openForSelfEnrollment`), `B/catalog/internal/course/CourseService.java` và `B/catalog/internal/web/PackageController.java` (`PUT /packages/{id}` nhận/trả `openForSelfEnrollment`) (FR-S24) (U7)
- [x] T158 [US4] Sửa `B/catalog/internal/enrollment/Enrollment.java`: `teacherId` nullable, cột `source` (`EnrollmentSource` ADMIN/SELF), factory `selfEnroll`, `assignTeacher(newTeacherId)` chịu `teacherId == null` (sửa NPE ở `changeTeacher`, RE §9.5), `cancelBySelf(now)`; `B/catalog/EnrollmentView.java` thêm `source`, `teacherId` có thể null (U7)
- [x] T159 [US4] Sửa `B/catalog/internal/enrollment/EnrollmentApiImpl.java` `activateOnFirstPayment`: `teacherId == null` → `BusinessException(ENROLLMENT_TEACHER_REQUIRED)`; kiểm `B/billing/internal/PaymentService.java` gọi kích hoạt trong cùng giao dịch trước khi lưu `Payment` để lỗi rollback cả payment (FR-S23, M-4) (U7)
- [x] T160 [P] [US4] Thêm event vào `B/catalog/CatalogEvents.java`: `ConsultationRequested(requestId, studentId)`, `SelfEnrollmentCreated(enrollmentId, studentId, packageId)`, `SelfEnrollmentCancelled(enrollmentId, studentId)` (U7)
- [x] T161 [US4] Tạo `B/catalog/internal/enrollment/SelfEnrollmentService.java`: `offerings()`, `create(student, packageId)` (`requireNotAnonymized`; gói phải `ACTIVE` + mở bán → 422 `PACKAGE_NOT_OPEN`; bắt vi phạm `enrollment_self_pending_uq` → 409 `SELF_ENROLLMENT_PENDING_EXISTS`; phát `EnrollmentCreated(teacherId=null)` để billing tạo công nợ và `SelfEnrollmentCreated`), `cancel(student, enrollmentId)` (không phải của mình → 404; phát `SelfEnrollmentCancelled`); sửa `B/catalog/internal/enrollment/EnrollmentService.java` cho phân công lần đầu (ghi history `from=null`, phát `TeacherReassigned(from=null)`) và bộ lọc `source`, `teacherMissing` (U7)
- [x] T162 [US4] Tạo `B/catalog/internal/web/OfferingController.java` (`GET /api/v1/offerings`, `GET /offerings/payment-instructions` từ `app.enrollment.payment-instructions`) và `B/catalog/internal/web/SelfEnrollmentController.java` (`POST /me/enrollments`, `POST /me/enrollments/{id}/cancel`), `hasRole('STUDENT')`; sửa `B/catalog/internal/web/EnrollmentController.java` (`GET /enrollments?source=&teacherMissing=true`, `PUT /enrollments/{id}/teacher` lần đầu) (U7)
- [x] T163 [P] [US4] Sửa `B/catalog/internal/web/StudentStatusController.java` trả `pendingSelfEnrollmentId` (ghi danh `SELF` đang `PENDING_PAYMENT`) (U7)
- [x] T164 [P] [US4] Tạo `B/catalog/internal/consultation/ConsultationRequest.java`, `ConsultationRequestRepository.java`, `ConsultationService.java` (`create` — SĐT bắt buộc, bắt vi phạm unique → 409 `CONSULTATION_OPEN_EXISTS`, phát `ConsultationRequested`; `mine`; `list(status)` kèm tên/email/SĐT qua `UserDirectory`; `update(status, handlerNote, admin)` chỉ `NEW→CONTACTED`, `NEW→CLOSED`, `CONTACTED→CLOSED`) và `B/catalog/internal/consultation/ConsultationController.java` (`POST /consultation-requests`, `GET /me/consultation-requests`: STUDENT; `GET /consultation-requests?status=`, `PATCH /consultation-requests/{id}`: ADMIN) (FR-S21) (U7)
- [x] T165 [US4] Mở rộng `B/catalog/internal/AnonymizationListener.java`: xóa `phone`, `preferred_time`, `note`, `handler_note` của mọi `consultation_request` của học viên (idempotent) (U7)
- [x] T166 [US4] Rà mọi chỗ dùng `teacherId()`/`fromTeacherId()` có thể null (RE §9.5): `B/scheduling/internal/session/SystemCancelListener.java` (bỏ qua khi `from == null`), `B/scheduling/internal/session/BookingService.java`, `B/learning/internal/seed/LearningDemoSeed.java`, listener `TeacherReassigned`/`EnrollmentCreated` trong `B/notification/internal/`; thêm cột nguồn vào `B/billing/internal/BillingReportService.java` (R-07) (NFR-REL-08) (U7)
- [x] T167 [US4] Thêm 3 handler vào `B/notification/internal/CatalogNotificationListener.java` và template `TPL/consultation-new.html`, `TPL/self-enrollment-new.html`, `TPL/self-enrollment-cancelled.html` (U7)
- [x] T168 [P] [US4] Sửa seed `B/catalog/internal/seed/CatalogDemoSeed.java`: hai gói `openForSelfEnrollment = true` (quickstart §2) (U7)

### Frontend (U7)

- [x] T169 [P] [US4] Test `F/features/prospect/OfferingsPage.test.tsx`: danh sách gói (khóa, số buổi, thời lượng, thời hạn, giá VND); xác nhận → tạo ghi danh, hiện hướng dẫn thanh toán; 409 `SELF_ENROLLMENT_PENDING_EXISTS` → thông điệp gợi ý liên hệ giáo vụ (U7)
- [x] T170 [P] [US4] Test `F/features/prospect/ConsultationForm.test.tsx`: SĐT bắt buộc, khung giờ và ghi chú tùy chọn; 409 `CONSULTATION_OPEN_EXISTS` → hiện yêu cầu đang mở (U7)
- [x] T171 [P] [US4] Test `F/features/prospect/SelfEnrollmentCard.test.tsx`: có `pendingSelfEnrollmentId` → thẻ "Chờ thanh toán" + hướng dẫn + nút hủy có xác nhận; hủy xong thẻ biến mất (U7)
- [x] T172 [P] [US4] Test `F/features/admin/consultations/ConsultationsPage.test.tsx`: lọc Mới/Đã liên hệ/Đã đóng; mỗi dòng hiện kết quả test qua `GET /students/{id}/proficiency` (khối `preliminary`); cập nhật trạng thái kèm ghi chú (U7)
- [x] T173 [P] [US4] Viết handler `MSW/prospect.ts`: offerings, payment-instructions, me/enrollments (tạo, hủy), student-status có `pendingSelfEnrollmentId`, consultation (tạo, của tôi, danh sách, patch), enrollments lọc (U7)
- [x] T174 [US4] Thay placeholder `F/features/prospect/OfferingsPage.tsx` (danh sách + hộp xác nhận + hướng dẫn thanh toán sau khi tạo) (U7)
- [x] T175 [P] [US4] Tạo `F/features/prospect/ConsultationForm.tsx` và thay placeholder `F/features/prospect/ConsultationPage.tsx` (form + yêu cầu của tôi) (U7)
- [x] T176 [P] [US4] Tạo `F/features/prospect/SelfEnrollmentCard.tsx` và gắn vào `F/features/prospect/ProspectHome.tsx` (U7)
- [x] T177 [P] [US4] Thay placeholder `F/features/admin/consultations/ConsultationsPage.tsx` (U7)
- [x] T178 [P] [US4] Thêm ô "Mở bán cho tự đăng ký" vào `F/features/catalog/packages/PackageFormDialog.tsx` và cột tương ứng ở `F/features/catalog/packages/PackagesPage.tsx` (FR-S24) (U7)
- [x] T179 [P] [US4] Tạo `F/features/catalog/enrollments/SelfEnrollmentsPanel.tsx` (danh sách `GET /enrollments?source=SELF&teacherMissing=true`, nút phân công giáo viên mở trang `/admin/enrollments/{id}`), gắn vào `F/features/admin/dashboard/DashboardPage.tsx`; sửa `F/features/catalog/enrollments/EnrollmentDetailPage.tsx` cho phân công khi chưa có giáo viên và hiện 409 `ENROLLMENT_TEACHER_REQUIRED` ở `F/features/catalog/enrollments/ManualPaymentDialog.tsx`; thêm cột nguồn ở `F/features/billing/ReceivablesPage.tsx` (U7)
- [x] T180 [US4] Nối API (cuối B3): `npm run gen:api`, chỉnh `F/lib/api/catalog.ts` nếu lệch; chạy quickstart bước 12–14 trên giao diện (U7)

**Checkpoint U7/B3**: U5, U6, U7 xanh CI + review; quickstart bước 8–14, 16–18; k6 và Playwright luồng đầy đủ ở Polish chạy được.

---

## Phase 9: U8 — Bài kiểm tra trong dạy học (B4) · US5 (P3)

**Goal**: giáo viên/giáo vụ giao bài đã xuất bản cho học viên, hạn làm, cho xem đáp án (chỉ bài Dạy học); học viên làm
(dùng lại luồng U5/U6), nộp trễ được đánh dấu; người giao chấm tự luận; điểm 0–10 trong trang tiến bộ.

**Independent Test** (quickstart §3 bước 15–17): giáo viên giao bài Dạy học kèm "cho xem đáp án" → học viên làm, giáo
viên chấm → điểm 0–10 trong trang tiến bộ, đáp án hiện; giao bài Cả hai kèm "cho xem đáp án" → 422; giáo viên khác giao
hoặc xem lượt của học viên không thuộc mình → 404; ẩn danh hóa hủy lần giao còn mở.

### Tests trước (U8)

- [x] T181 [P] [US5] IT `BT/learning/TestAssignmentIT.java`: T giao bài `PUBLISHED` (purpose `TEACHING`/`BOTH`) cho học viên mình phụ trách → 201, `version_id` = phiên bản hiện hành, phát `TestAssigned`; T giao cho học viên không phụ trách → 404; A giao cho mọi học viên kể cả PROSPECT (M-3); `revealAnswers=true` với purpose ≠ `TEACHING` → 422 `REVEAL_NOT_ALLOWED` (M-2); bài `PLACEMENT` hoặc chưa xuất bản → 400; `POST /test-assignments/{id}/attempts` idempotent (2 request song song → cùng id); nộp sau `due_at` → `late=true`; `score10` làm tròn 0,1 `HALF_UP`; `DELETE /test-assignments/{id}` khi chưa có lượt → hủy (`cancelled_at`), có lượt → 409 `INVALID_STATE_TRANSITION`; bài bị gỡ xuất bản sau khi giao vẫn làm được (U8)
- [x] T182 [P] [US5] Mở rộng `BT/learning/AnswerLeakIT.java` cho `ASSIGNMENT`: không có `correctOptionIds`/`explanation` khi `revealAnswers=false` hoặc lượt chưa `COMPLETED`; có khi `revealAnswers=true` và `COMPLETED`; `rubric` không bao giờ trả cho học viên (NFR-SEC-03, M-19) (U8)
- [x] T183 [P] [US5] Mở rộng `BT/learning/GradingIT.java`: người giao (T) thấy lượt của bài mình giao trong `/grading/attempts?source=ASSIGNMENT` và chấm được; giáo viên khác → 404; A chấm được mọi bài; chấm câu cuối → `score10` cập nhật, `COMPLETED` (U8)
- [x] T184 [P] [US5] IT `BT/learning/ProgressTestResultsIT.java`: `GET /students/{id}/progress` có `testResults:[{assignmentId, title, submittedAt, score10, late}]` chỉ lượt `COMPLETED`; giáo viên không phụ trách → 404 (FR-S26) (U8)
- [x] T185 [P] [US5] Mở rộng `BT/privacy/AnonymizationIT.java`: sau `StudentAnonymized` lần giao chưa có lượt bị đặt `cancelled_at` (NFR-PRIV-02) (U8)
- [x] T186 [P] [US5] Mở rộng `BT/notification/internal/LearningNotificationListenerTest.java`: `TestAssigned` → email + in-app cho học viên (template `test-assigned`, link `/student/tests`, có hạn làm nếu có), dedupe `assignment:{id}` (U8)
- [x] T187 [US5] Điền `rowsAssignment002()` trong `BT/security/AuthorizationMatrixIT.java`: `POST /test-assignments` (A, T 201; S 403), `GET /test-assignments?studentId=` (A; T phụ trách 200, T khác 404), `DELETE /test-assignments/{id}` (A, người giao; giáo viên khác 404), `POST /test-assignments/{id}/attempts` (chủ; học viên khác 404), `GET /me/test-assignments` (S, PROSPECT), `GET /test-media/{assetId}` cho người được giao (U8)

### Backend (U8)

- [x] T188 [US5] Migration `MIG/V202611191250__learning_test_assignment.sql`: bảng `test_assignment` (`test_id UUID NOT NULL`, `version_id UUID NOT NULL`, `student_id UUID NOT NULL`, `assigned_by UUID NOT NULL`, `due_at TIMESTAMPTZ`, `reveal_answers BOOLEAN NOT NULL DEFAULT false`, `cancelled_at TIMESTAMPTZ`); index `(student_id, cancelled_at)`, `(assigned_by)` (U8)
- [x] T189 [P] [US5] Tạo `B/learning/internal/test/assignment/TestAssignment.java` + `TestAssignmentRepository.java`; thêm `TestAssigned(assignmentId, studentId, testTitle, dueAt)` vào `B/learning/LearningEvents.java` (U8)
- [x] T190 [US5] Tạo `B/learning/internal/test/assignment/TestAssignmentService.java`: `assign` (T: `EnrollmentApi.isAssigned(teacher, student)` sai → 404; A: mọi học viên; `requireNotAnonymized`; bài `PUBLISHED`, purpose `TEACHING`/`BOTH`; `REVEAL_NOT_ALLOWED`; ghi `version_id` hiện hành; phát `TestAssigned`), `list(studentId, caller)`, `mine(student)`, `cancel(id, caller)` (A hoặc người giao, chưa có lượt), `startAttempt(id, student)` (U8)
- [x] T191 [US5] Mở rộng `B/learning/internal/test/delivery/AttemptService.java` cho nguồn `ASSIGNMENT` (`startForAssignment`: `deadline_at` theo `duration_minutes` nếu có; khi nộp đặt `late = submittedAt > due_at`, ghi `score10`) và `B/learning/internal/test/delivery/ResultAssembler.java` (gắn `correctOptionIds`, `explanation` chỉ khi `ASSIGNMENT ∧ revealAnswers ∧ COMPLETED`) (NFR-SEC-03) (U8)
- [x] T192 [P] [US5] Mở rộng `B/learning/internal/test/grading/GradingService.java`: quyền chấm lượt `ASSIGNMENT` = người giao hoặc A; hàng đợi của T thêm lượt của bài mình giao cho học viên mình phụ trách (U8)
- [x] T193 [P] [US5] Mở rộng `B/learning/internal/test/authoring/MediaAccessPolicy.java`: người có `test_assignment` chưa hủy trên phiên bản dùng asset (NFR-SEC-09) (U8)
- [x] T194 [US5] Tạo `B/learning/internal/test/web/TestAssignmentController.java`: `POST /api/v1/test-assignments`, `GET /test-assignments?studentId=`, `DELETE /test-assignments/{id}` (A, T), `POST /test-assignments/{id}/attempts`, `GET /me/test-assignments` (STUDENT) (U8)
- [x] T195 [P] [US5] Sửa `B/learning/internal/progress/ProgressService.java` và DTO ở `B/learning/internal/web/ProgressController.java`: thêm `testResults` (FR-S26) (U8)
- [x] T196 [P] [US5] Mở rộng `B/learning/internal/test/TestAnonymizationListener.java`: hủy `test_assignment` còn mở (U8)
- [x] T197 [US5] Thêm handler `TestAssigned` vào `B/notification/internal/LearningNotificationListener.java` và template `TPL/test-assigned.html` (U8)

### Frontend (U8)

- [x] T198 [P] [US5] Test `F/features/tests/assignment/AssignTestDialog.test.tsx`: chỉ liệt kê bài đã xuất bản purpose Dạy học/Cả hai; ô "Cho xem đáp án" chỉ bật với bài Dạy học; 422 `REVEAL_NOT_ALLOWED` hiện thông điệp (U8)
- [x] T199 [P] [US5] Test `F/features/tests/assignment/MyAssignedTestsPage.test.tsx`: danh sách bài được giao với hạn làm, trạng thái, nhãn "Nộp trễ", điểm 0–10; bấm "Làm bài" gọi `POST /test-assignments/{id}/attempts` rồi tới `/student/attempts/{id}` (U8)
- [x] T200 [P] [US5] Mở rộng `F/features/learning/progress/ProgressPage.test.tsx`: hiện bảng `testResults` (tên bài, ngày nộp, điểm 0–10, nhãn trễ) (U8)
- [x] T201 [P] [US5] Viết handler `MSW/tests-assignment.ts`: tạo/danh sách/hủy lần giao, bắt đầu lượt, `me/test-assignments`, progress `testResults` (U8)
- [x] T202 [US5] Tạo `F/features/tests/assignment/AssignTestDialog.tsx` và gắn nút "Giao bài kiểm tra" vào `F/features/catalog/profiles/StudentProfilePage.tsx` (giáo viên/giáo vụ; kèm danh sách lần giao của học viên và nút hủy khi chưa có lượt) (U8)
- [x] T203 [P] [US5] Thay placeholder `F/features/tests/assignment/MyAssignedTestsPage.tsx` (U8)
- [x] T204 [P] [US5] Sửa `F/features/tests/taking/ResultPage.tsx`: với lượt `ASSIGNMENT` hiện `score10`, nhãn trễ, và đáp án đúng + giải thích khi API trả `correctOptionIds`/`explanation` (U8)
- [x] T205 [P] [US5] Thêm bảng "Bài kiểm tra" vào `F/features/learning/progress/ProgressPage.tsx` (U8)
- [x] T206 [US5] Nối API: `npm run gen:api`, chỉnh `F/lib/api/tests.ts` nếu lệch; chạy quickstart bước 15–17 trên giao diện (U8)

**Checkpoint U8/B4**: CI xanh + review; quickstart bước 15–17.

---

## Phase 10: Polish & Cross-Cutting Concerns

**Purpose**: đo hiệu năng, e2e toàn luồng, phân quyền đủ endpoint, tài liệu, kiểm toàn bộ.

- [x] T207 [P] Kịch bản k6 `perf/placement-attempt.js` (+ dữ liệu `perf/seed-placement.sql`: bài 60 câu — 40 một đáp án, 10 nhiều đáp án, 2 nhóm nghe, 2 nhóm đọc, 2 tự luận — và đủ học viên ảo): bắt đầu lượt, `GET /attempts/{id}`, lưu 60 câu (50 VU, 1 lần/giây, 5 phút), nộp (20 VU); ngưỡng `http_req_duration{name:submit} p(95)<500, p(99)<1000`, `{name:save} p(95)<200`, `{name:view} p(95)<500`, lỗi 5xx = 0; ghi cách chạy vào `perf/README.md` và kết quả vào `perf/results/` (NFR-PERF-01, 02, 04) (Polish) — 2026-11-29: người dùng chấp nhận số đo laptop (save p95 22 ms; view p95 83 ms lần 2; submit p95 589 ms > 500 ms), đo lại trên VPS ở T241
- [x] T208 [P] Playwright smoke toàn luồng `E2E/self-signup-placement.spec.ts`: đăng ký email mới → lấy link xác thực từ API Mailpit (`http://localhost:8025/api/v1/messages`) → xác thực → đăng nhập học viên tiềm năng → trang chào → làm test đầu vào (seed demo) → nộp → kết quả có CEFR theo kỹ năng → gửi yêu cầu tư vấn → tự ghi danh một gói mở bán → thấy hướng dẫn thanh toán; chạy thêm ở viewport 360×740 (helper chung trong `E2E/helpers.ts`) (Polish)
- [x] T209 Rà `BT/security/AuthorizationMatrixIT.java`: mọi mapping `/api/v1/**` mới của 002 (đối chiếu đủ bảng contracts/rest-api.md, gồm `POST /tests/{id}/preview/score`) có dòng cho đủ actor A, T, S, OTHER_STUDENT, OTHER_TEACHER, PROSPECT, GRADER; kiểm tự động "thiếu dòng thì fail" vẫn bật; chạy xanh (NFR-SEC-01) (Polish)
- [x] T210 [P] Cập nhật tài liệu: `deploy/README.md` và `deploy/backup.sh` sao lưu `data/files` cùng DB, diễn tập khôi phục ghi kết quả (NFR-REL-10); `README.md` gốc thêm cấu hình mới của 002 và lệnh e2e/k6; ghi nhận các lệch tài liệu phát hiện khi làm (CHECK `enrollment` cho `CANCELLED`, `FILE_NOT_FOUND`, LRU so với 429 của rate limiter) vào `specs/002-self-signup-placement-test/aidlc/audit.md` (Polish)
- [x] T211 [P] So kích thước bundle khởi tạo `frontend/dist/assets/index-*.js` (gzip) trước/sau feature, tăng ≤ 15 KB; `@dnd-kit` chỉ xuất hiện trong chunk của trình soạn (NFR-PERF-08) (Polish)
- [x] T212 Chạy `cd backend && ./mvnw -B spotless:apply verify` (unit + IT + `ModularityTests`, NFR-MAINT-01) và `cd frontend && npm run lint && npx prettier --check src && npm run test -- --run && npm run build`; sửa mọi lỗi (Polish)
- [x] T213 Chạy toàn bộ quickstart.md §3 bước 1–18 trên môi trường local (`docker compose up`, `./mvnw spring-boot:run -Dspring-boot.run.profiles=local,demo-seed`, `npm run dev`), ghi kết quả vào báo cáo build-test của feature (`speckit-aidlc-verify`) (Polish)

## Phase 9b: Bổ sung sau góp ý 2026-11-25 (U9–U12 + thay đổi U5/U6/U7)

**Nguồn**: spec Session 2026-11-25 (FR-S29–S32, FR-012 của 001), research R-20…R-24, data-model "Bổ sung 2026-11-25",
contracts "Bổ sung 2026-11-25", nfr §5, unit-of-work "Bổ sung 2026-11-25". Hạn báo cáo cuối 2026-12-10.
Thứ tự: **P0** U12 (cấu hình), U10, U11, U9 → U5/U6 (kèm T233–T237) → U12 deploy · **P1** U7 (kèm T238) · **P2** U8, Polish.

**Ghi chú cho task cũ**: T107, T119, T123, T124, T130, T131 (U5) và T136, T143, T145 (U6) làm theo phạm vi mới ở
T233–T237 (mức theo câu thay bảng %, có `diagnosis`); T148, T149, T158, T161, T179 (U7) theo T238 (giáo viên hiện tại
của học viên, phân công theo học viên). Phần "người thử" của T106 chuyển sang T243.

### U10 — Một học viên một giáo viên + sửa U2 F1 (B3a · P0)

- [x] T214 [P] [US4] IT `BT/catalog/SingleTeacherIT.java` (viết trước): học viên đã có giáo viên A → `POST /enrollments` không truyền `teacherId` nhận A; truyền B → 409 `TEACHER_MISMATCH`; `PUT /students/{id}/teacher {B, reason}` đổi mọi ghi danh chưa hủy, có dòng `teacher_assignment_history` cho từng ghi danh, buổi tương lai với A chuyển hủy hệ thống; học viên chưa có giáo viên, 2 request tạo ghi danh song song với A và B → không thể có hai giáo viên (NFR-REL-12) (U10)
- [x] T215 [P] [US1] IT `BT/identity/SelfSignupReactivationIT.java` (viết trước, review U2 F1): tài khoản SELF `PENDING_EMAIL_VERIFICATION` → `PATCH /users/{id}/status INACTIVE` → 409 `INVALID_STATE_TRANSITION`; SELF dưới 16 tuổi đã xác thực, `AWAITING_GUARDIAN_CONSENT` → INACTIVE → kích hoạt lại → về `AWAITING_GUARDIAN_CONSENT`, đăng nhập vẫn 403 `GUARDIAN_CONSENT_PENDING` (U10)
- [x] T216 [US4] Migration `MIG/V202611251020__catalog_single_teacher_check.sql`: khối `DO` báo lỗi rõ nếu có học viên có > 1 `teacher_id` khác nhau trên ghi danh `status <> 'CANCELLED'` (R-22) (U10)
- [x] T217 [US4] Sửa `B/catalog/internal/enrollment/EnrollmentService.java`: `create` lấy giáo viên hiện tại của học viên (khóa `student_profile` `PESSIMISTIC_WRITE`), 409 `TEACHER_MISMATCH`; thêm `changeTeacherForStudent(studentId, teacherId, reason, by)` đổi mọi ghi danh chưa hủy trong một giao dịch, phát `TeacherReassigned` từng ghi danh; `changeTeacher(enrollmentId, …)` chuyển tiếp sang theo học viên. Thêm `TEACHER_MISMATCH` vào `ErrorCode` + thông điệp FE (U10)
- [x] T218 [US4] Controller `PUT /api/v1/students/{id}/teacher` (A) trong `B/catalog/internal/web/`; sửa `POST /enrollments` (`teacherId` tùy chọn); thêm dòng `AuthorizationMatrixIT` (U10)
- [x] T219 [US1] Sửa `B/identity/internal/UserAdminService.java`: từ chối `INACTIVE` khi `PENDING_EMAIL_VERIFICATION`; `reactivatedStatus` kiểm `missingGuardianConsent` trước `passwordHash` (U10)
- [x] T220 [P] [US4] FE: form ghi danh của giáo vụ tự điền và khóa ô giáo viên khi học viên đã có giáo viên; nút "Đổi giáo viên" chuyển sang trang học viên (theo học viên, kèm lý do); Vitest (U10)
- [x] T243 [US4] Gộp thông báo đổi giáo viên theo học viên: một lần `PUT /students/{id}/teacher` chỉ tạo **1** thông báo (email + trong hệ thống) cho mỗi người nhận (học viên, giáo viên cũ, giáo viên mới), liệt kê các gói và buổi bị hủy — theo quyết định 2026-10-21 "đổi GV gộp 1 thông báo"; hiện mỗi ghi danh phát 1 `TeacherReassigned` nên bị nhân N lần. Gợi ý: thêm `changeId` vào event và dedupe trong `notification` theo `changeId`; IT kiểm học viên 2 gói chỉ nhận 1 thông báo (U10)

### U11 — Link phòng họp (B3a · P0, FR-012 của 001)

- [x] T221 [P] Test `BT/scheduling/JoinExternalLinkIT.java` + unit `ExternalLinkVideoRoomProviderTest` (viết trước): `app.providers.video=external-link` → `POST /sessions/{id}/join` trả `{kind: EXTERNAL, url}` cho đúng hai người trong khung giờ; chưa có link → 409 `MEETING_URL_MISSING`; ngoài khung giờ → `ROOM_NOT_OPEN`; người ngoài → 404; `PUT /teachers/{id}/meeting-url` từ chối không phải `https://` (NFR-SEC-15) (U11)
- [x] T222 Migration `MIG/V202611251030__catalog_teacher_meeting_url.sql`: `ALTER TABLE teacher_profile ADD COLUMN meeting_url VARCHAR(500)` (U11)
- [x] T223 BE: `teacher_profile.meetingUrl` + `PUT /api/v1/teachers/{id}/meeting-url` (A, T chính mình); `catalog.TeacherDirectory.meetingUrl(teacherId)` (public API); `B/scheduling/internal/video/ExternalLinkVideoRoomProvider.java` (`@ConditionalOnProperty app.providers.video=external-link`); `JoinInfo` thêm `kind`, `url`; LiveKit/fake trả `EMBEDDED`; `MEETING_URL_MISSING` vào `ErrorCode`; dòng matrix (U11)
- [x] T224 [P] FE: ô "Link phòng học" trong hồ sơ giáo viên (giáo viên tự sửa, giáo vụ sửa được); `ClassroomPage`: `EXTERNAL` → nút mở thẻ mới (`noopener,noreferrer`), `EMBEDDED` giữ LiveKit; thông điệp `MEETING_URL_MISSING`; Vitest (U11)

### U9 — Nhãn câu hỏi & chủ đề (B3a · P0)

- [x] T225 [P] [US2] Mở rộng `BT/learning/internal/test/authoring/TestValidatorTest.java` (viết trước): bài PLACEMENT/BOTH thiếu `level`/`knowledge`/chủ đề → `QUESTION_LEVEL_MISSING`, `QUESTION_KNOWLEDGE_MISSING`, `QUESTION_TOPIC_MISSING`; chủ đề ngừng dùng → `TOPIC_INACTIVE`; bài TEACHING không bắt (U9)
- [x] T226 [P] [US2] IT `BT/learning/TestTopicIT.java`: A tạo/sửa/ngừng chủ đề, trùng tên → 409 `TOPIC_NAME_TAKEN`; T chỉ đọc (403 khi ghi); `PUT /tests/{id}/draft` lưu và trả lại `level`, `knowledge`, `topicIds`; tạo bản nháp mới từ bản đã xuất bản sao chép nhãn (U9)
- [x] T227 [P] [US3] Unit `BT/learning/internal/test/vocab/VocabLookupTest.java`: tra nguyên dạng, rồi bỏ đuôi `s`/`es`/`ed`/`ing`; không có → `ABOVE_B2` (U9)
- [x] T228 [US2] Migration `MIG/V202611251010__learning_question_labels.sql`: `test_question.level`, `knowledge` (CHECK); `test_topic`; `test_question_topic`; `vocab_word` + nạp `resources/db/data/cefrj-vocab.csv` (CEFR-J, ghi nguồn trong `backend/README.md`; xác nhận điều khoản trước khi lên bản thật — RK-13) (U9)
- [x] T229 [US2] BE: entity/repository chủ đề và nhãn; `TestAuthoringService` lưu/đọc/sao chép nhãn; `TestValidator` lỗi mới; `B/learning/internal/test/topic/TopicController.java` (`GET/POST/PATCH /test-topics`); `VocabService`; dòng matrix; seed demo: ~15 chủ đề + gán nhãn đủ 20 câu bài test đầu vào (U9)
- [x] T230 [P] [US2] FE trình soạn: chọn mức, loại kiến thức, chủ đề (chọn nhiều) cho từng câu; thanh tổng thêm số câu theo mức và chủ đề; thông điệp lỗi xuất bản mới; trang `F/features/admin/tests/TopicsPage.tsx` (giáo vụ); MSW `tests-authoring.ts`; Vitest (U9)

### U5 bổ sung — chẩn đoán (B3b · P0)

- [x] T231 [P] [US3] Unit `BT/learning/internal/test/scoring/DiagnosisTest.java` (viết trước, NFR-REL-11): mức đạt khi ≥ 0,70 ở mức đó và mọi mức thấp hơn có câu; mức không có câu bỏ qua; `BELOW_A1`; kỹ năng có tự luận chưa chấm → `pending`; tỷ lệ theo `knowledge`; chủ đề yếu (≥ 0,50, ≥ 2 câu, sắp giảm dần); câu nhiều chủ đề; mức từ vựng theo tỷ lệ không đánh dấu ≥ 0,90; bài TEACHING không gán mức dùng bảng % (U5)
- [x] T232 [P] [US3] IT `BT/learning/UnknownWordIT.java`: đánh dấu khi `IN_PROGRESS` và sau khi nộp; gửi lại cùng danh sách không đổi gì; người khác → 404; quá 50 từ → 400; `vocabLevel` tính lại sau khi đánh dấu thêm; mở rộng `AnswerLeakIT` cho endpoint này (NFR-SEC-14); `AnonymizationIT` xóa `attempt_unknown_word` (NFR-PRIV-07) (U5)
- [x] T233 [US3] Trong migration `MIG/V202611191230__learning_test_attempts.sql` (T119): thêm `test_attempt_knowledge`, `test_attempt_topic`, `attempt_unknown_word`, cột `vocab_level`, `overall_cefr VARCHAR(8)` (U5)
- [x] T234 [US3] BE: `B/learning/internal/test/scoring/Diagnosis.java` (hàm thuần) + `DiagnosisProperties` (`app.placement.diagnosis.*`); gọi khi nộp, khi chấm xong tự luận, khi đánh dấu từ; `PUT /attempts/{id}/questions/{qid}/unknown-words`; `ResultView.diagnosis`, `preliminary.weakTopics/vocabLevel`; `TestAnonymizationListener` xóa từ đã đánh dấu; dòng matrix (U5)

### U6 bổ sung — đánh dấu từ & hiển thị chẩn đoán (B3b · P0)

- [x] T235 [P] [US3] Test `F/features/tests/shared/WordMarker.test.tsx`: tách từ (bỏ dấu câu), chạm để đánh dấu/bỏ, gửi theo câu có debounce, giữ sau khi tải lại; dùng được ở trang làm bài và trang kết quả (U6)
- [x] T236 [US3] FE: `F/features/tests/shared/WordMarker.tsx`; tích hợp `AttemptPage` và `ResultPage`; `ResultPage` thêm phần "Chẩn đoán": tỷ lệ Ngữ pháp / Từ vựng / Hiểu nghĩa, danh sách chủ đề yếu ("Giới từ — sai 3/4"), mức từ vựng + từ đã đánh dấu theo mức, "Dưới A1"; `ProficiencyPanel` khối sơ bộ thêm chủ đề yếu, mức từ vựng; MSW `tests-taking.ts`; Vitest (U6)

### U7 sửa — giáo viên hiện tại (B4 · P1)

- [x] T237 [US4] `SelfEnrollmentService.create` gán giáo viên hiện tại của học viên (null nếu chưa có); cập nhật kỳ vọng T148/T149 (`teacherId` = giáo viên hiện tại hoặc null); S-US4.6 phân công qua `PUT /students/{id}/teacher`; `SelfEnrollmentsPanel` gọi theo học viên (U7)

### U12 — Vận hành thật (B3a/B3b · P0)

- [x] T238 [P] Bật `server.forward-headers-strategy=framework` cho bản chạy sau Caddy (`SERVER_FORWARD_HEADERS_STRATEGY` trong `deploy/docker-compose.prod.yml` và `deploy/docker-compose.demo.yml`); kiểm Caddy ghi đè `X-Forwarded-For` của client; IT: hai IP khác nhau qua header không chung bộ đếm (NFR-SEC-13) (U12)
- [x] T239 [P] Soạn chính sách bảo vệ dữ liệu cá nhân cho trang `/policy` (bản mẫu theo Luật BVDLCN: mục đích, dữ liệu thu thập, thời gian lưu, quyền chủ thể, người dưới 16 tuổi, liên hệ; ghi nguồn CEFR-J), tăng `POLICY_VERSION`; nhóm duyệt nội dung (T151, BUG-PUB-002) (U12)
- [ ] T240 Deploy lên VPS 4 GB: (người dùng) thuê VPS + tạo Brevo/R2; chạy `deploy/deploy.sh` với `VIDEO_PROVIDER=external-link`, không bật `demo-seed` công khai (hoặc đổi mật khẩu ngay); sao lưu `data/files` cùng DB; chạy checklist mục 2.7 của `notes/chi-phi-va-deploy.md` (U12)
- [ ] T241 [P] k6 `perf/web-200-users.js`: 200 người dùng ảo trên bản deploy (đăng nhập, trang chủ, lịch, xem khung giờ, làm test); ngưỡng p95 < 500 ms, p99 < 1 s, 5xx = 0; ghi kết quả `perf/results/` (NFR-SCAL-01) (U12)
- [ ] T242 Phiên thử với thành viên nhóm trên bản deploy: soạn bài 20 câu có nhóm nghe (≥ 2 người, < 30 phút) và đăng ký (3 người, < 3 phút); ghi kết quả vào báo cáo build-test (NFR-UX-01, UX-02; thay phần người thử của T106) (U12)

**Checkpoint B3b**: trên bản deploy, Playwright "đăng ký → xác thực → làm test (đánh dấu từ) → kết quả có chủ đề yếu"; vào phòng học bằng link ngoài; k6 200 VU đạt.

---

## Dependencies & Execution Order

### Thứ tự unit / bolt (DAG theo aidlc/unit-of-work.md)

```text
B1:  U1 (Phase 1–2)
       ├──> U2 (Phase 3)  ──────────────┐
       ├──> U3 (Phase 4) ──> U5 (Phase 6) ──┐
       └──> U4 (Phase 5) ──> U6 (Phase 7) ──┼──> U8 (Phase 9, B4)
                             U2 ──> U7 (Phase 8)
B2:  U2, U3, U4 song song      B3: U5, U6, U7 song song      B4: U8      Polish: sau U8 (k6, e2e từ cuối B3)
```

| Unit | Phụ thuộc cứng | Ghi chú |
|------|----------------|---------|
| U1 | — | Chặn mọi unit sau |
| U2 | U1 | `RateLimiter`, mã lỗi, cờ `essential`, route `/register`, `/verify-email` |
| U3 | U1 | `FileStorage`, multipart, mã `TEST_*`/`FILE_*`, khung matrix |
| U4 | U1 (hợp đồng với U3) | Làm trên MSW; task "Nối API" cuối phase cần U3 đã merge |
| U5 | U3 | Bảng soạn bài, `TestScoring`, `PaperView`, `MediaAccessPolicy` |
| U6 | U4 (hợp đồng với U5) | Dùng `QuestionRenderer`; task "Nối API" cần U5 đã merge |
| U7 | U2 | `GET /me/student-status`, nhánh tiềm năng trong `RequireRole` |
| U8 | U5, U6 | Dùng lại `AttemptService`, `GradingService`, `AttemptPage`, `ResultPage`, trang chấm |
| Polish | U8 (k6 và e2e chạy được từ cuối B3) | |

Không có cạnh U2 → U5: IT của U5 dùng học viên do giáo vụ tạo hoặc `createProspect()`.

### Trong mỗi unit

- Task test (mục "Tests trước") viết trước và phải **đỏ**; rồi migration → entity/domain → service → controller → listener/template → FE.
- Dòng matrix của unit (`rows*002()`) viết cùng nhóm test, chạy xanh khi controller xong.
- FE: test → MSW handler → trang; "Nối API" luôn là task cuối của unit FE.
- Chia PR < ~400 dòng khi có thể: (1) migration + domain + test, (2) service + web + matrix, (3) FE.

### Tệp dùng chung (tránh xung đột khi chạy song song)

- `ErrorCode`, `application*.yml`, `router.tsx`, `AppLayout.tsx`, `MSW/index.ts`, `lib/api/*.ts`, `useApiErrorToast.ts`: chỉ U1 sửa (unit sau chỉ sửa client nếu lệch contract, trong task "Nối API").
- `AuthorizationMatrixIT`: mỗi unit chỉ sửa phương thức `rows*002()` của mình.
- `RequireRole.tsx`: chỉ U2. `frontend/package.json`: chỉ U4. `DispatchService`: chỉ U1. `CatalogEvents`: chỉ U7. `LearningEvents`: U5 rồi U8.

---

## Parallel Examples

### Bolt B1 (U1)

```text
# Test trước, chạy song song (khác file):
T004 InMemoryRateLimiterTest · T005 FileStorageContractTest (+2 lớp con) · T006 GlobalExceptionHandlerTest
T007 NotificationDispatchTest · T008 EssentialFlagUsageTest · T009 FileSystemImportTest
# Cài đặt BE song song (sau T001, T002):
T011 ErrorCode · T013 shared/ratelimit · T014 shared/storage · T018 ApiTestSupport
# FE: T019 types.ts trước, rồi song song:
T020 auth.ts + users.ts · T021 catalog.ts · T022 tests.ts · T023 useApiErrorToast.test · T025 MSW skeleton · T026 placeholder · T029 ForgotPasswordPage.test
```

### Bolt B2 (U2 ‖ U3 ‖ U4 — ba agent song song)

```text
Agent U2: T031–T039 (IT + unit test) song song → T040 matrix → T041 migration 1210 → T042, T044 song song → T043
          → T045–T053 (T050, T052, T054 song song) → FE T055–T058 song song → T059 → T060–T065
Agent U3: T066–T070 (TestScoringTest, CefrBandsTest, TestValidatorTest, AudioFileInspectorTest, TestVersionTest) song song
          → T071–T074 (IT) → T075 matrix → T076 migration 1220 → T077, T078 song song → T079–T088
Agent U4: T089–T093 (Vitest) song song → T094 @dnd-kit → T095, T096 song song → T097 → T098–T101 song song
          → T102, T103, T104 → T105 nối API (sau khi U3 merge) → T106
```

### Bolt B3 (U5 ‖ U6 ‖ U7 — ba agent song song)

```text
Agent U5: T107–T117 song song → T118 matrix → T119 migration 1230 → T120–T122 song song → T123–T132
Agent U6: T133–T138 (Vitest) song song → T139, T140 song song → T141–T143 → T144–T146 song song → T147 nối API (sau U5)
Agent U7: T148–T154 song song → T155 matrix → T156 migration 1240 → T157, T160 song song → T158, T159, T161–T168
          → FE T169–T173 song song → T174–T179 → T180 nối API
```

### Bolt B4 (U8)

```text
T181–T186 song song → T187 matrix → T188 migration 1250 → T189 → T190–T197 (T192, T193, T195, T196 song song)
→ FE T198–T201 song song → T202–T205 → T206 nối API
# Polish sau B4: T207, T208, T210, T211 song song → T209 → T212 → T213
```

---

## Implementation Strategy

### MVP trước (US1–US3 = U1 + U2 + U3 + U4 + U5 + U6)

1. B1: xong U1 (Phase 1–2) — hạ tầng chung, `forgot-password` 429 thật.
2. B2: U2, U3, U4 song song. **Dừng và kiểm**: quickstart bước 1–7 (US1, US2 độc lập).
3. B3 phần MVP: U5 và U6. **Dừng và kiểm**: quickstart bước 8–11 (US3); e2e "đăng ký → xác thực → làm test → kết quả".
4. MVP = người ngoài tự đăng ký, giáo vụ soạn đề, học viên tiềm năng làm test và thấy CEFR sơ bộ.

### Tăng dần sau MVP

5. U7 (US4, P2, cùng B3 nếu đủ người): tư vấn + tự ghi danh → quickstart bước 12–14; e2e mở rộng tới tư vấn/ghi danh.
6. U8 (US5, P3, B4): giao bài trong dạy học → quickstart bước 15–17.
7. Polish: k6, e2e toàn luồng, matrix đủ endpoint, tài liệu, `verify` toàn feature.

### Nếu thiếu thời gian

Cắt theo thứ tự: U8 (P3) → phần Should của NFR (PERF-04, PERF-08, SEC-12, REL-10, đo tay UX-01/UX-02/PERF-06).
Không cắt test trọng yếu (constitution IV).

---

## Notes

- [P] = khác file, không phụ thuộc task chưa xong; các task sửa cùng một tệp không bao giờ cùng có [P] trong một phase.
- Mỗi task kết thúc bằng tag unit `(Ux)` để `speckit-aidlc-map-tasks` ánh xạ; nhãn `[USx]` truy vết về spec.md.
- Xác nhận test đỏ trước khi cài đặt; commit sau mỗi task hoặc nhóm logic; dừng ở mỗi Checkpoint để kiểm unit độc lập.
- Ba điểm lệch tài liệu cần người dùng xác nhận khi review: (1) CHECK `enrollment` nguyên văn chặn tự hủy khi chưa có
  giáo viên — task U7 dùng `status IN ('PENDING_PAYMENT','CANCELLED') OR teacher_id IS NOT NULL`; (2) `FILE_NOT_FOUND`
  ở data-model không có trong 19 mã — dùng `NOT_FOUND`; (3) rate limiter đầy: nfr SEC-12 nói trả 429, research R-18 P-7
  (mới hơn) nói xóa khóa cũ nhất — task theo R-18.

## Phase 11: Convergence

- [x] T244 Thêm bộ lọc học viên "Tiềm năng" / "Đang học" cho giáo vụ ở danh sách học viên: catalog trả cờ `prospect` cho danh sách (không gọi identity → catalog), FE `UsersPage` thêm lựa chọn lọc; cập nhật contracts, AuthorizationMatrixIT per FR-S06 (partial)
- [x] T245 Thêm rate limit gửi lại link xác thực theo IP (`resend-ip`, khóa `app.ratelimit.resend-per-ip-hour`, kiểm trước truy vấn DB) bên cạnh giới hạn theo email; IT 429 per FR-S03 (partial)
- [x] T246 Cho đổi tên bài kiểm tra: trường `title` trong PUT draft (hoặc PATCH `/tests/{id}`), ô sửa tên trong `TestInfoCard`; cập nhật contracts per FR-S07, FR-S08 (missing)
- [x] T247 Hiện trình sửa bảng ngưỡng CEFR cho bài Dạy học (loại duy nhất dùng bảng ngưỡng), ẩn hoặc ghi "không dùng" cho bài Test đầu vào/Cả hai (`TestEditorPage.tsx` `showsCefr`) per FR-S17, Clarification 2026-11-25 (contradicts)
- [x] T248 Cho chấm thử khi xem trước dùng cùng `Diagnosis` như chấm thật (mức theo nhãn câu với bài PLACEMENT/BOTH), hoặc bỏ hiện CEFR khi xem trước bài đã gán mức per US2/AC7, FR-S17 (partial)
- [x] T249 Cho nhân sự (giáo vụ, giáo viên chấm) thấy điểm từng câu trắc nghiệm ở màn chấm và hồ sơ; chỉ ẩn với chủ lượt (cờ người xem trong `ResultAssembler`, `GradingService`) per Clarification 2026-11-29, FR-S19 (partial)
- [x] T250 Thêm link "Quên mật khẩu?" vào `RegisterSentPage`; dùng chung bucket theo email cho đăng ký và gửi lại (hoặc ghi quyết định tách vào research) per US1/AC4, NFR P-1 (partial)
- [x] T251 Tính tuổi dưới 16 theo thời điểm đăng ký thay vì lúc xác thực (lưu mốc đăng ký); unit test Clock giả qua sinh nhật per FR-S04 (contradicts)
- [x] T252 Chặn giáo viên nhân bản bài thư viện mục đích Test đầu vào thành bài riêng "chết": đổi purpose sang BOTH/TEACHING hoặc từ chối per contracts POST /tests, M-15 (unrequested)
- [x] T253 Cho đánh dấu từ không hiểu ở trang kết quả với cả bài được giao (bỏ điều kiện `isPlacement`), hoặc ghi Clarification giới hạn FR-S30 sau khi nộp cho test đầu vào per FR-S30 (partial)
- [x] T254 Ghi quyết định "câu tự luận bỏ trống được 0 điểm ngay khi nộp, không vào hàng đợi chấm" vào spec Clarifications/research, hoặc đưa câu trống vào hàng đợi per FR-S10, FR-S18 (unrequested)
- [x] T255 Chặn chấm lại lượt đã hoàn tất, hoặc cho chấm lại có chủ đích kèm thông báo cập nhật kết quả cho học viên per FR-S18 (unrequested)
