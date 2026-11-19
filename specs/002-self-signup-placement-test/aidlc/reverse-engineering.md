# Reverse Engineering — 002 Tự đăng ký, test thử trình độ, công cụ soạn bài kiểm tra

**Stage**: AI-DLC 2.1 (brownfield) · **Ngày**: 2026-11-19 · **Nhánh khảo sát**: `main` @ `59f6165`

Đường dẫn viết tắt: `BE` = `backend/src/main/java/com/englishplatform`, `MIG` = `backend/src/main/resources/db/migration`, `FE` = `frontend/src`, `S001` = `specs/001-personalized-english-tutoring`.

---

## 1. Tech stack và phiên bản

| Lớp | Thành phần | Phiên bản | Nguồn |
|---|---|---|---|
| Runtime | Java | 21 | `backend/pom.xml` (`java.version`), enforcer `[21,)` |
| Framework | Spring Boot parent | **4.1.1** | `backend/pom.xml` (parent) |
| Modulith | spring-modulith-bom | 2.1.1 (BOM riêng) | `backend/pom.xml` (`spring-modulith.version`) |
| Starter | webmvc, validation, data-jpa, security, oauth2-resource-server (JWT HS256), flyway + flyway-database-postgresql, mail, thymeleaf, actuator, modulith core + jdbc | theo BOM Boot | `backend/pom.xml` |
| Thư viện khác | springdoc 3.1.1, ShedLock 7.10.1, livekit-server 0.10.0, PostgreSQL driver | | `backend/pom.xml` |
| Build | Maven wrapper (`mvnw`), failsafe (`*IT`), enforcer (cấm H2), spotless 3.10.4 (google-java-format) | | `backend/pom.xml` |
| Test | spring-boot-testcontainers, testcontainers-postgresql (`postgres:16`), modulith-starter-test, security-test | | `backend/pom.xml`; `backend/src/test/java/com/englishplatform/support/PostgresContainerConfig.java:15` |
| FE | React 19.2, react-router 7.18, Vite 8.3, TypeScript ~5.9, Tailwind 4.3, TanStack Query 5, react-hook-form 7 + zod 4, sonner, recharts, FullCalendar 6, livekit-client 2.23 | | `frontend/package.json` |
| FE test/tooling | vitest 5, Testing Library, jsdom, MSW 3, Playwright 1.64, oxlint, prettier, openapi-typescript | | `frontend/package.json` |
| CI | GitHub Actions: `./mvnw -B verify`, `spotless:check`; FE `npm ci`, lint, prettier check, vitest, build; gitleaks | Node 22, Temurin 21 | `.github/workflows/ci.yml` |

---

## 2. Bản đồ module

### Backend (`com.englishplatform`, Spring Modulith)

| Module | Package con chính | Bảng sở hữu (migration) |
|---|---|---|
| `identity` | `internal` (UserAccount, AuthToken, PolicyConsent, GuardianConsent, Auth/Invitation/PasswordReset/Consent/UserAdmin service, ConsentGateFilter), `internal/privacy` (AnonymizationService, DataSubjectRequest, GuardianConsentService), `internal/web`, `internal/seed` | `user_account`, `auth_token`, `policy_consent`, `guardian_consent`, `data_subject_request` (`MIG/V2__identity.sql`) |
| `catalog` | `internal/course` (Course, CoursePackage), `internal/enrollment` (Enrollment, TeacherAssignmentHistory, EnrollmentApiImpl), `internal/profile` (StudentProfile, TeacherProfile), `internal/jobs`, `internal/web` | `teacher_profile`, `student_profile`, `course`, `package`, `enrollment`, `teacher_assignment_history` (`MIG/V4__catalog.sql`) |
| `scheduling` | `internal/availability`, `internal/session`, `internal/slot`, `internal/video` (LiveKit/Fake), `internal/jobs`, `internal/report` | `availability_rule`, `availability_exception`, `session` (`MIG/V5__scheduling.sql`) |
| `learning` | `internal/proficiency`, `internal/path`, `internal/report`, `internal/assignment`, `internal/feedback`, `internal/progress`, `internal/jobs` | `proficiency_assessment`, `learning_goal`, `learning_path`, `milestone`, `topic`, `path_revision` (V6); `session_report`, `assignment`, `submission` (V7); `session_feedback` (V9) |
| `billing` | `internal` (Payment, Receivable, PaymentService, BillingReportService, EnrollmentCreatedListener), `internal/web` | `receivable`, `payment` (`MIG/V8__billing.sql`) |
| `notification` | `internal` (DispatchService, listeners theo module, Smtp/FakeEmailSender, RetryDispatchJob), `internal/web` | `notification`, `notification_dispatch` (`MIG/V3__notification.sql`) |
| `shared` (OPEN) | `config`, `persistence` (BaseEntity), `security` (SecurityConfig, CurrentUser, SecurityFilterContributor), `web` (BusinessException, ErrorCode, GlobalExceptionHandler) | `shedlock`, `event_publication` (`MIG/V1__shared_infra.sql`) |

`shared` khai báo `@ApplicationModule(type = OPEN)` (`BE/shared/package-info.java:5`). Không module nào khác có `package-info.java`, tức là không có named interface hay `allowedDependencies`.

### Frontend features (`FE/features`)

`admin/{dashboard,privacy,users}`, `auth` (Login, AcceptInvite, ForgotPassword, ResetPassword, Policy, ConsentGate), `billing`, `catalog/{courses,packages,enrollments,profiles}`, `classroom`, `learning/{assignments,feedback,path,proficiency,progress,report}`, `notifications`, `scheduling`. Hạ tầng: `FE/app` (router, AuthProvider, RequireRole, AppLayout, theme), `FE/lib/api/*.ts` (client theo module), `FE/mocks/handlers/*` (MSW).

---

## 3. Entry points và public API

### Type ở package gốc (public API liên module)

