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
| catalog | `SelfEnrollmentCreated` | `enrollmentId, studentId, packageId, packageName, teacherId` (U7 thêm `packageName` để hiện cho người nhận, `teacherId` null khi chưa có giáo viên) | notification | Báo mọi giáo vụ (kèm nhắc phân công khi `teacherId` null); học viên nhận email + thông báo trong hệ thống kèm hướng dẫn thanh toán |
| catalog | `SelfEnrollmentCancelled` | `enrollmentId, studentId, packageName` | notification | Báo mọi giáo vụ |
| learning | `TestAssigned` | `assignmentId, studentId, testTitle, dueAt` (null khi không có hạn) | notification | Báo học viên: email `test-assigned` + trong hệ thống `TEST_ASSIGNED`, link `/student/tests`, hạn làm theo múi giờ học viên; `dedupe_key = assignment:{assignmentId}` |
| learning | `EssayGradingRequested` | `attemptId, graderId` | notification | Báo giáo viên được giao chấm |
| learning | `TestAttemptCompleted` | `attemptId, studentId, source, hadEssay` | notification | Khi `hadEssay=true`: báo người làm "kết quả đã hoàn tất" (FR-S18) |
| learning | `TestAttemptResultUpdated` | `attemptId, studentId, source, updatedAt` | notification | Chấm lại lượt đã `COMPLETED` làm đổi điểm câu tự luận hoặc điểm thang 0–10 (không phát khi điểm không đổi). Báo người làm "kết quả đã được cập nhật" (email `test-result-updated` + trong hệ thống `TEST_RESULT_UPDATED`); khóa chống trùng `attempt:{id}:updated:{updatedAt epoch ms}` để không gộp với thông báo hoàn tất; bỏ qua học viên đã ẩn danh (T255, Clarification 2026-11-29) |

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

## Bổ sung 2026-11-25

- `TeacherReassigned` được phát **một lần cho mỗi ghi danh chưa hủy** khi đổi giáo viên theo học viên (R-22). *Sửa bởi T243 bên dưới.*
- API liên module mới: `catalog.TeacherDirectory.meetingUrl(teacherId)` (public, package gốc `catalog`) cho `scheduling` (adapter `external-link`). Hướng `scheduling → catalog` đã có sẵn (`EnrollmentApi`), không tạo vòng.
- Port `VideoRoomProvider` (scheduling): thêm adapter `ExternalLinkVideoRoomProvider`, chọn bằng `app.providers.video = livekit | fake | external-link`; `JoinInfo` thêm `kind`, `url`.

## Bổ sung T243 — gộp thông báo đổi giáo viên (2026-11-25)

Quyết định 2026-10-21: một lần đổi giáo viên chỉ tạo **một** thông báo (email + trong hệ thống) cho mỗi người nhận.

| Module phát | Event | Payload | Ai nghe | Việc làm |
|---|---|---|---|---|
| catalog | `TeacherReassigned` (sửa) | thêm `changeId` (cuối record) | — (không module nào nghe) | Sự kiện mức ghi danh, giữ để đối chiếu với lịch sử |
| catalog | `StudentTeacherChanged` (mới) | `changeId, studentId, fromTeacherId (null khi phân công lần đầu), toTeacherId, enrollments[]` với `ReassignedEnrollment(enrollmentId, packageName, reassignmentId)` | scheduling | Phát **một lần** mỗi lần `changeTeacherForStudent`. Scheduling hủy hệ thống mọi buổi `BOOKED` tương lai của các ghi danh đó không dạy bởi giáo viên mới, trong một giao dịch, rồi phát một `ReassignmentSessionsCancelled` |
| scheduling | `ReassignmentSessionsCancelled` (sửa) | `changeId, studentId, fromTeacherId, toTeacherId, enrollments[], cancelledStartsAt[]` | notification | Một thông báo cho học viên, giáo viên cũ (bỏ qua nếu null), giáo viên mới; liệt kê gói và buổi đã hủy; `dedupe_key = student:{studentId}:teacher-change:{changeId}:{userId}` |

- `SessionCancelled(cause = TEACHER_REASSIGNED)` vẫn không gửi email hủy từng buổi (giữ như 001).
- Chiều phụ thuộc không đổi: scheduling → catalog, notification → catalog/scheduling. Scheduling chuyển listener từ `TeacherReassigned` sang `StudentTeacherChanged` (một listener duy nhất, tránh hai giao dịch song song cùng hủy một buổi).
- Đồng ý người giám hộ và địa chỉ đã ẩn danh hóa vẫn do `DispatchService` chặn như cũ.

## Bổ sung 003 — bản nháp lộ trình theo luật (2026-11-30)

Chi tiết ở `specs/003-rule-based-learning-path/data-model.md` (mục Event mới) và `research.md` R-08.

| Module phát | Event | Payload | Ai nghe | Việc làm |
|---|---|---|---|---|
| learning | `PathDraftReady` | `pathId, studentId, teacherId (null khi chưa có giáo viên), attemptId, replaced` | notification | Báo giáo viên phụ trách (nếu có) và mọi giáo vụ có bản nháp lộ trình; không báo học viên |
| learning | `LearningPathApproved` | `pathId, studentId` | notification | Báo học viên lộ trình đã sẵn sàng |

- Learning tự nghe `TestAttemptCompleted` có `source = PLACEMENT` để sinh bản nháp; không nghe `TestAttemptResultUpdated`.
