# Build & Test Report — U2 — 002-self-signup-placement-test

- **Ngày (UTC)**: 2026-11-20 (Maven lần 2 chạy 01:14:18–01:21:20 UTC = 08:14–08:21 +07:00; vitest bắt đầu 08:11:15 +07:00)
- **Unit**: U2 (Tự đăng ký & xác thực email — BE + FE) — nhánh `feat/002-self-signup-placement-test`, HEAD `a45f76b` (merge U2 `0f28054`, commit `51edfb7`)
- **Tasks trong phạm vi**: T031–T065 — hoàn thành: 35/35 (đều đánh `[x]` trong tasks.md, dòng 141–181)

## 1. Build

| Thành phần | Lệnh | Kết quả | Ghi chú |
|------------|------|---------|---------|
| Backend (format + build + test) — lần 1 | `export JAVA_HOME="/c/Program Files/Java/jdk-21.0.12"; export PATH="$PATH:/c/Users/duyph/AppData/Local/Programs/DockerDesktop/resources/bin"; cd backend && ./mvnw -B spotless:check verify` | FAIL — `BUILD FAILURE`, exit 1, 49.4 s | Docker Desktop chưa chạy (`docker info`: "failed to connect to the docker API at npipe:////./pipe/dockerDesktopLinuxEngine"). Surefire 294 test: 292 pass, 2 error ở `billing.BillingFlowTest` ("Could not find a valid Docker environment"); failsafe không chạy. Thay bằng lần 2. |
| Backend (format + build + test) — lần 2 | như trên, thêm `export TESTCONTAINERS_REUSE_ENABLE=false` | PASS — `BUILD SUCCESS`, exit 0, 06:56 min | Docker Server 29.8.2. Spotless: "keeping 334 files clean - 0 needs changes to be clean" (334 bỏ qua nhờ cache). |
| Frontend build | `cd frontend && npm run build` | PASS — exit 0, built in 3.09s | Cảnh báo chunk > 500 kB (`ClassroomPage` 648.96 kB) có từ 001. |
| Frontend lint | `cd frontend && npm run lint` (`oxlint src`) | PASS — exit 0, 0 error, 17 warning | Có 2 warning ở tệp U2 chạm tới: `src/app/RequireRole.tsx:8` và `src/features/auth/AuthCard.tsx:32` (`react(only-export-components)`); các warning còn lại ở tệp có từ trước. |

## 2. Test

| Bộ test | Lệnh | Pass / Fail / Skip | Ghi chú |
|---------|------|--------------------|---------|
| BE unit test (surefire) | trong `./mvnw -B spotless:check verify` (lần 2) | 294 / 0 / 0 | Errors: 0. Gồm `BillingFlowTest` (2, cần Docker dù tên `*Test`). |
| BE integration test (failsafe, Testcontainers PostgreSQL) | như trên | 255 / 0 / 0 | Errors: 0 |
| FE vitest (toàn bộ) | `cd frontend && npm run test -- --run` | 214 / 0 / 0 (34 tệp) | exit 0, 55.18s |
| FE vitest 4 tệp U2 (verbose, để lấy số theo tệp) | `npx vitest run --reporter=verbose src/app/RequireRole.test.tsx src/features/auth/LoginPage.test.tsx src/features/auth/RegisterPage.test.tsx src/features/auth/VerifyEmailPage.test.tsx` | 20 / 0 / 0 (4 tệp) | exit 0, 8.38s |
| Backend chạy local + luồng quickstart (đăng ký → email → xác thực) trên app thật | — | NOT RUN | Không thuộc lệnh được giao; luồng được phủ bằng các IT ở dưới. |

Test mới/sửa của U2 (số test quan sát trong log Maven lần 2 và vitest):

| Test | Loại | Kết quả |
|------|------|---------|
| `identity.RegistrationIT` | IT | 10 pass |
| `identity.EmailVerificationIT` | IT | 8 pass |
| `identity.GuardianConsentIT` | IT | 10 pass |
| `identity.AuthFlowIT` (mở rộng) | IT | 28 pass |
| `identity.LogPrivacyIT` | IT | 2 pass |
| `identity.SelfSignupSecurityIT` | IT | 3 pass |
| `identity.UserSourceFilterIT` | IT | 3 pass |
| `catalog.StudentStatusIT` | IT | 5 pass |
| `security.AuthorizationMatrixIT` (có `rowsIdentity002`) | IT | 7 pass |
| `identity.internal.AuthServiceLoginRateLimitTest` | unit | 1 pass |
| `notification.internal.IdentityNotificationListenerTest` | unit | 6 pass |
| `notification.internal.EssentialFlagUsageTest` | unit | 1 pass |
| `ModularityTests` | unit | 2 pass |
| FE `src/app/RequireRole.test.tsx` | vitest | 7 pass |
| FE `src/features/auth/LoginPage.test.tsx` | vitest | 4 pass |
| FE `src/features/auth/RegisterPage.test.tsx` | vitest | 5 pass |
| FE `src/features/auth/VerifyEmailPage.test.tsx` | vitest | 4 pass |

Checkpoint U2 (tasks.md): các IT đăng ký/xác thực/đồng ý người giám hộ/đăng nhập/bảo mật/matrix và test FE — tất cả xanh.

## 3. Review độc lập (theo constitution)

Chi tiết: [review-U2.md](review-U2.md) (aidlc-reviewer, đọc mã commit 51edfb7). 12 phát hiện F1–F12; reviewer đề xuất PASS_WITH_NOTES. Orchestrator đã đọc lại `UserAdminService.java:114-165` và xác nhận F1: tài khoản SELF có `passwordHash` từ lúc đăng ký nên INACTIVE → ACTIVE bỏ qua `AWAITING_GUARDIAN_CONSENT` và `PENDING_EMAIL_VERIFICATION` — trái FR-030 / data-model.md:24 (đồng ý người giám hộ), nên nâng F1 lên **BLOCKING**.

## 4. Phát hiện

| # | Mức độ | Mô tả | File | Đề xuất |
|---|--------|-------|------|---------|
| 1 | Thấp | `BillingFlowTest` là test Spring Boot + Testcontainers nhưng đặt tên `*Test` nên chạy ở surefire; khi không có Docker (lần chạy 1) nó làm fail pha unit và chặn cả failsafe. Có từ 001 (commit `bfc9743`). | `backend/src/test/java/com/englishplatform/billing/BillingFlowTest.java` | Đổi tên thành `BillingFlowIT` (hoặc gắn tag) để pha unit chạy được không cần Docker. |
| 2 | Thông tin | Cảnh báo chunk > 500 kB khi build FE (có từ 001); 17 warning oxlint, 0 error (2 ở tệp U2 chạm: `RequireRole.tsx:8`, `AuthCard.tsx:32`). | `ClassroomPage` bundle; như cột trái | Không chặn U2 |
| 3 | Thông tin | Không chạy BE local để thử luồng đăng ký thủ công. | — | Tùy chọn trước demo. |

## 5. Verdict

**FAIL** (chờ sửa F1 của review) — build & test: **PASS_WITH_NOTES** — BE `spotless:check verify` xanh khi có Docker (294 surefire + 255 failsafe, 0 fail/skip), mọi IT và unit test mới của U2 pass, FE build/lint/214 test (gồm 20 test U2) xanh; ghi chú: `BillingFlowTest` cần Docker ở pha unit, BE local NOT RUN.

## Review độc lập

Xem mục 3 và [review-U2.md](review-U2.md).