| Module | Type | Ghi chú |
|---|---|---|
| identity | `UserDirectory` (`find`, `requireActive`, `isAwaitingGuardianConsent`, `requireNotAnonymized`, `findAdmins`, `findByEmail`, `findAll`, `search`) | `BE/identity/UserDirectory.java:9-38` |
| identity | `UserView`, `Role` (ADMIN/TEACHER/STUDENT), `UserStatus` | `BE/identity/UserView.java`, `Role.java:4-8`, `UserStatus.java:4-9` |
| identity | Event: `UserInvited`, `PasswordResetRequested`, `UserDeactivated`, `StudentAnonymized` | `BE/identity/*.java` |
| identity | SPI `UserDeactivationGuard` | `BE/identity/UserDeactivationGuard.java:9` |
| catalog | `EnrollmentApi` (get, findByStudent, findAssigned*, reserve/release/consume…, `activateOnFirstPayment`, `isAssigned`), `EnrollmentView`, `EnrollmentStatus`, `CatalogEvents` (EnrollmentCreated/Activated, TeacherReassigned, EnrollmentRenewalDue), SPI `GoalStatusProvider` | `BE/catalog/*.java` |
| scheduling | `SessionQueryApi`, `SessionStatus`, `SchedulingEvents`, port `VideoRoomProvider` | `BE/scheduling/*.java` |
| learning | `LearningEvents` (SessionReportOverdue/Submitted, AssignmentSubmitted, AssignmentGraded) | `BE/learning/LearningEvents.java:11-17` |
| billing | event `PaymentRecorded` | `BE/billing/PaymentRecorded.java` |
| notification | port `EmailSender` | `BE/notification/EmailSender.java:7-12` |

### REST controller chính (tiền tố `/api/v1`)

