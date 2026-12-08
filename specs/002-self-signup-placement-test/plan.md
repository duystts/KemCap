# Implementation Plan: Tự đăng ký, test thử trình độ và công cụ soạn bài kiểm tra

**Branch**: `feat/002-self-signup-placement-test` | **Date**: 2026-11-19 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-self-signup-placement-test/spec.md`

## Summary

Feature này mở luồng tuyển sinh tự phục vụ cho nền tảng 001, gồm bốn phần:
- Người ngoài tự đăng ký tài khoản học viên, có xác thực email.
- Làm bài test thử trình độ do giáo vụ soạn. Trắc nghiệm chấm tự động ra CEFR theo kỹ năng; tự luận chấm tay.
- Sau test, chọn yêu cầu tư vấn hoặc tự ghi danh vào gói ở trạng thái "Chờ thanh toán".
- Cùng một công cụ soạn đề (trắc nghiệm, tự luận, nhóm nghe, nhóm đọc; có phiên bản) dùng cho giáo viên giao bài trong dạy học.

Hướng kỹ thuật: mở rộng modular monolith hiện có, **không thêm module** (R-03).
- `identity` lo đăng ký và xác thực.
- `catalog` lo tư vấn và tự ghi danh.
- `learning` lo bài kiểm tra, lượt làm và chấm.
- `shared` thêm port `FileStorage` (adapter đĩa local hoặc fake) và `RateLimiter` trong bộ nhớ.

Bổ sung 2026-11-25 (sau góp ý giảng viên): chẩn đoán điểm yếu theo nhãn câu hỏi, không dùng AI (FR-S29–S31); một học viên một giáo viên (FR-S32); phòng học bằng link phòng họp ngoài (FR-012 của 001); deploy lên một VPS. Chi tiết ở mục **Bổ sung 2026-11-25** cuối file. Mọi quyết định nằm ở [research.md](./research.md), bảng ở [data-model.md](./data-model.md), API ở [contracts/](./contracts/).

## Technical Context

**Language/Version**: Java 21, TypeScript ~5.9 (như 001)

**Primary Dependencies**: Spring Boot 4.1.1 + Spring Modulith 2.1.1, Spring Security JWT, Spring Data JPA, Flyway, Thymeleaf mail, ShedLock (có sẵn). Không thêm phụ thuộc backend. Frontend thêm `@dnd-kit/core`, `@dnd-kit/sortable` (R-15).

**Storage**: PostgreSQL 16 (thêm khoảng 14 bảng/cột qua migration `V2026111912xx__*`); tệp âm thanh lưu trên đĩa local qua port `FileStorage` (R-04).

**Testing**: JUnit 5, Testcontainers PostgreSQL, Modulith `verify()`, `AuthorizationMatrixIT` tách thành phương thức theo vùng, thêm actor `PROSPECT` và `GRADER`; k6 `perf/placement-attempt.js`; Vitest + MSW; Playwright smoke cho luồng đăng ký → test → đăng ký gói.

**Target Platform**: một VPS Việt Nam 4 GB RAM chạy `deploy/docker-compose.prod.yml` (Caddy phục vụ FE + API cùng domain, HTTPS); trình duyệt desktop và mobile. Laptop chỉ dùng để dev/demo nội bộ.

**Project Type**: Web application (backend REST + frontend SPA).

**Performance Goals**:
- Nộp bài và chấm trắc nghiệm < 500 ms p95 với bài 60 câu (SC-S04).
- Lưu một câu trả lời < 200 ms p95.
- Phát âm thanh bắt đầu < 2 giây với tệp 20 MB trên mạng nội bộ.

**Constraints**: hosting ≤ ~300.000 đồng/tháng, dịch vụ khác dùng gói free (constitution 1.1.0, nguyên tắc III); một instance (rate limit trong bộ nhớ); không lộ đáp án (SC-S05); đồng hồ làm bài tính theo thời gian server.

**Scale/Scope**: khoảng 15 màn hình FE mới (đăng ký, xác thực, chờ phụ huynh, trang chào học viên tiềm năng, test thử, làm bài, kết quả, ghi danh/tư vấn; thư viện bài, trình soạn, xem trước; chấm bài, giao bài; quản lý yêu cầu tư vấn và cài đặt test đầu vào).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Nguyên tắc | Kiểm tra | Trước research | Sau design |
|---|---|---|---|
| I. Modular Monolith | Không thêm module (constitution liệt kê 6). Bảng mới thuộc đúng module. Không gọi chéo tạo vòng: `prospect` do catalog tính (identity không gọi catalog); kết quả test cho danh sách tư vấn do FE gọi learning (catalog không gọi learning). Giao tiếp liên module qua event. | ✅ | ✅ (contracts/events-and-ports.md) |
| II. Provider-Agnostic | `FileStorage` là port trong `shared`, có adapter `local` và `fake`, chọn qua `app.providers.storage`. Nghiệp vụ không dùng `java.nio.file` trực tiếp. S3/R2 là adapter GĐ2. | ✅ | ✅ |
| III. Free-First & YAGNI (1.1.0) | Một VPS trong trần chi phí; email Brevo free, video qua link phòng họp ngoài. Không broker, không cache phân tán (rate limit trong bộ nhớ, R-05); không CAPTCHA trả phí; không job dọn tài khoản (R-09); không module mới. | ✅ | ✅ |
| IV. Test trọng yếu | Test trước cho logic trọng yếu: chấm điểm và quy đổi CEFR/0–10 (`TestScoring`), đồng hồ và tự nộp, chống lộ đáp án, phân quyền mọi endpoint mới, tự ghi danh (một ghi danh chờ, chặn thanh toán khi chưa có giáo viên, tự hủy), rate limit, xác thực email (token một lần, link cũ mất hiệu lực), ẩn danh hóa dữ liệu mới. Testcontainers. | ✅ | ✅ (quickstart §3) |
| V. Bảo mật & dữ liệu | Phân quyền ở backend; DTO người làm bài không có đáp án; endpoint public luôn trả cùng phản hồi; BCrypt có sẵn; đồng ý chính sách lưu lúc đăng ký; dưới 16 tuổi giữ quy tắc FR-030; ẩn danh hóa mở rộng (FR-S28); migration mới không sửa migration cũ. | ✅ | ✅ |
| Ràng buộc công nghệ | Không đổi stack; `@dnd-kit` hỗ trợ React 19, bản ổn định đang bảo trì. | ✅ | ✅ |

**Kết luận gate**: PASS. Một điểm quy trình cần leader review khi lên PR: thay đổi security (endpoint public mới, trạng thái tài khoản mới) và schema dùng chung (`user_account`, `enrollment`).

## Project Structure

### Documentation (this feature)

```text
specs/002-self-signup-placement-test/
├── spec.md · plan.md · research.md · data-model.md · quickstart.md
├── contracts/rest-api.md · contracts/events-and-ports.md
├── checklists/requirements.md
├── aidlc/ (aidlc-state.md, audit.md, reverse-engineering.md, stories.md, nfr.md, unit-of-work.md, …)
└── tasks.md (/speckit-tasks)
```

### Source Code (repository root)

```text
backend/src/main/java/com/englishplatform/
├── shared/
│   ├── storage/            # FileStorage (port), StoredFile, LocalDiskFileStorage, InMemoryFileStorage, StorageProperties
│   └── ratelimit/          # RateLimiter (cửa sổ trượt trong bộ nhớ), RateLimitProperties
├── identity/
│   ├── EmailVerificationRequested, SignupAttemptOnExistingAccount, GuardianConsentPending, SelfSignupActivated (event)
│   └── internal/           # RegistrationService, EmailVerificationService; sửa AuthService.login, GuardianConsentService,
│                           #   UserAdminService (409 + existingUserId), UserDirectoryImpl.search(source)
├── catalog/
│   ├── CatalogEvents       # + ConsultationRequested, SelfEnrollmentCreated, SelfEnrollmentCancelled
│   └── internal/consultation/ (ConsultationRequest, service, web) · enrollment/ (SelfEnrollmentService, assignTeacher lần đầu)
│       · course/ (cờ openForSelfEnrollment, OfferingController) · AnonymizationListener (mở rộng)
├── learning/
│   ├── LearningEvents      # + TestAssigned, EssayGradingRequested, TestAttemptCompleted
│   └── internal/test/
│       ├── authoring/      # Test, TestVersion, TestGroup, TestQuestion, TestOption, AudioAsset, TestAuthoringService, TestValidator
│       ├── delivery/       # TestAttempt, TestAnswer, AttemptSkill, AttemptPlay, AttemptService, AttemptView (DTO không đáp án)
│       ├── scoring/        # TestScoring (hàm thuần), CefrBands
│       ├── placement/      # PlacementSetting, RetakeOverride, PlacementService
│       ├── assignment/     # TestAssignment, TestAssignmentService
│       ├── grading/        # GradingService
│       ├── jobs/           # AutoSubmitJob (@Scheduled + ShedLock)
│       └── web/            # TestController, TestMediaController, AttemptController, PlacementController, GradingController
├── billing/                # PaymentService: chặn khi ghi danh chưa có giáo viên (qua EnrollmentApi)
└── notification/internal/  # listener cho event mới; DispatchService.notify(... essential); template email mới
backend/src/main/resources/
├── db/migration/V2026111912{10,20,30,40,50}__*.sql  # mỗi unit một dải số (aidlc/unit-of-work.md, research R-18 P-9)
└── templates/email/        # verify-email, signup-attempt-existing, guardian-pending-admin, self-signup-ready, consultation-new,
                            #   self-enrollment-new, self-enrollment-cancelled, test-assigned, essay-grading-requested, test-result-ready

