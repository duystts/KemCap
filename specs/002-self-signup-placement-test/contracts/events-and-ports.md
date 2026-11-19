# Events & Ports — 002

Bổ sung cho `specs/001-personalized-english-tutoring/contracts/events-and-ports.md`. Event là record public ở package gốc của module phát. Listener dùng `@ApplicationModuleListener` (async, sau commit, lưu bền).

## Event mới

| Module phát | Event | Payload | Ai nghe | Việc làm |
|---|---|---|---|---|
| identity | `EmailVerificationRequested` | `userId, email, fullName, tokenId, rawToken` | notification | Gửi email `verify-email` (essential, không bị chặn bởi đồng ý người giám hộ); dedupe `user:{id}:verify:{tokenId}` |
| identity | `SignupAttemptOnExistingAccount` | `userId` | notification | Email báo chủ tài khoản "có người vừa đăng ký bằng email của bạn"; dedupe theo giờ (spec M-5) |
| identity | `GuardianConsentPending` | `userId` | notification | Báo mọi giáo vụ (email + trong hệ thống): có tài khoản tự đăng ký dưới 16 tuổi chờ đồng ý người giám hộ |
| identity | `SelfSignupActivated` | `userId, viaGuardianConsent` | notification | Khi `viaGuardianConsent=true`: email cho người dùng "tài khoản đã sẵn sàng" |
| catalog | `ConsultationRequested` | `requestId, studentId` | notification | Báo mọi giáo vụ |
| catalog | `SelfEnrollmentCreated` | `enrollmentId, studentId, packageId` | notification | Báo mọi giáo vụ; học viên nhận thông báo trong hệ thống kèm hướng dẫn thanh toán |
| catalog | `SelfEnrollmentCancelled` | `enrollmentId, studentId` | notification | Báo mọi giáo vụ |
| learning | `TestAssigned` | `assignmentId, studentId, testTitle, dueAt` | notification | Báo học viên |
| learning | `EssayGradingRequested` | `attemptId, graderId` | notification | Báo giáo viên được giao chấm |
| learning | `TestAttemptCompleted` | `attemptId, studentId, source, hadEssay` | notification | Khi `hadEssay=true`: báo người làm "kết quả đã hoàn tất" (FR-S18) |

Event có sẵn mà listener phải chịu được giá trị mới:
- `catalog.CatalogEvents.TeacherReassigned`: `fromTeacherId` có thể null (lần phân công đầu cho ghi danh tự đăng ký). Kiểm tra các listener ở scheduling và notification.
- `catalog.CatalogEvents.EnrollmentCreated`: `teacherId` có thể null. Billing không dùng trường này. Kiểm tra mọi listener khác.
- `identity.StudentAnonymized`: thêm listener trong learning (bài làm) và catalog (yêu cầu tư vấn).

## API liên module mới (public, ở package gốc)

| Module | Type | Dùng bởi | Mục đích |
|---|---|---|---|
| catalog | (không thêm API liên module) | — | Catalog đã phụ thuộc identity (`UserDirectory`), nên identity không được gọi catalog (sẽ tạo vòng). **Quyết định**: `prospect` do catalog tính và trả qua `GET /me/student-status` (R-01). |
| learning | `PlacementResultApi.latest(studentId)` | catalog (danh sách yêu cầu tư vấn) | Lấy CEFR sơ bộ theo kỹ năng. Learning hiện phụ thuộc catalog (`EnrollmentApi.isAssigned`), nên catalog → learning sẽ tạo vòng. **Quyết định**: không gọi chéo; FE gọi `GET /students/{id}/proficiency` (đã có quyền A) để hiện kết quả cạnh yêu cầu tư vấn. Contract `GET /consultation-requests` bỏ trường kết quả. |
| identity | `UserDirectory.search(role, status, source, q)` | catalog | Bộ lọc nguồn (FR-S06) |

## Port mới

| Port | Module | Adapter | Chọn bằng |
|---|---|---|---|
| `FileStorage` | shared | `LocalDiskFileStorage` (mặc định), `InMemoryFileStorage` (fake, profile test) | `app.providers.storage = local \| fake` |

Nghiệp vụ không import API hệ thống tệp hay SDK lưu trữ; chỉ adapter làm việc đó (constitution II).