| Controller | Đường dẫn | Ghi chú |
|---|---|---|
| `identity/internal/web/AuthController` | `/auth/policy`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/accept-invite`, `/auth/forgot-password` (luôn 202), `/auth/reset-password` | `AuthController.java:52-109` |
| `identity/internal/web/MeController` | `/me` (GET trả `status`, `consentRequired`, `currentPolicyVersion`), PATCH `/me`, POST `/me/consents` | `MeController.java:30-79` |
| `identity/internal/web/UserAdminController` | `/users` (tạo, xem, đổi trạng thái, gửi lại lời mời, policy-consents) | `UserAdminController.java:32-120` |
| `identity/internal/web/GuardianConsentController` | `/students/{studentId}/guardian-consent` | `GuardianConsentController.java:22` |
| `identity/internal/web/DataSubjectRequestController` | `/data-subject-requests` (…`/anonymize`) | `DataSubjectRequestController.java:29-101` |
| `catalog/internal/web/*` | `/courses`, `/packages`, `/enrollments` (POST chỉ ADMIN), `/students`, `/students/{id}/profile`, `/teachers/{id}/profile` | `EnrollmentController.java:110-111`, `PackageController.java:31-104`, `ProfileController.java:82-115` |
| `learning/internal/web/*` | `/assignments`, `/students/{studentId}/assessments|proficiency|goals`, learning path, reports, progress, feedback | `AssignmentController.java:25-100`, `ProficiencyController.java:32-158` |
| `scheduling/internal/web/*` | sessions, availability, teacher reports | `SessionController.java:124-244` |
| `billing/internal/web/*` | receivables/payments, billing report | |
| `notification/internal/web/*` | notifications của người dùng | |

---

## 4. Data store, schema, migration Flyway

- PostgreSQL (Testcontainers `postgres:16` cho test); `ddl-auto: validate`; `hibernate.jdbc.time_zone: UTC` (`backend/src/main/resources/application.yml:9-14`).
- Flyway `out-of-order: true` (`application.yml:15-19`). Lý do ghi trong file: số migration gán trước theo module.
- Event publication của Modulith dùng JDBC (`event_publication` ở `MIG/V1__shared_infra.sql:16`), `completion-mode: delete`, `republish-outstanding-events-on-restart: true` (`application.yml:38-45`).
- **Danh sách migration hiện có**: `V1__shared_infra`, `V2__identity`, `V3__notification`, `V4__catalog`, `V5__scheduling`, `V6__learning_profile`, `V7__learning_reports`, `V8__billing`, `V9__learning_feedback`, `V202610181200__session_outcome_change`, `V202610211200__notification_owner`, `V202610211300__notification_dispatch_anonymize`, `V202611031500__dispatch_about_student`, `V202611031600__user_account_version`, `V202611031700__enrollment_cancel_audit`, `V202611091200__session_interruption_decision`, **`V202611091300__session_report_close`** (mới nhất).
- **Quy ước cho migration mới**: dùng dạng timestamp `VyyyyMMddHHmm__<mô_tả>.sql` lớn hơn `202611091300`, ví dụ `V202611191200__...`. Không sửa migration đã merge (constitution V).
- CHECK constraint sẽ phải sửa bằng migration mới (DROP/ADD CONSTRAINT):
  - `user_account.status` IN 4 giá trị (`MIG/V2__identity.sql:13-14`).
  - `auth_token.type` IN ('INVITE','PASSWORD_RESET','REFRESH') (`MIG/V2__identity.sql:31`).
  - `enrollment.teacher_id UUID NOT NULL` (`MIG/V4__catalog.sql:55`), `teacher_assignment_history.to_teacher_id NOT NULL` (`V4__catalog.sql:84`).
  - `proficiency_assessment.type` IN ('PLACEMENT','PERIODIC'), `assessed_by NOT NULL`, 5 cột kỹ năng NOT NULL (`MIG/V6__learning_profile.sql:8-15`).
  - `user_account_dob_chk`: STUDENT bắt buộc ngày sinh (`V2__identity.sql:20-22`). Tự đăng ký có ngày sinh nên không vướng.

---

## 5. Tích hợp ngoài, port/adapter

| Port | Vị trí | Adapter thật | Adapter fake | Chọn bằng |
|---|---|---|---|---|
| `EmailSender` | `BE/notification/EmailSender.java:7` | `SmtpEmailSender` (`matchIfMissing=true`) `BE/notification/internal/SmtpEmailSender.java:13` | `FakeEmailSender` `.../FakeEmailSender.java:12` | `app.providers.email` (`application.yml:81`) |
| `VideoRoomProvider` | `BE/scheduling/VideoRoomProvider.java` | `LiveKitVideoRoomProvider` `.../video/LiveKitVideoRoomProvider.java:23` | `FakeVideoRoomProvider` `.../video/FakeVideoRoomProvider.java:11` | `app.providers.video` (`application.yml:80`) |
| **Lưu trữ tệp (`FileStorage`)** | **Chưa có.** Không có class, cấu hình `app.providers.storage` hay cấu hình multipart nào (grep `storage|upload|multipart` trong `BE` và `resources` không ra kết quả). | — | — | — |

- `FileStorage` đã được thiết kế ở 001 (`S001/aidlc/nfr.md:107`, `:181` NFR-SEC-09 presigned URL; `:201`) nhưng **bị cắt theo K2** (`S001/aidlc/unit-of-work.md:86`: "không upload tệp/âm thanh, không pre-signed URL, không adapter s3"). Feature 002 (FR-S13, tệp âm thanh ≤ 20 MB) phải **tạo port mới** kèm adapter fake và adapter thật. Sao lưu R2 ở 001 dùng công cụ riêng trong sidecar, không qua port.
- Email render bằng Thymeleaf `templates/email/*.html` (14 template, ví dụ `invite.html`, `reset-password.html`).
- SDK ngoài chỉ được import trong adapter: `jakarta.mail`/`JavaMailSender` chỉ ở `SmtpEmailSender.java:4-19`, `io.livekit` chỉ ở `LiveKitVideoRoomProvider.java:4-8`. Chưa có ArchUnit tự động chặn (`S001/aidlc/build-test-U1.md:64`).
- Job nền: ShedLock + `@Scheduled` (`EnrollmentLifecycleJob.java:37-38`, `ReportOverdueJob.java:28-29`, `RetryDispatchJob.java:31-32` chạy mỗi 60 s).

---

## 6. Lệnh build/test

| Mục đích | Lệnh | Ghi chú |
|---|---|---|
| BE unit + IT + modulith verify | `cd backend && ./mvnw -B verify` | IT `*IT` qua failsafe; cần Docker cho Testcontainers (`postgres:16`, `withReuse(true)`) |
| BE format | `./mvnw -B spotless:check` | CI chạy (`.github/workflows/ci.yml`) |
| FE | `npm ci && npm run lint && npx prettier --check src && npm run test -- --run && npm run build` | theo `ci.yml` |
| FE e2e | `npm run e2e` (Playwright, `frontend/e2e/demo.spec.ts`) | không chạy trong CI |
| Sinh type API | `npm run gen:api` (đọc `/v3/api-docs` lúc BE chạy local) | api-docs tắt ngoài profile local (`application.yml:50-54`) |

- Test ranh giới: `ModularityTests.verifiesModuleBoundaries()` gọi `ApplicationModules.verify()` (`backend/src/test/java/com/englishplatform/ModularityTests.java:13-16`). File này cũng sinh tài liệu module bằng `Documenter`.
- Profile test: `email: fake`, `video: fake`, tắt cron job (`backend/src/test/resources/application-test.yml`).
- Kết quả gần nhất có ghi lại: 98 unit, 159 IT xanh (`S001/aidlc/build-test-all.md:33`, `:301`). Báo cáo này không chạy lại.

---

## 7. Điểm nóng test coverage

Không có JaCoCo (grep `jacoco` trong `pom.xml` không ra), nên dưới đây chỉ dựa trên danh sách test có trong repo.

- **Có phủ**: luồng auth/mời/reset (`identity/AuthFlowIT`), guardian consent (`GuardianConsentIT`), consent gate (`ConsentGateFilterTest`), ẩn danh hóa (`privacy/AnonymizationIT`), ma trận phân quyền (`security/AuthorizationMatrixIT`, `OwnershipHardeningIT`), ghi danh (`catalog/EnrollmentTest`, `EnrollmentApiIT`, `CatalogFlowIT`), billing (`BillingFlowTest`, `PaymentServiceTest`), bài tập (`learning/AssignmentFlowIT`), dispatch (`NotificationDispatchIT/Test`).
- **Điểm nóng cho 002**:
  - `AuthorizationMatrixIT` phải bổ sung mọi endpoint mới, kể cả endpoint public (FR-S27, constitution V).
  - Chưa có test rate limit, vì rate limit chưa tồn tại (xem §9.3).
  - `ConsentGateFilterTest` và `AuthFlowIT` phải mở rộng khi thêm trạng thái mới, vì filter đang chặn mọi trạng thái khác `ACTIVE` (§9.1).
  - Hàm kích hoạt ghi danh khi thanh toán đầu tiên chưa kiểm tra giáo viên (§9.5), nên cần test mới trong `BillingFlowTest`/`EnrollmentApiIT`.
  - FE chưa có test cho `features/auth/*`. Có 22 file test FE, không file nào ở `features/auth` (`find frontend/src -name "*.test.*"`). MSW chưa có handler cho billing và privacy (`FE/mocks/handlers/index.ts`).
  - Kiểm thử chấm điểm trắc nghiệm, ngưỡng CEFR, đồng hồ phía server (SC-S04, SC-S06) là logic mới hoàn toàn.

---

## 8. Vi phạm kiến trúc so với constitution

| Nguyên tắc | Hiện trạng | Bằng chứng |
|---|---|---|
| I. Ranh giới module | Không thấy import chéo vào `*.internal` của module khác (grep `import com.englishplatform.<m>.internal` ngoài chính module đó không ra kết quả); `verify()` chạy trong CI | `ModularityTests.java:15`, `ci.yml` |
| II. Ports & Adapters | Đạt với email và video. **Thiếu port lưu trữ tệp**: constitution II liệt kê "lưu trữ tệp", nhưng 001 đã cắt có chủ đích (K2). 002 cần âm thanh nên bắt buộc thêm port. | `S001/aidlc/unit-of-work.md:86` |
| III. YAGNI | Không có broker hay cache. Rate limit bộ nhớ trong tiến trình đã được 001 đề xuất (R-06) và chỉ đúng khi chạy 1 instance | `S001/aidlc/nfr.md:178`, `:222` |
| IV. Test | Testcontainers Postgres, enforcer cấm H2 | `pom.xml` (enforcer), `PostgresContainerConfig.java` |
| V. Bảo mật | BCrypt(10) (`SecurityConfig.java` `passwordEncoder`), deny-by-default, `@PreAuthorize` ở controller. **NFR-SEC-06 (rate limit) đang hoãn theo K3**, mà 002 lại thêm endpoint công khai không cần đăng nhập. | `S001/aidlc/unit-of-work.md:87`, `S001/aidlc/nfr.md:69` |

Không tìm thấy vi phạm đang hoạt động. Hai khoản nợ (FileStorage, rate limit) trở thành bắt buộc với 002.

---

## 9. Rủi ro và điểm chạm cho feature 002

### 9.1 Luồng tạo tài khoản, mời, đặt mật khẩu; token; UserStatus

- **UserStatus hiện có**: `AWAITING_GUARDIAN_CONSENT`, `INVITED`, `ACTIVE`, `INACTIVE` (`BE/identity/UserStatus.java:4-9`; CHECK `MIG/V2__identity.sql:13-14`; FE `FE/lib/api/types.ts:4`). Chưa có trạng thái "chờ xác thực email" hay "học viên tiềm năng", và chưa có cột nguồn tạo.
- **Giáo vụ tạo**: `UserAdminService.create` (`BE/identity/internal/UserAdminService.java:70-101`):
  - kiểm ngày sinh, trùng email ném `EMAIL_TAKEN` (dòng 82-84, tức 409 lộ email);
  - tạo `INVITED` hoặc `AWAITING_GUARDIAN_CONSENT` nếu dưới mốc tuổi (dòng 93-96);
  - gọi `InvitationService.issueInvite`.
- **Lời mời**: `InvitationService.issueInvite` thu hồi INVITE cũ, sinh token, TTL 72h, phát `UserInvited` (`InvitationService.java:55-81`). `acceptInvite` kiểm `acceptedPolicyVersion` bằng phiên bản hiện hành, `PasswordPolicy`, token còn dùng được, user `INVITED`, đủ đồng ý giám hộ; sau đó `activate(hash)` sang `ACTIVE` và lưu `PolicyConsent` (dòng 83-115).
- **Token**: `AuthToken` (`BE/identity/internal/AuthToken.java:17-21`) gồm `type` INVITE/PASSWORD_RESET/REFRESH, chỉ lưu SHA-256 (`TokenHasher.java:17-31`), `isUsable` (chưa dùng và chưa hết hạn, dòng 48-50). `AuthTokenRepository` có `findByTokenHashAndType`, `revokeAll(user,type,now)` để vô hiệu link cũ, `markUsedIfUnused` chống dùng đồng thời (`AuthTokenRepository.java:12-26`).
  - **Dùng lại được cho xác thực email**: thêm `Type.EMAIL_VERIFY` và TTL 24h; làm theo mẫu `issueInvite`/`issueResetToken` (`PasswordResetService.java:69-82`), tức `revokeAll` rồi lưu token mới. Như vậy đáp ứng FR-S02 ("link cũ mất hiệu lực khi có link mới"). Cần migration sửa CHECK `auth_token.type` (`V2__identity.sql:31`).
  - Nên dùng `markUsedIfUnused` thay cho `markUsed` (như `AuthService.refresh`, `AuthService.java:103`) để chống bấm link hai lần đồng thời. `acceptInvite` hiện chỉ dùng `markUsed` (`InvitationService.java:110`).
- **Đăng nhập**: `AuthService.login` chỉ cho `u.isActive()` (`AuthService.java:65`). `recordLogin` cũng lọc `status = ACTIVE` (`UserAccountRepository.java:29-32`). Refresh cũng lọc `isActive` (`AuthService.java:100`).
- **Chặn mỗi request**: `ConsentGateFilter` trả 401 nếu `!existsByIdAndStatus(id, ACTIVE)` (`ConsentGateFilter.java:59-61`).
- **Rủi ro R1 (cao)**: FR-S04/FR-S05 cần đăng nhập ở trạng thái "Chờ đồng ý người giám hộ" (chỉ thấy thông báo) và "Học viên tiềm năng" (dùng được một số chức năng). Hiện cả 4 điểm trên (login, recordLogin, refresh, filter) đều gắn với `ACTIVE`. Có hai hướng, plan phải chọn:
  - (a) giữ `ACTIVE` cho học viên tiềm năng, rồi suy "tiềm năng" từ việc chưa có ghi danh hoặc từ một cột riêng;
  - (b) thêm giá trị `UserStatus` mới và sửa cả 4 điểm cùng `UserDirectory.requireActive` (`UserDirectoryImpl.java:34-44`).

  Spec ghi rõ "Học viên tiềm năng là một trạng thái của tài khoản học viên, không phải vai trò mới" (spec.md:214).
- **Rủi ro R2 (cao)**: `DispatchService.notify` **bỏ qua mọi email** khi `userDirectory.isAwaitingGuardianConsent(userId)` (`BE/notification/internal/DispatchService.java:70-75`). Hàm này đúng với mọi học viên dưới mốc tuổi chưa có `guardian_consent`, ở bất kỳ trạng thái nào (`UserDirectoryImpl.java:52-60`). Hệ quả: người dưới 16 tuổi tự đăng ký sẽ **không bao giờ nhận email xác thực**, trái FR-S04 (xác thực email trước, chờ đồng ý sau). Plan cần một ngoại lệ có kiểm soát cho email xác thực, hoặc đổi thứ tự luồng.
- **Rủi ro R3**: FR-S03 yêu cầu không lộ email đã tồn tại, nhưng `UserAdminService.create` trả `EMAIL_TAKEN` 409 (`UserAdminService.java:82-84`) và FE đã hiển thị lỗi email trùng tại ô nhập (commit `c6aa45b`). Endpoint tự đăng ký phải luôn trả cùng một phản hồi, theo mẫu `forgot-password` luôn 202 (`AuthController.java:102-106`) và BCrypt giả để cân bằng thời gian (`AuthService.java:36-37`, `:61-62`).
- Email lưu dạng `trim().toLowerCase()` (`UserAccount.java:62`), có unique index `lower(email)` (`V2__identity.sql:24`). Hai request đăng ký đồng thời cùng email sẽ va unique constraint, nên cần xử lý lỗi này mà không lộ thông tin.
- Mật khẩu: `PasswordPolicy.check` và giới hạn 72 byte của BCrypt (`AuthService.java:27`, `:131-136`) dùng lại được.

### 9.2 Đồng ý xử lý dữ liệu (FR-030) và đồng ý người giám hộ

- **Đồng ý chính sách**: entity `PolicyConsent(userId, policyVersion, acceptedAt)` (`PolicyConsent.java:13-30`), unique `(user_id, policy_version)` (`V2__identity.sql:48`). Phiên bản hiện hành lấy từ `app.privacy.policy-version` (`application.yml:88`, `PrivacyProperties.java:7`). Có hai nơi ghi:
  - lúc chấp nhận lời mời (`InvitationService.java:112-114`);
  - `ConsentService.accept` (`ConsentService.java:33-42`) qua `POST /me/consents`.

  Endpoint public `GET /auth/policy` (`AuthController.java:52-55`) trả phiên bản cho form trước khi đăng nhập, nên form đăng ký dùng lại được. Tự đăng ký nên ghi `PolicyConsent` ngay lúc tạo tài khoản (FR-S01).
- **Đồng ý người giám hộ**: entity `GuardianConsent` (một bản ghi mỗi học viên, `student_id UNIQUE`, `V2__identity.sql:54`; `GuardianConsent.java`). Mốc tuổi lấy từ `app.privacy.guardian-consent-under-age` (mặc định 16, `PrivacyProperties.java:13-15`). Tuổi tính theo múi giờ VN (`UserAccount.ageAt`, `UserAccount.java:74-80`); kiểm tra ở `InvitationService.needsGuardianConsent` (`InvitationService.java:122-128`).
- **Gắn vào kích hoạt**: `GuardianConsentService.save` (`BE/identity/internal/privacy/GuardianConsentService.java:52-96`) ghi lần đầu khi học viên đang `AWAITING_GUARDIAN_CONSENT` (hoặc `INVITED` thiếu đồng ý), rồi chuyển sang `INVITED` và gọi `issueInvite` (dòng 93-94). **Luồng này cứng theo mô hình mời.** Với tự đăng ký (đã có mật khẩu, đã xác thực email), bước ghi đồng ý phải chuyển sang "Học viên tiềm năng" và gửi email báo (FR-S04), không gửi lời mời. Cần nhánh mới, phân biệt theo nguồn tạo.
- Danh sách chờ cho giáo vụ: hiện lọc được qua `GET /users?status=AWAITING_GUARDIAN_CONSENT` (`UserAdminService.list`, `UserAdminService.java:60-63`). Chưa có thông báo cho giáo vụ khi một tài khoản rơi vào trạng thái chờ (không có event nào).

### 9.3 SecurityConfig, endpoint public, rate limiting

- Endpoint public: `OPTIONS /**`, `/api/v1/auth/**`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`, `/actuator/health/**`, `/error`; còn lại `authenticated()` (`BE/shared/security/SecurityConfig.java:64-75`).
- `ConsentGateFilter.checked()` miễn đúng các tiền tố đó (`ConsentGateFilter.java:87-94`). Hai danh sách phải đồng bộ bằng tay.
- **Cách thêm endpoint đăng ký**: đặt dưới `/api/v1/auth/` (ví dụ `/auth/register`, `/auth/verify-email`, `/auth/resend-verification`) thì tự động public và được filter miễn kiểm, không phải sửa `shared`. Đặt ngoài tiền tố này thì phải sửa cả `SecurityConfig` và `ConsentGateFilter`.
- Module có thể đóng góp filter qua `SecurityFilterContributor` (`SecurityFilterContributor.java:9-12`, đăng ký ở `SecurityConfig.java:81-83`, chạy sau `BearerTokenAuthenticationFilter`). Đây là chỗ cắm filter rate limit mà không làm `shared` phụ thuộc module nghiệp vụ.
- **Rate limiting: chưa có.** Grep `rate|bucket4j|throttl` không ra kết quả. NFR-SEC-06 đã hoãn theo K3 (`S001/aidlc/unit-of-work.md:87`). Đề xuất của 001 là bộ đếm theo email lưu DB, theo IP lưu bộ nhớ, đủ dùng với 1 instance (`S001/aidlc/nfr.md:178`, R-06 `:222`). FR-S03 biến việc này thành **Must**.
- Lấy IP nguồn: CORS chỉ cho `app.frontend-url` (`SecurityConfig.java` `corsConfigurationSource`). Chưa thấy cấu hình `server.forward-headers-strategy`, nên sau reverse proxy IP có thể sai (xem Open questions).
- JWT chỉ mang `role`, `name`, `tz` (`AccessTokenIssuer.java:29-40`), không mang trạng thái tài khoản. Muốn phân quyền theo "tiềm năng" thì phải tra DB mỗi request (như filter đang làm) hoặc thêm claim.

### 9.4 Hồ sơ học viên (catalog `StudentProfile`)

- `StudentProfile` có khóa chính `user_id` = id của `user_account` (`ProfileBase.java`, `@Id user_id`; `V4__catalog.sql:14-22`), không có FK vật lý sang identity. Trường gồm `self_reported_level`, `occupation`, `notes` (`StudentProfile.java:15-37`).
- **Tạo lười**: `GET /students/{id}/profile` trả bản rỗng chưa lưu khi chưa có bản ghi (`ProfileService.java:92-97`). Bản ghi chỉ được tạo ở lần `PUT` đầu tiên, và chỉ ADMIN được PUT (`ProfileService.java:99-109`; `ProfileController.java:105-106`). Việc tạo tài khoản ở identity **không** tạo hồ sơ.
- Vì vậy tự đăng ký **không cần** tạo `StudentProfile`. Danh sách học viên lấy từ `userDirectory.search(Role.STUDENT, status, q)` (`ProfileService.java:117-127`), nên người tự đăng ký tự xuất hiện. FR-S06 cần thêm bộ lọc "nguồn", hiện chưa có trong `UserDirectory.search` (`UserDirectory.java:38`).
- Đặt tên dễ nhầm: `ProfileService` đã có cờ `needsConsulting` ("Cần tư vấn" = đang có ghi danh mà chưa có mục tiêu, `ProfileService.java:56-68`). Khái niệm này khác "Yêu cầu tư vấn" của FR-S21.

### 9.5 Ghi danh (`Enrollment`, thuộc **catalog**)

- Entity ở `BE/catalog/internal/enrollment/Enrollment.java`. Trạng thái `PENDING_PAYMENT`, `ACTIVE`, `EXHAUSTED`, `EXPIRED`, `CANCELLED` (`BE/catalog/EnrollmentStatus.java`); mặc định `PENDING_PAYMENT` (`Enrollment.java:72`).
- **`teacher_id` NOT NULL** ở cả JPA (`Enrollment.java:43-44`) lẫn DB (`V4__catalog.sql:55`). `TeacherAssignmentHistory.to_teacher_id` cũng NOT NULL (`V4__catalog.sql:84`). FR-S22 yêu cầu teacher trống khi "Chờ thanh toán", nên cần migration bỏ NOT NULL.
- **Ai tạo**: chỉ `EnrollmentService.create` (`EnrollmentService.java:57-84`), qua `POST /enrollments` với `hasRole('ADMIN')` (`EnrollmentController.java:110-111`). Hàm bắt buộc `requireActive(teacherId, TEACHER)` (dòng 65), ghi history kèm teacher (dòng 81), phát `EnrollmentCreated(enrollmentId, studentId, teacherId, priceVnd)` (dòng 82; `CatalogEvents.java:11-12`). Học viên tự đăng ký cần một đường tạo mới không có giáo viên, bản ghi history chỉ tạo khi phân công.
- Phân công lần đầu: `changeTeacher` ném lỗi nếu `teacherId.equals(new)` (`Enrollment.java:243-251`), sẽ NPE khi `teacherId == null`. `EnrollmentService.changeTeacher` phát `TeacherReassigned(from = null)` (`EnrollmentService.java:109-124`); listener của scheduling và notification phải chịu được `from = null`.
- **Kích hoạt**: `EnrollmentApi.activateOnFirstPayment` do billing gọi đồng bộ (`EnrollmentApi.java:54`, `EnrollmentApiImpl.java:109-119`, `PaymentService.java:84`). Hiện **không kiểm tra có giáo viên**, nên FR-S23 cần thêm điều kiện này.
- Chỗ dùng `teacherId` có thể NPE khi null:
  - `BookingService.create` gọi `enrollment.teacherId().toString()` (`BookingService.java:85`), nhưng chỉ sau khi đã chặn trạng thái khác `ACTIVE` (dòng 82-84);
  - `SlotService` trả rỗng khi khác `ACTIVE` (`SlotService.java:61-63`);
  - `LearningDemoSeed.java:107` (chỉ chạy với profile demo-seed).

  Nếu kích hoạt bắt buộc có giáo viên thì `ACTIVE` luôn có teacher.
- `isAssigned`/`ASSIGNED` tính cả `PENDING_PAYMENT` (`Enrollment.java:30-35`, `EnrollmentApiImpl.java:121-126`). Ghi danh chưa có giáo viên không gán cho ai, nên không ảnh hưởng.
- Hủy: `Enrollment.cancel` cho phép `PENDING_PAYMENT` (`Enrollment.java:229-241`), nhưng endpoint `POST /enrollments/{id}/cancel` chỉ cho ADMIN (`EnrollmentController.java:158-159`). Học viên tự hủy (FR-S23) cần endpoint hoặc quyền mới, kèm kiểm tra "chưa có thanh toán". Thông tin thanh toán nằm ở billing, mà catalog không được phụ thuộc billing (`EnrollmentApi.java` javadoc về tránh vòng catalog ↔ billing). Phải kiểm qua trạng thái (`PENDING_PAYMENT` nghĩa là chưa có thanh toán đầu tiên).
- Billing: `EnrollmentCreatedListener` tạo `Receivable` trong `BEFORE_COMMIT` (`BE/billing/internal/EnrollmentCreatedListener.java:22-27`), không dùng `teacherId`. Ghi danh tự đăng ký sinh công nợ ngay khi tạo. Plan cần xác nhận điều này, vì báo cáo công nợ loại ghi danh `CANCELLED` qua `findCancelledIds` (`EnrollmentApi.java` dòng 61-62).
- Thông báo: notification **không** nghe `EnrollmentCreated` (chỉ billing nghe; grep), nên chưa có thông báo cho giáo vụ khi có ghi danh mới (FR-S22).

### 9.6 Gói học: cờ mở bán

- **Chưa có.** `CoursePackage` chỉ có `status` ACTIVE/INACTIVE (`CoursePackage.java:39`; `CatalogItemStatus.java`; `V4__catalog.sql:43`). FR-S24 cần cột mới (ví dụ `open_for_self_enrollment BOOLEAN NOT NULL DEFAULT false`). `GET /packages` hiện cho mọi người đã đăng nhập (`PackageController.java:80-81`). Cần kiểm tra mapping trả về có lộ dữ liệu không cần thiết cho học viên tiềm năng không.

### 9.7 `ProficiencyAssessment` (learning)

- `type` chỉ có `PLACEMENT`/`PERIODIC` (`ProficiencyAssessment.java:20-23`; CHECK `V6__learning_profile.sql:8`). `assessed_by` NOT NULL (`V6:9`). **Cả 5 kỹ năng NOT NULL** (`V6:11-15`). Service bắt buộc đủ 5 kỹ năng (`ProficiencyService.java:73-79`). Bảng chỉ thêm, không sửa (`updatable=false`).
- Ảnh hưởng tới FR-S19:
  - Kết quả test thử có kỹ năng "Chưa đánh giá" (Nói mặc định) hoặc "Đang chờ chấm", nên không ghi được vào bảng này nếu giữ NOT NULL.
  - Không có "người đánh giá" thật cho phần tự chấm.
  - "Hồ sơ hiện tại = bản mới nhất" (`ProficiencyService.profile`, dòng 86-90) nên kết quả test thử sẽ **ghi đè** kiểm tra chính thức. FR-S19 lại yêu cầu bản chính thức là nguồn chính.

  Hướng xử lý cần plan chọn: (a) thêm type mới (`SELF_TEST`/`PRELIMINARY`), cho kỹ năng nullable, `assessed_by` nullable hoặc dùng id hệ thống, và sửa logic chọn "hiện tại"; hoặc (b) lưu kết quả test thử ở bảng riêng của module mới, learning chỉ đọc qua API hoặc event.
- `StudentAccessGuard.requireWrite` chặn học viên tự ghi (`StudentAccessGuard.java:40-46`). Giáo viên chỉ đọc được khi `isAssigned`; với học viên tiềm năng chưa có giáo viên thì chỉ ADMIN đọc được.
- Xóa khi ẩn danh hóa: `ProfileAnonymizationListener` xóa assessment, goal, path (`learning/internal/ProfileAnonymizationListener.java:28-32`).

### 9.8 Bài tập (FR-020) so với giao bài kiểm tra

- `assignment` gắn bắt buộc với `session_report_id` NOT NULL và `session_id` NOT NULL (`V7__learning_reports.sql:31-43`), tức bài tập chỉ sinh từ phiếu buổi học. `submission` một bài mỗi assignment, chỉ `text_answer`, `score` SMALLINT 0–10 nguyên (`V7:46-59`). Endpoint: list (đã đăng nhập), nộp (STUDENT), chấm (TEACHER) (`AssignmentController.java:83-100`). Event `AssignmentSubmitted`/`AssignmentGraded(score int)` (`LearningEvents.java:15-17`).
- Không tái dùng được cho FR-S25/26: điểm cần làm tròn 0,1, có nhiều câu, gắn phiên bản bài, giao ngoài buổi học. Spec yêu cầu giữ nguyên FR-020 (spec.md:222), nên "Lần giao bài" là thực thể mới. Trang tiến bộ (`learning/internal/progress/ProgressService.java`, FE `features/learning/progress`) là điểm tích hợp hiển thị điểm (FR-S26).

### 9.9 Notification

- Cơ chế: listener `@ApplicationModuleListener` trong `notification/internal/*Listener` (async, sau commit, lưu publication JDBC) gọi `DispatchService.notify(dedupeKey, userId, email, subject, template, model, InApp)` (`DispatchService.java:61-80`). Hàm này render Thymeleaf, ghi `notification_dispatch` (dedupe), tạo thông báo trong hệ thống nếu `InApp != null`, thử gửi ngay, lỗi thì `RetryDispatchJob` thử lại mỗi 60 s.
- Event đang nghe:
  - Identity: `UserInvited`, `PasswordResetRequested` (`IdentityNotificationListener.java:34-66`; link `frontendUrl + "/accept-invite?token="`, dedupe `user:{id}:invite:{tokenId}`).
  - Catalog: `EnrollmentActivated`, `EnrollmentRenewalDue`, `ReassignmentSessionsCancelled` (`CatalogNotificationListener.java:38-110`).
  - Learning: 4 event (`LearningNotificationListener.java:29-109`).
  - Scheduling: 5 event (`SchedulingNotificationListener.java:48-206`).
- Gửi cho giáo vụ: lặp `userDirectory.findAdmins()` (`CatalogNotificationListener.java:130`, `SchedulingNotificationListener.java:122`, `:216`).
- Mẫu cho email xác thực: thêm event public trong identity (ví dụ `EmailVerificationRequested(userId, email, tokenId, rawToken)`), listener trong `IdentityNotificationListener` và template `email/verify-email.html`. Event mang token thô, an toàn nhờ `completion-mode: delete` (`application.yml:40-41`; javadoc `UserInvited.java:5-8`). Lưu ý R2 ở §9.1.
- Module mới phát event (yêu cầu tư vấn mới, ghi danh tự đăng ký, chấm xong bài, có bài được giao) thì notification phải thêm listener tương ứng. Notification phụ thuộc vào module phát event, nên module mới không được phụ thuộc ngược notification để tránh vòng.
- SC-S08 (giáo vụ thấy trong 1 phút): listener là async sau commit, chạy trên `AsyncConfig` (`BE/shared/config/AsyncConfig.java`). Chưa có số đo độ trễ.

### 9.10 Ẩn danh hóa (FR-031, FR-S28)

- Nơi xử lý: `AnonymizationService.anonymize` (`BE/identity/internal/privacy/AnonymizationService.java:53-79`). Hàm ghi đè định danh (`UserAccount.anonymize`, `UserAccount.java:112-120`), xóa guardian consent, thu hồi **mọi** loại token (lặp `AuthToken.Type.values()`, dòng 71-73, nên tự bao cả loại token xác thực mới), rồi phát `StudentAnonymized(studentId, requestId)` (dòng 75).
- Listener hiện có, đều idempotent:

  | Module | Listener | Việc làm |
  |---|---|---|
  | catalog | `catalog/internal/AnonymizationListener.java:31-36` | xóa nội dung hồ sơ, lý do đổi GV, lý do hủy ghi danh |
  | learning | `ProfileAnonymizationListener.java:28-32`, `ReportAnonymizationListener.java:34` | xóa assessment/goal/path; dọn report/bài tập |
  | scheduling | `SystemCancelListener.java:77-78` | hủy buổi tương lai |
  | notification | `NotificationAnonymizationListener.java:28-29` | dọn thông báo/dispatch |

- **Module mới (bài kiểm tra, lượt làm, tư vấn) phải nghe `StudentAnonymized`**. Listener cần xóa hoặc ghi đè câu trả lời tự luận, nhận xét chấm, nội dung yêu cầu tư vấn (số điện thoại, ghi chú), cờ báo lỗi âm thanh; giữ điểm số không định danh (FR-S28). Ghi chú cho catalog (ghi danh tự đăng ký) và billing: hiện chưa có trường văn bản tự do mới. Trước khi ghi dữ liệu mới phải gọi `userDirectory.requireNotAnonymized` (`UserDirectory.java:24-25`), như các service hiện có.
- Câu hỏi riêng: tài khoản chưa xác thực email cũng là dữ liệu cá nhân. Có cần dọn tài khoản treo không? Spec không nói (xem Open questions).

### 9.11 Frontend

- Router: `createBrowserRouter` ở `FE/app/router.tsx:56-139`. Các route public là `/login`, `/accept-invite`, `/forgot-password`, `/reset-password`, `/policy` (dòng 58-62), được khai báo ngoài `RequireRole`. Các trang lazy-load qua `page()` (dòng 52-54).
- **Thêm trang công khai đăng ký**: thêm route cùng cấp các route trên, ví dụ `/register` và `/verify-email` (link email phải khớp `frontendUrl + path` mà listener dựng). Đặt component ở `FE/features/auth/` và dùng `AuthCard`, `PolicyLink` có sẵn. `LoginPage` đã có `Link` sang `/forgot-password` (`FE/features/auth/LoginPage.tsx:77`), có thể thêm link "Đăng ký" cạnh đó.
- Guard: `RequireRole` (`FE/app/RequireRole.tsx:13-30`). Chưa đăng nhập thì về `/login`; `me.consentRequired` thì hiện `ConsentGatePage`; sai vai trò thì về trang chủ của vai trò đó (`HOME_BY_ROLE`, dòng 6-10). Guard **không xét `me.status`**. Để giới hạn học viên tiềm năng (FR-S05) và hiện màn "chờ đồng ý người giám hộ" (FR-S04), guard cần thêm nhánh theo `status`/cờ mới từ `/me`. `Me` đã có `status` (`FE/lib/api/types.ts:19-28`; BE `MeController.java:42-51`).
- Khu `/student` (dòng 105-122) hiện chứa các trang đặt lịch, lộ trình, bài tập… Học viên tiềm năng cần tập route hẹp hơn, hoặc ẩn menu trong `AppLayout`. Backend vẫn phải chặn (constitution V).
- MSW: bật khi `VITE_USE_MOCKS=true` (`FE/main.tsx:18-22`); handler gom ở `FE/mocks/handlers/index.ts`. `auth.ts` mock policy, login, refresh, logout, accept-invite, forgot, reset, me, consents (`FE/mocks/handlers/auth.ts:52-75`). Cần thêm mock cho register, verify, resend và handler cho module mới.
- Lưu ý từ bộ nhớ dự án: màn mới theo style đã duyệt (nền ngà, nhấn đất nung, tiêu đề serif), không dùng icon trang trí hay emoji.

---

## 10. Open questions

1. **Mô hình trạng thái** (§9.1 R1): "Học viên tiềm năng" và "Chờ xác thực email" sẽ là giá trị `UserStatus` mới, hay giữ `ACTIVE` và suy ra từ cột hoặc ghi danh? Lựa chọn quyết định việc sửa `AuthService.login`, `recordLogin`, `refresh`, `ConsentGateFilter`, `UserDirectory.requireActive` và mọi chỗ module khác lọc `status`.
2. **Email xác thực cho người dưới 16 tuổi** (§9.1 R2): `DispatchService` đang chặn mọi email tới người thiếu đồng ý giám hộ. Pháp lý (FR-030) có cho gửi email *xác thực* trước khi có đồng ý không? Nếu không, thứ tự luồng FR-S04 phải đổi. `application.yml:89` ghi mốc tuổi "chờ pháp lý trung tâm xác nhận".
3. **Module sở hữu** bài kiểm tra, lượt làm, yêu cầu tư vấn: module mới (constitution I chỉ liệt kê 6 module, thêm module có cần sửa constitution không?) hay đặt trong `learning`/`catalog`? Không xác định được từ code.
4. **Port lưu trữ tệp**: adapter thật nào cho demo 0 đồng (R2, Supabase, đĩa local)? Phát âm thanh qua presigned URL hay stream qua backend? Tệp có cần giữ riêng tư không? 001 chỉ có thiết kế NFR-SEC-09 (`S001/aidlc/nfr.md:181`), chưa có code.
5. **Rate limit**: chấp nhận đếm theo IP trong bộ nhớ (1 instance) cùng đếm theo email trong DB như đề xuất R-06 của 001 không? Demo chạy sau proxy nào? Chưa thấy cấu hình `forward-headers-strategy`, nên IP lấy được có thể là IP của proxy.
6. **Kết quả test thử vào hồ sơ năng lực** (§9.7): ghi vào `proficiency_assessment` (phải nới NOT NULL, thêm type, sửa logic "bản hiện tại") hay để bảng riêng? `assessed_by` sẽ là gì cho phần tự chấm?
7. **Công nợ khi tự đăng ký**: `Receivable` được tạo ngay khi tạo ghi danh (`EnrollmentCreatedListener`). Ghi danh tự đăng ký chưa xác nhận có nên tính vào công nợ hay báo cáo không?
8. **`GET /packages`** hiện trả gì cho vai trò STUDENT (giá, gói ngừng bán)? Chưa đọc hết mapping trong `PackageController.java:80-89`, cần kiểm khi thiết kế FR-S24.
9. **Hồ sơ đăng ký bị bỏ dở**: có job dọn tài khoản "Chờ xác thực" quá hạn không (dữ liệu cá nhân, constitution V)? Spec chỉ nói không đăng nhập được.
10. **Giáo vụ tạo trùng email người tự đăng ký** (edge case spec.md:129): hiện `EMAIL_TAKEN` 409. Cần endpoint hoặc dữ liệu nào để "mở hồ sơ hiện có"?
11. **Thông báo trong hệ thống cho giáo vụ** khi có tài khoản chờ đồng ý giám hộ, yêu cầu tư vấn, ghi danh tự đăng ký: dùng event mới của từng module và listener trong notification? Đo SC-S08 (≤ 1 phút) bằng cách nào?