frontend/src/
├── features/auth/          # RegisterPage, VerifyEmailPage, GuardianPendingPage, ResendVerification; LoginPage xử lý 403 mới
├── features/prospect/      # ProspectHome, OfferingsPage, ConsultationForm, SelfEnrollmentCard
├── features/tests/
│   ├── authoring/          # TestLibraryPage, TestEditorPage (dnd-kit, autosave), QuestionEditors, AudioUploader, PreviewPage
│   ├── taking/             # PlacementPage, AttemptPage (đồng hồ theo serverNow, autosave), ResultPage
│   ├── grading/            # GradingQueuePage, GradeAttemptPage
│   ├── assignment/         # AssignTestDialog, MyAssignedTestsPage
│   └── shared/             # QuestionRenderer (xem trước, làm bài, giao bài), WordMarker (đánh dấu từ, 2026-11-25)
├── features/admin/consultations/ · features/admin/placement/  # yêu cầu tư vấn, cài đặt test đầu vào
├── app/router.tsx · RequireRole.tsx (route public mới; menu học viên tiềm năng)
├── lib/api/{auth,catalog,tests}.ts · mocks/handlers/{auth,catalog,tests}.ts
```

**Structure Decision**: giữ monorepo `backend/` + `frontend/` của 001. Code mới nằm trong module có sẵn, theo bảng trên. Frontend thêm feature `tests` và `prospect`.

## Rủi ro & giảm thiểu

| Rủi ro | Giảm thiểu |
|---|---|
| Phạm vi lớn (trình soạn và luồng làm bài là phần nặng nhất) | Chia unit theo DAG. Trình soạn bản đầu dùng form có cấu trúc kèm kéo thả; bỏ soạn văn bản định dạng phong phú (rich text). |
| Lộ đáp án qua API | DTO tách riêng (`AttemptView` không có trường đáp án); IT khẳng định JSON không chứa `correct`/`explanation`/`rubric` khi lượt còn mở và với mọi lượt test đầu vào |
| Sửa `enrollment.teacher_id` nullable làm vỡ chỗ đang giả định có giáo viên | CHECK `status IN ('PENDING_PAYMENT','CANCELLED') OR teacher_id IS NOT NULL`; rà mọi chỗ dùng `teacherId()` (RE §9.5); test `changeTeacher`/`assignTeacher` khi `from = null` |
| Email bị chặn với người dưới 16 tuổi (RE R2) | Cờ `essential` trong `DispatchService` chỉ dùng cho email xác thực; có test |
| Vòng phụ thuộc module | Quyết định ở contracts (prospect ở catalog, kết quả test do FE gọi); `ModularityTests` trong CI |
| Tệp âm thanh trên đĩa laptop mất khi đổi máy | Ghi trong quickstart: thư mục `data/files` nằm cạnh DB, cần sao lưu cùng nhau; adapter S3/R2 ở GĐ2 |

## Complexity Tracking

| Vi phạm | Lý do cần | Phương án đơn giản hơn bị loại vì | Trạng thái |
|---|---|---|---|
| (không có) | | | |

**Ngưỡng kích hoạt**: chạy > 1 instance thì phải chuyển rate limit sang bộ đếm dùng chung, và chuyển `FileStorage` sang adapter dùng chung (S3/R2) trước khi mở rộng.

## Bổ sung 2026-11-25 (sau góp ý giảng viên)

Nguồn: spec.md Session 2026-11-25, `notes/review-thiet-ke-002.md`, constitution 1.1.0. Quyết định chi tiết ở research R-20…R-24.

| Hạng mục | Thiết kế | Module |
|---|---|---|
| Nhãn câu hỏi (FR-S29) | `test_question` thêm `level`, `knowledge`; bảng `test_topic`, `test_question_topic`; `TestValidator` bắt buộc nhãn khi xuất bản bài PLACEMENT/BOTH | `learning/internal/test/authoring`, mới `learning/internal/test/topic` |
| Đánh dấu từ (FR-S30) | `vocab_word` (nạp CEFR-J bằng migration dữ liệu), `attempt_unknown_word`; endpoint thêm/bỏ từ, dùng được khi đang làm và sau khi nộp | `learning/internal/test/vocab`, `delivery` |
| Chẩn đoán (FR-S17, FR-S31) | Hàm thuần `Diagnosis` (mức theo câu, chủ đề yếu, mức từ vựng); kết quả lưu `test_attempt_knowledge`, `test_attempt_topic`, `test_attempt.vocab_level`; ngưỡng qua `app.placement.diagnosis.*` | `learning/internal/test/scoring` |
| 1 HV 1 GV (FR-S32, FR-006) | Bất biến ở `EnrollmentService`: ghi danh mới nhận giáo viên hiện tại; `changeTeacherForStudent` đổi mọi ghi danh chưa hủy trong một giao dịch; khóa theo học viên (`SELECT … FOR UPDATE` trên `student_profile`) chống song song | `catalog/internal/enrollment` |
| Link phòng họp (FR-012) | `teacher_profile.meeting_url`; adapter `ExternalLinkVideoRoomProvider` (chọn `app.providers.video=external-link`); `JoinInfo` thêm `kind` (`EMBEDDED`/`EXTERNAL`) và `url` | `catalog`, `scheduling/internal/video` |
| Deploy | VPS + `deploy/`; bật `server.forward-headers-strategy=framework` sau Caddy (rate limit theo IP thật); Brevo SMTP; sao lưu `data/files` cùng DB | `deploy/`, `application.yml` |

Thứ tự làm (ưu tiên đã duyệt 2026-11-25, hạn báo cáo 10/12): P0 deploy + forward-headers, 1 HV 1 GV + U2 F1, link phòng họp, nhãn câu hỏi rồi U5/U6 có chẩn đoán; P1 U7; P2 U8, Polish, bug, feature 003.
