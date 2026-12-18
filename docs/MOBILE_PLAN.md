# Kế hoạch Phát triển KemCap Mobile (Flutter) — Nhóm 4 người (3 tuần)

Tài liệu phân công, kiến trúc, lộ trình và tiêu chuẩn nghiệm thu cho ứng dụng **KemCap Mobile (`mobile/`)**, kết nối trực tiếp Backend Spring Boot (`/api/v1`).

---

## 1. Tổng quan, Hiện trạng & Phạm vi đã chốt

### 1.1 Hiện trạng codebase `mobile/` (tại commit `4993d6f` / `72bb8e4`)
- **Nền tảng kỹ thuật**: Flutter `3.50.1` · Dart `3.14.0` · `flutter_riverpod ^3.5.0` · `go_router ^18.2.0` · `dio ^5.11.1` · `flutter_secure_storage ^11.2.0` · `intl ^0.20.3` · `material_ui ^1.1.0`.
- **Đã có**: Màn hình đăng nhập (`POST /auth/login`), lưu phiên qua `FlutterSecureStorage`, tự bóc `refresh_token` từ `Set-Cookie`, chặn vai trò `ADMIN`, và 2 khung placeholder 5 tab cho Học viên (`student_shell.dart`) và Giáo viên (`teacher_shell.dart`).
- **Trạng thái kiểm tra ban đầu**: `flutter analyze` → `No issues found!`; `flutter test` → `1/1` pass (`mobile/test/widget_test.dart`).
- **Chưa có**: Toàn bộ màn hình nghiệp vụ, Consent Gate, lớp xử lý lỗi chuẩn RFC 9457, unit/widget test nghiệp vụ và cấu hình CI cho `mobile/`.

### 1.2 Phạm vi đã chốt
- **Trong phạm vi (In-Scope — 3 tuần)**:
  1. **Phase 0**: Vá dứt điểm 7 hạng mục nền tảng trong `mobile/` và CI (gồm đồng bộ Design System Terracotta `#B4532F`, chuẩn hóa `Role` + `PROSPECT`, `ApiError` & `StatusBadge` 1-1 với Web FE) trước khi 4 người tách nhánh làm tính năng.
  2. **Lõi Spec 001 (Học viên & Giáo viên)**: Trang chủ, đặt/hủy/đổi lịch, chốt kết quả buổi dạy, lịch rảnh & ngày nghỉ ngoại lệ, lộ trình học, phiếu đánh giá sau buổi học, nộp/chấm bài tập, đánh giá sao, thông báo trong app, hồ sơ cá nhân & lịch sử thanh toán.
  3. **Xử lý trạng thái `PROSPECT` / chưa có gói học**: Giữ 3 role chuẩn `ADMIN | TEACHER | STUDENT` (không tách `PROSPECT` làm role riêng), dùng `GET /me/student-status` (`{ prospect: true }`) để khóa/ẩn tab học chính thức và hiện màn hướng dẫn thân thiện giống `RequireRole.tsx` trên Web.
  4. **Phòng học trực tuyến — Phương án A (`POST /sessions/{id}/join`)**: Kiểm tra cửa sổ mở phòng (`[-10 phút, +15 phút]`), port luồng `CRS-002` từ `ClassroomPage.tsx` (khi `403 ROOM_NOT_OPEN` và buổi `BOOKED` chưa bắt đầu → hiện `WaitingRoom` đếm ngược thay vì báo lỗi thô), hỗ trợ đủ cả `JoinKind.EXTERNAL` (`url_launcher` / Chrome Custom Tabs) lẫn `JoinKind.EMBEDDED` (màn Pre-join hiển thị trạng thái điểm danh `studentJoinedAt`/`teacherJoinedAt` và liên kết mở phòng web/LiveKit).
- **Ngoài phạm vi đợt này (Out-of-Scope)**:
  - Vai trò `ADMIN` (giáo vụ tiếp tục dùng Web; app đã chặn tại `auth_repository.dart`).
  - Tự đăng ký (`/auth/register`), làm/chấm bài kiểm tra có audio (`002-self-signup-placement-test`).
  - Duyệt lộ trình nháp `path-drafts` (`003-rule-based-learning-path`).
  - Push Notification qua FCM/APNs (chỉ dùng In-app Notification theo API sẵn có).
  - Tích hợp SDK `livekit_client` native (để sang giai đoạn sau khi lõi 001 ổn định).

---

## 2. 7 hạng mục nền tảng bắt buộc xử lý ở Phase 0

Trước khi các thành viên khác tách nhánh làm tính năng, **Phase 0** phải vá triệt để 7 vấn đề đã phát hiện trong code khởi tạo và đồng bộ với Web FE:

| # | File liên quan | Vấn đề hiện tại | Cách xử lý chuẩn |
|---|---|---|---|
| 1 | `mobile/lib/core/network/api_client.dart` | `_AuthInterceptor` dùng `bool _isRefreshing`, không có hàng đợi; khi màn hình gọi 2–3 API song song lúc token hết hạn, các request sau bị bỏ qua và văng `401`. | Dùng `Completer<String?>` gom mọi request gặp `401 TOKEN_EXPIRED` / `UNAUTHENTICATED` chờ cùng 1 lần gọi `POST /auth/refresh` (giống `refreshSession` trong `frontend/src/lib/api/client.ts`). |
| 2 | `mobile/lib/core/network/api_client.dart` | Khối `catch (_)` nuốt mọi lỗi (rớt mạng tạm thời cũng bị `storage.clear()`), và khi xóa storage xong không báo `authProvider` nên UI vẫn kẹt trong Shell. | Phân biệt lỗi mạng (`connectionError`/`timeout` → giữ phiên) vs lỗi xác thực (`401`/`403` từ `/auth/refresh` → `storage.clear()` + phát sự kiện đẩy `authProvider` về `/login`). |
| 3 | `mobile/lib/core/router/app_router.dart` | Đặt `ref.watch(authProvider)` trực tiếp trong `Provider<GoRouter>` làm hủy và tạo lại toàn bộ `GoRouter` mỗi lần `AuthState` đổi (kể cả khi bật `isLoading`), gây mất stack điều hướng. Đồng thời cần lazy-load tab để tránh bắn 8–10 API cùng lúc khi vừa mở app. | Dùng `refreshListenable` lắng nghe thay đổi trạng thái đăng nhập/consent; chuyển `StudentShell` và `TeacherShell` sang `StatefulShellRoute.indexedStack` kết hợp tải dữ liệu theo tab đang mở. |
| 4 | `mobile/lib/features/auth/data/auth_repository.dart` | `restoreSession()` chỉ đọc cache local, không gọi `GET /api/v1/me` nên không biết `consentRequired`, `currentPolicyVersion`, `timezone`, hay tài khoản bị khóa (`ACCOUNT_DEACTIVATED`). | `restoreSession()` và `login()` gọi `GET /me`; bổ sung màn `PolicyConsentScreen` (`/consent` → `POST /me/consents`) chặn mọi route nếu `consentRequired == true` hoặc gặp `403 CONSENT_REQUIRED`. |
| 5 | `mobile/android/app/src/main/AndroidManifest.xml` & `src/debug/AndroidManifest.xml` | Bản `main` chưa khai báo `<uses-permission android:name="android.permission.INTERNET"/>` (build release sẽ mất mạng); bản `debug` chưa bật `usesCleartextTraffic="true"` cho HTTP local (`10.0.2.2` / IP LAN); `android:label` đang là `kemcap_mobile`. | Thêm quyền `INTERNET` + đổi `android:label="KemCap"` ở `main/AndroidManifest.xml`; bật `android:usesCleartextTraffic="true"` ở `debug/AndroidManifest.xml`. |
| 6 | `.github/workflows/ci.yml` | Mới có job `backend`, `frontend`, `secrets`; chưa có kiểm tra tự động cho `mobile/`. | Bổ sung job `mobile` chạy `flutter pub get`, `flutter analyze`, `flutter test` trên mỗi PR và push `main`. |
| 7 | `mobile/lib/core/theme/app_theme.dart`, `user_summary.dart`, `core/network/api_error.dart`, `core/widgets/status_badge.dart` | Màu seed đang là `#1E56A0` (lệch tông Terracotta `#B4532F` của Web FE); `user_summary.dart` tách `UserRole.prospect` khác `Role` của Web; chưa có bộ mã lỗi `ERROR_MESSAGES` và nhãn `StatusBadge` chuẩn tiếng Việt. | Đồng bộ bảng màu `frontend/src/index.css` (`#B4532F` / `#D97757`), bỏ `UserRole.prospect` (dùng `GET /me/student-status` giống `RequireRole.tsx`), port 1-1 `useApiErrorToast.ts` (50+ mã lỗi) và `StatusBadge.tsx` (`EXHAUSTED`). |

### 2.1 Nguyên tắc đồng bộ 1-1 với Template Web FE & Graphify

Trước khi code bất kỳ DTO hay màn hình nào, cả 4 thành viên **bắt buộc** đối chiếu 3 nguồn gốc trong repo để không lệch contract hoặc hành vi với bản Web:
1. `graphify-out/GRAPH_REPORT.md` — bản đồ 6.938 nodes / 275 communities liên kết toàn bộ Backend & Web FE.
2. `frontend/src/lib/api/schema.d.ts` + 9 file API client chuẩn trong `frontend/src/lib/api/` (`client.ts`, `auth.ts`, `catalog.ts`, `scheduling.ts`, `learning.ts`, `billing.ts`, `notifications.ts`, `tests.ts`, `users.ts`).
3. `frontend/docs/feature-resources.md` — tài liệu tra cứu 1.533 dòng kèm danh sách bẫy payload thực tế.

**Bảng màu Design System đồng bộ từ `frontend/src/index.css` sang `app_theme.dart`:**
- **Light Theme**: Primary `#B4532F`, OnPrimary `#FFFFFF`, Scaffold `#FAF9F5` (`slate-50`), Card/Surface `#FFFFFF`, Muted `#F0EEE6` (`slate-100`), Border `#E3E0D5` (`slate-200`), Destructive `#B53333`, Success `#5A6B44` (`emerald-600`), Info `#416B96` (`blue-600`), Interrupted/Ochre `#C79A3A` (nền `#F9EEDA`).
- **Dark Theme**: Primary `#D97757`, OnPrimary `#1C1B19`, Scaffold `#1C1B19`, Card/Surface `#262624`, Muted `#141413`, Border `#3A3936`, Destructive `#D6776C`.

**Cơ chế `Role` & `PROSPECT` đồng bộ với `frontend/src/app/RequireRole.tsx` & `AppLayout.tsx`:**
- Backend & Web chỉ có đúng 3 giá trị `Role`: `ADMIN | TEACHER | STUDENT`.
- Học viên tiềm năng vẫn mang `role == STUDENT`, được xác định bằng `GET /me/student-status` (`{ prospect: true }`). Khi `prospect == true`, Mobile ẩn/khóa các tab học chính thức (đặt lịch, lộ trình) và chỉ hiển thị hướng dẫn/gói học/thông báo/hồ sơ khớp `PROSPECT_ALLOWED` của Web.

**Bảng ánh xạ Template FE -> Mobile cho 4 thành viên (Reference Map):**

| Thành viên | File Template Web FE tham khảo | Phần cần port / đối chiếu sang Mobile |
|---|---|---|
| **Phạm Anh Duy** *(Slot A)* | `frontend/src/lib/api/client.ts`<br/>`frontend/src/components/useApiErrorToast.ts`<br/>`frontend/src/components/StatusBadge.tsx`<br/>`frontend/src/index.css`<br/>`frontend/src/app/RequireRole.tsx`, `ConsentGatePage.tsx`<br/>`frontend/src/features/classroom/ClassroomPage.tsx`, `WaitingRoom.tsx`, `countdown.ts` | Port `ApiError` (có thêm `details` & đọc `Retry-After` cho `429`), single-flight refresh (`TOKEN_EXPIRED` + `UNAUTHENTICATED`), 50+ mã `ERROR_MESSAGES`, bảng nhãn & màu `StatusBadge`, theme `#B4532F`, Consent Gate + `student-status` guard, và màn `WaitingRoom` đếm ngược (`CRS-002`) khi gặp `403 ROOM_NOT_OPEN`. |
| **Nguyễn Văn Nhật** *(Slot B)* | `frontend/src/lib/api/scheduling.ts`, `catalog.ts`<br/>`frontend/src/features/learning/feedback/StudentHomePage.tsx`, `canRate.ts`<br/>`frontend/src/features/scheduling/BookSessionPage.tsx`, `SlotPicker.tsx`, `slotDays.ts`, `SessionDetailPage.tsx`, `SessionOutcomeDialog.tsx` | Đối chiếu DTO `SessionItem`, `Slot`, `slotMinutes()`, `CancelPreview`, `JoinInfo`, `EnrollmentDetail`; port cấu trúc `StudentHomePage` (3 buổi sắp tới, tổng buổi còn lại gói `ACTIVE`, danh sách mời đánh giá sao trong 7 ngày), luồng đặt/hủy/đổi lịch và chốt kết quả buổi. |
| **Ngô Mạnh Hùng** *(Slot C)* | `frontend/src/lib/api/learning.ts`<br/>`frontend/src/features/learning/path/StudentLearningPathPage.tsx`<br/>`frontend/src/features/learning/progress/ProgressPage.tsx`<br/>`frontend/src/features/learning/assignments/AssignmentsPage.tsx`<br/>`frontend/src/features/learning/report/PendingReportsList.tsx`<br/>`frontend/src/features/catalog/profiles/StudentsListPage.tsx`, `StudentProfilePage.tsx` | Đối chiếu `LearningPathDto` (**`404` -> trả `null`**, không báo lỗi toast), `ProgressDto`, `ProficiencyDto`, `SessionReport`, `Assignment`; bố cục chi tiết lộ trình/tiến độ/bài tập và khu vực **Phiếu đánh giá chờ nộp (`PendingReportsList`)** + chấm bài bước `0.5` cho Giáo viên. |
| **Nguyễn Tiến Đức** *(Slot D & QA)* | `frontend/src/lib/api/notifications.ts`<br/>`frontend/src/lib/api/billing.ts`<br/>`frontend/src/lib/api/catalog.ts`<br/>`frontend/src/lib/phone.ts`<br/>`frontend/src/features/scheduling/AvailabilityEditor.tsx`<br/>`frontend/src/features/notifications/NotificationBell.tsx` | Map `GET /notifications` theo **`NotificationPageResponse`** (`{ items, totalElements, totalPages, page, size, unreadCount }`); map `GET /enrollments/{id}/payments` theo **`StatementDto`** (`{ amountDueVnd, amountPaidVnd, debtVnd, payments[] }`) + `PAYMENT_METHOD_LABEL`; port `normalizePhone()` + `PHONE_ERROR`; hỗ trợ `TeacherProfile` (`certificates`, `meetingUrl`, `PUT /teachers/{id}/meeting-url`) và `409 EXCEPTION_OVERLAPS_SESSIONS`. |

---

## 3. Kiến trúc mục tiêu & Ranh giới thư mục chống Merge Conflict

### 3.1 Nguyên tắc Domain-Based (không tạo God Repository)
Học viên và Giáo viên dùng chung nhiều API (`GET /sessions`, `POST /sessions/{id}/cancel`, `POST /sessions/{id}/join`, `GET /assignments`, `GET /students/{id}/learning-path`, `GET /notifications`). Do đó **không** dồn mọi API vào `student_repository.dart` hay `teacher_repository.dart`:
- Tầng `models/`, `data/`, `providers/` chia theo **domain khớp backend** (`auth`, `scheduling`, `learning`, `notifications`, `profile`, `classroom`).
- Tầng `presentation/` tách theo vai trò (`student/presentation/`, `teacher/presentation/`) và màn dùng chung (`notifications/`, `profile/`, `classroom/`).

```mermaid
flowchart TD
    subgraph UI["Presentation Layer"]
        AuthUI["auth/presentation<br/>(Duy)"]
        StuSchedUI["student: Home & Schedule<br/>(Nhật)"]
        TchSchedUI["teacher: Schedule & Outcome<br/>(Nhật)"]
        StuLearnUI["student: Learning & Assignments<br/>(Mạnh Hùng)"]
        TchLearnUI["teacher: Students, Reports & Grading<br/>(Mạnh Hùng)"]
        TchAvailUI["teacher: Availability<br/>(Đức)"]
        SharedUI["notifications & profile<br/>(Đức)"]
        ClassUI["classroom Pre-join<br/>(Duy)"]
    end

    subgraph Domain["Domain Repositories & Providers"]
        SchedRepo["scheduling/<br/>(Nhật + availability_repo của Đức)"]
        LearnRepo["learning/<br/>(Mạnh Hùng)"]
        NotiRepo["notifications/ & profile/<br/>(Đức)"]
        AuthRepo["auth/ & classroom/<br/>(Duy)"]
    end

    Core["core/ (Dio Queued Refresh, ApiError RFC 9457,<br/>DateTimeUtils, AppRouter, AsyncValueView) — Duy"]

    AuthUI --> AuthRepo
    ClassUI --> AuthRepo
    StuSchedUI --> SchedRepo
    TchSchedUI --> SchedRepo
    StuLearnUI --> LearnRepo
    TchLearnUI --> LearnRepo
    TchAvailUI --> SchedRepo
    SharedUI --> NotiRepo

    AuthRepo --> Core
    SchedRepo --> Core
    LearnRepo --> Core
    NotiRepo --> Core
```

### 3.2 Quy ước sở hữu thư mục & file dùng chung

| Đường dẫn | Chủ sở hữu chính | Quy tắc tránh xung đột Git |
|---|---|---|
| `mobile/lib/core/**`, `mobile/lib/features/auth/**`, `mobile/lib/features/classroom/**`, `mobile/android/**`, `.github/workflows/ci.yml` | **Phạm Anh Duy** | Chốt xong ở Phase 0; mọi chỉnh sửa `core/` sau Phase 0 phải báo cả nhóm. |
| `mobile/lib/features/scheduling/**` *(trừ `availability_repository.dart`)*, `student_home_tab.dart`, `student_schedule_tab.dart`, `teacher_schedule_tab.dart` | **Nguyễn Văn Nhật** | Tách file riêng theo tab/sheet, không sửa chung file của Hùng hoặc Đức. |
| `mobile/lib/features/learning/**`, `student_learning_tab.dart`, `teacher_students_tab.dart` | **Ngô Mạnh Hùng** | Sở hữu trọn vẹn domain `learning` và luồng phiếu đánh giá / chấm bài. |
| `mobile/lib/features/scheduling/data/availability_repository.dart`, `teacher_availability_tab.dart`, `mobile/lib/features/notifications/**`, `mobile/lib/features/profile/**`, `mobile/test/integration/**` | **Nguyễn Tiến Đức** | Tách `availability_repository.dart` riêng để không đụng `scheduling_repository.dart` của Nhật. |
| `app_router.dart`, `student_shell.dart`, `teacher_shell.dart`, `pubspec.yaml` | **File dùng chung (Duy giữ cổng merge)** | 3 thành viên còn lại export Widget tab của mình; Duy thực hiện lắp vào Shell/Router ở mốc Integration Checkpoint. |

---

## 4. Phân công chi tiết cho 4 thành viên

### 4.1 Thành viên 1 — Phạm Anh Duy (`2380600371`) — Leader / Slot A
**Trọng tâm**: Củng cố nền móng `core/`, Auth & Consent Gate, Classroom (`join`), cấu hình Android/CI và review/merge PR toàn nhóm.

- **Nhánh Git**: `feat/mobile-core-hardening`, `feat/mobile-classroom`, `chore/mobile-ci`.
- **Phạm vi file**:
  - `mobile/lib/core/network/api_client.dart`: Queued refresh token (`Completer<String?>`), phân biệt lỗi mạng vs thu hồi phiên, callback báo `authProvider` đăng xuất.
  - `mobile/lib/core/network/api_error.dart`: Port từ `frontend/src/lib/api/client.ts` & `useApiErrorToast.ts` (`code`, `detail`, `errors[{field, message}]`, `details`, đọc `Retry-After` cho `429`), ánh xạ đủ 50+ mã lỗi `ERROR_MESSAGES` sang tiếng Việt (gồm cả `MEETING_URL_MISSING`, `TEACHER_MISMATCH`).
  - `mobile/lib/core/widgets/status_badge.dart` & `core/theme/app_theme.dart`: Port 1-1 bảng `LABELS` / tone màu từ `StatusBadge.tsx` (lưu ý `EXHAUSTED: 'Hết buổi'`) và đồng bộ bảng màu Terracotta `#B4532F` / `#D97757` từ `frontend/src/index.css`.
  - `mobile/lib/core/utils/date_time_utils.dart`: Parse ISO-8601 UTC và hiển thị theo múi giờ người dùng (`user.timezone`, mặc định `Asia/Ho_Chi_Minh`, có helper tránh lệch ngày trước 7h sáng kiểu `toISOString().slice(0, 10)`).
  - `mobile/lib/core/widgets/async_value_view.dart`: Widget dùng chung cho trạng thái Loading / Error (có nút Thử lại) / Empty.
  - `mobile/lib/core/router/app_router.dart` & cập nhật `student_shell.dart` / `teacher_shell.dart`: Chuyển sang `refreshListenable` + `StatefulShellRoute.indexedStack` và guard `student-status` giống `RequireRole.tsx`.
  - `mobile/lib/features/auth/**`: Sửa `user_summary.dart` bỏ `UserRole.prospect` (giữ 3 role `ADMIN | TEACHER | STUDENT` + `student-status`); gọi `GET /me` trong `login()` và `restoreSession()`; bổ sung `PolicyConsentScreen` (`/consent` → `POST /me/consents`); xử lý `ACCOUNT_DEACTIVATED`, `EMAIL_NOT_VERIFIED`, `GUARDIAN_CONSENT_PENDING`, `RATE_LIMITED`.
  - `mobile/lib/features/classroom/**`: Port từ `frontend/src/features/classroom/ClassroomPage.tsx` & `WaitingRoom.tsx` (`CRS-002`): gọi `POST /sessions/{id}/join`; khi gặp `403 ROOM_NOT_OPEN` thì gọi `GET /sessions/{id}`, nếu buổi `BOOKED` chưa tới giờ thì hiện **Phòng chờ đếm ngược** mở vào cửa sổ `[-10 phút, +15 phút]`; xử lý đủ `JoinKind.EXTERNAL` (`url_launcher`) và `JoinKind.EMBEDDED` (màn Pre-join ghi nhận điểm danh `studentJoinedAt`/`teacherJoinedAt`).
  - `mobile/android/app/src/main/AndroidManifest.xml`, `src/debug/AndroidManifest.xml`, `.github/workflows/ci.yml`.
- **Tiêu chí kiểm chứng bắt buộc (DoD)**:
  - Unit test: 3 request gặp `401 TOKEN_EXPIRED` cùng lúc chỉ gọi `/auth/refresh` đúng 1 lần; lỗi mạng lúc refresh không xóa `TokenStorage`; `ApiError` parse đủ `fieldErrors`.
  - Widget test: `PolicyConsentScreen` chặn điều hướng khi `consentRequired = true` và mở khóa sau `POST /me/consents`.
  - CI GitHub Actions job `mobile` chạy xanh `flutter analyze` + `flutter test`.

---

### 4.2 Thành viên 2 — Nguyễn Văn Nhật (`2380601556`) — Slot B
**Trọng tâm**: Domain `scheduling` dùng chung, Trang chủ & Lịch học Học viên, Lịch dạy & Chốt kết quả Giáo viên.

- **Nhánh Git**: `feat/mobile-scheduling-data`, `feat/mobile-student-home-schedule`, `feat/mobile-teacher-schedule`.
- **Phạm vi file**:
  - `mobile/lib/features/scheduling/models/**`: `EnrollmentDto`, `StudentStatusDto`, `SessionDto`, `SlotDto`, `CancelPreviewDto`, `SessionFeedbackDto`.
  - `mobile/lib/features/scheduling/data/scheduling_repository.dart` & `providers/**`.
  - `mobile/lib/features/student/presentation/student_home_tab.dart` & `student_schedule_tab.dart` (+ bottom sheets đặt lịch, hủy/đổi lịch, đánh giá sao).
  - `mobile/lib/features/teacher/presentation/teacher_schedule_tab.dart` (+ sheet chốt kết quả buổi dạy).
- **API Backend & Quy tắc nghiệp vụ bắt buộc**:
  - `GET /me/student-status` & `GET /enrollments`: Nếu `prospect == true` hoặc chưa có gói `ACTIVE`, hiện thẻ hướng dẫn thân thiện (giống `ProspectHome` / `RequireRole.tsx`) thay vì danh sách trống. Ở `StudentHomeTab`, bám sát `StudentHomePage.tsx` trên Web: hiển thị tối đa 3 buổi sắp tới, tổng số buổi còn lại của các gói `ACTIVE`, và danh sách mời đánh giá sao các buổi `COMPLETED` trong 7 ngày chưa chấm (`canRate.ts`).
  - `GET /sessions?from=&to=&status=&outcomePending=&page=&size=`: Lưu ý phân trang (`page` từ `0`, `size` mặc định `200`, tối đa `500`; hết dữ liệu khi số phần tử trả về `< size`).
  - `GET /enrollments/{id}/slots?from=&to=`: Khoảng truy vấn tối đa **30 ngày**.
  - `POST /sessions`: Xử lý rõ `409 SLOT_TAKEN`, `NO_SESSIONS_LEFT`, `ENROLLMENT_NOT_ACTIVE`, `ANONYMIZED`.
  - `GET /sessions/{id}/cancel-preview` → `{willConsume, cutoffAt}`: **Bắt buộc** gọi trước khi mở dialog xác nhận hủy/đổi để cảnh báo nếu bị trừ buổi (`willConsume = true`); sau đó mới gọi `POST /sessions/{id}/cancel` hoặc `POST /sessions/{id}/reschedule` (xử lý `409 CANCEL_WINDOW_PASSED`).
  - `GET /session-feedback/mine` & `POST /sessions/{id}/feedback`: Chỉ hiện nút chấm sao (`1–5` sao + nhận xét) với buổi `COMPLETED` trong vòng 7 ngày chưa từng đánh giá; xử lý `409 FEEDBACK_EXISTS` / `FEEDBACK_WINDOW_CLOSED`.
  - `GET /sessions?outcomePending=true` & `POST /sessions/{id}/outcome`: Giáo viên chốt `COMPLETED | STUDENT_NO_SHOW | INTERRUPTED | TEACHER_ABSENT` kèm `note?`.
- **Tiêu chí kiểm chứng bắt buộc (DoD)**:
  - Unit test parse JSON `SessionDto`, `EnrollmentDto`, `CancelPreviewDto` (UTC → local/user timezone).
  - Repository test mock `Dio` cho `409 SLOT_TAKEN` và `409 CANCEL_WINDOW_PASSED`.
  - Widget test: dialog hủy lịch hiển thị đúng cảnh báo khi `willConsume = true`.

---

### 4.3 Thành viên 3 — Ngô Mạnh Hùng (`2380600773`) — Slot C
**Trọng tâm**: Domain `learning` dùng chung, Tab Lộ trình & Bài tập Học viên, Tab Học viên, Phiếu đánh giá & Chấm bài Giáo viên.

- **Nhánh Git**: `feat/mobile-learning-data`, `feat/mobile-student-learning`, `feat/mobile-teacher-students-grading`.
- **Phạm vi file**:
  - `mobile/lib/features/learning/models/**`: `LearningPathDto` (chặng/chủ đề/nguồn `TEACHER|PLACEMENT`), `ProgressDto`, `ProficiencyDto`, `SessionReportDto`, `AssignmentDto`, `StudentSummaryDto`.
  - `mobile/lib/features/learning/data/learning_repository.dart` & `providers/**`.
  - `mobile/lib/features/student/presentation/student_learning_tab.dart` (lộ trình đang học, lộ trình đã lưu trữ, năng lực & tiến độ kỹ năng, xem phiếu đánh giá sau buổi, danh sách & form nộp bài tập).
  - `mobile/lib/features/teacher/presentation/teacher_students_tab.dart` (danh sách học viên phụ trách, chi tiết học viên, danh sách & form nộp phiếu đánh giá buổi, danh sách & form chấm bài tập).
- **API Backend & Quy tắc nghiệp vụ bắt buộc**:
  - Học viên: `GET /students/{id}/learning-path` (**lưu ý: `404` -> trả về `null` làm empty state giống `learning.ts`, không bắn toast lỗi**), `GET /students/{id}/learning-paths/archived`, `GET /students/{id}/progress`, `GET /students/{id}/proficiency`, `GET /sessions/{id}/report`, `GET /assignments?studentId=&status=`, `PUT /assignments/{id}/submission` (`{textAnswer}` bắt buộc trong MVP).
  - Giáo viên: `GET /students?q=&needsConsulting=`, khu vực **Phiếu đánh giá chờ nộp** (`GET /session-reports?status=PENDING` tham khảo `PendingReportsList.tsx`) & `PUT /sessions/{id}/report`. **Lưu ý trường `ReportDto.teacherAssigned`**: nếu `false` (giáo viên đã bị đổi khỏi học viên nhưng vẫn nộp phiếu buổi cũ đã dạy), UI phải ẩn/không gửi `taughtTopicIds` và `completedTopicIds` (backend trả `400` nếu gửi).
  - Chấm bài tập `POST /assignments/{id}/grade`: **Bắt buộc validate client theo `BUG-TCH-001`**: điểm `score` trong khoảng `0.0..10.0` và phải là bội của `0.5` (`8.5` hợp lệ, `8.3` bị chặn ngay trên form trước khi gọi API để tránh `400 VALIDATION_FAILED`); xử lý `409` nếu bài đã chấm (MVP không cho chấm lại).
- **Tiêu chí kiểm chứng bắt buộc (DoD)**:
  - Unit test kiểm tra rule chấm điểm bước `0.5` (`0.0`, `8.5`, `10.0` pass; `-0.5`, `8.3`, `10.5` fail) và parse `LearningPathDto` / `SessionReportDto`.
  - Widget test: form nộp bài chặn gửi rỗng; form nộp phiếu đánh giá ẩn phần chọn chủ đề khi `teacherAssigned == false`.

---

### 4.4 Thành viên 4 — Nguyễn Tiến Đức (`2380600542`) — Slot D & QA Lead
**Trọng tâm**: Lịch rảnh Giáo viên, Thông báo dùng chung, Hồ sơ/Thanh toán & dẫn dắt QA + bộ test kiểm chứng toàn app trên Emulator.

- **Nhánh Git**: `feat/mobile-notifications-profile`, `feat/mobile-teacher-availability`, `test/mobile-qa-suite`.
- **Phạm vi file**:
  - `mobile/lib/features/notifications/**`: `AppNotification`, `NotificationRepository`, `NotificationProvider` (đếm `unreadCount` gắn badge lên `NavigationBar`), `NotificationsTab` (lọc "Chưa đọc", chạm để đọc, "Đánh dấu tất cả đã đọc").
  - `mobile/lib/features/profile/**`: `ProfileRepository`, `ProfileTab` dùng chung (sửa `PATCH /me` + đổi Light/Dark theme + đăng xuất); mở rộng theo vai trò: Học viên xem thông tin giáo viên phụ trách (`GET /me/teacher`, xử lý `404` khi chưa có) + lịch sử thanh toán & công nợ (`GET /enrollments/{id}/payments`); Giáo viên xem & sửa hồ sơ giảng dạy (`GET/PUT /teachers/{id}/profile`).
  - `mobile/lib/features/scheduling/data/availability_repository.dart` & `mobile/lib/features/teacher/presentation/teacher_availability_tab.dart`: xem/sửa khung giờ rảnh hằng tuần và ngày nghỉ ngoại lệ.
  - `mobile/test/integration/**` & checklist QA cuối kỳ.
- **API Backend & Quy tắc nghiệp vụ bắt buộc**:
  - `GET /notifications?unread=&page=&size=`: **Bắt buộc** parse theo `NotificationPageResponse { items, totalElements, totalPages, page, size, unreadCount }` (từ `frontend/src/lib/api/notifications.ts`), không phải mảng JSON; kết hợp `POST /notifications/{id}/read`, `POST /notifications/read-all`.
  - `PATCH /me`: **Bắt buộc** port `normalizePhone()` (bỏ khoảng trắng, chấm, gạch `[\s.-]`) và validate SĐT VN rỗng hoặc khớp `^(0|\+84)[0-9]{9}$` (`frontend/src/lib/phone.ts`, `BUG-ADM-002`).
  - `GET /me/teacher` (`BUG-STU-005`), `GET /enrollments/{id}/payments` (**bắt buộc** parse theo `StatementDto { enrollmentId, amountDueVnd, amountPaidVnd, debtVnd, payments[] }` và nhãn `PAYMENT_METHOD_LABEL` từ `frontend/src/lib/api/billing.ts`), `GET/PUT /teachers/{id}/profile` (`bio`, `specialties`, `certificates`, `meetingUrl`) + `PUT /teachers/{id}/meeting-url`.
  - `GET/PUT /teachers/{id}/availability` (lưu ý `PUT` thay toàn bộ quy tắc hằng tuần `[{dayOfWeek, startTime, endTime}]`), `GET/POST/DELETE /teachers/{id}/availability/exceptions`. **Xử lý `409 EXCEPTION_OVERLAPS_SESSIONS`**: trích xuất mảng `sessions[]` từ response để hiển thị rõ buổi `BOOKED` nào bị trùng với khung nghỉ giáo viên định tạo.
- **Trách nhiệm QA Lead (Tuần 3)**:
  - Tổng hợp test unit/widget bổ sung cho các luồng giao cắt.
  - Chạy kiểm thử vật lý toàn bộ kịch bản Học viên & Giáo viên trên Android Emulator kết nối Backend `local,demo-seed`.
  - Lập danh sách bug (kèm bước tái hiện + log/screenshot), theo dõi các thành viên vá dứt điểm trước ngày Demo, xác nhận `flutter analyze` & `flutter test` xanh 100%.

---

## 5. Lộ trình thực hiện 3 tuần (15 ngày làm việc)

```mermaid
flowchart LR
    P0["Tuần 1 (Ngày 1–3)<br/>Duy: Phase 0 Core & CI<br/>Nhật/Hùng/Đức: Đọc Swagger & viết DTO + Test"] --> Sync1["Mốc 1 (Cuối Ngày 3)<br/>Merge Phase 0 lên main<br/>3 thành viên rebase"]
    Sync1 --> Dev1["Tuần 1–2 (Ngày 4–8)<br/>Nhật: Scheduling + Home/Schedule<br/>Hùng: Learning + Students<br/>Đức: Notifications + Profile + Availability<br/>Duy: Review PR & Pre-join Classroom"]
    Dev1 --> Sync2["Mốc 2 (Cuối Ngày 8)<br/>Integration Checkpoint<br/>Ghép đủ 5 tab vào 2 Shell"]
    Sync2 --> Dev2["Tuần 2–3 (Ngày 9–12)<br/>Hoàn thiện tính năng còn lại,<br/>nối nút Vào lớp Classroom & xử lý edge cases"]
    Dev2 --> QA["Tuần 3 (Ngày 13–14)<br/>Đức dẫn dắt QA Emulator + Backend thật<br/>Cả nhóm fix bug hồi quy & cập nhật Graphify"]
    QA --> Demo["Ngày 15<br/>Code Freeze & Demo 2 vai trò E2E"]
```

| Thời gian | Phạm Anh Duy (Slot A) | Nguyễn Văn Nhật (Slot B) | Ngô Mạnh Hùng (Slot C) | Nguyễn Tiến Đức (Slot D & QA) |
|---|---|---|---|---|
| **Tuần 1 (N1–N3)** | Vá 7 hạng mục Phase 0 (`api_client`, `api_error` + `StatusBadge`, `app_theme #B4532F`, `date_time_utils`, `app_router` + `UserRole`, Consent Gate, AndroidManifest, CI). Merge PR Phase 0 vào cuối N3. | Chạy backend + đối chiếu `frontend/src/lib/api/scheduling.ts` & Swagger; viết sẵn `scheduling/models/**` + unit test JSON. | Chạy backend + đối chiếu `frontend/src/lib/api/learning.ts` & Swagger; viết sẵn `learning/models/**` + unit test JSON & validate điểm `0.5`. | Chạy backend + đối chiếu `notifications.ts`, `billing.ts`, `phone.ts` & Swagger; viết models (`NotificationPageResponse`, `StatementDto`, `Availability`) + test. |
| **Tuần 1 (N4–N5)** | Review PR Data layer của 3 bạn; dựng `classroom/` (`POST /sessions/{id}/join`). | Rebase `main`; hoàn thiện `SchedulingRepository` + `StudentHomeTab`. | Rebase `main`; hoàn thiện `LearningRepository` + phần xem lộ trình ở `StudentLearningTab`. | Rebase `main`; hoàn thiện `NotificationsTab` + badge chưa đọc + `ProfileTab` (`PATCH /me`). |
| **Tuần 2 (N6–N8)** | Review PR, ghép dần các tab đã xong vào `StatefulShellRoute`; hoàn thiện màn Pre-join Classroom. | Hoàn thiện `StudentScheduleTab` (đặt lịch, `cancel-preview`, hủy/đổi, đánh giá sao). | Hoàn thiện phần nộp bài tập ở `StudentLearningTab` và danh sách học viên ở `TeacherStudentsTab`. | Hoàn thiện `GET /me/teacher`, lịch sử thanh toán, hồ sơ GV và `TeacherAvailabilityTab` (xử lý `409`). |
| **Mốc cuối N8** | **Integration Checkpoint**: Ghép đủ 5 tab vào `StudentShell` & `TeacherShell`, chạy kiểm tra liên thông trên Emulator. | | | |
| **Tuần 2 (N9–N10)** | Sửa xung đột shell/router; chuẩn hóa UI/empty states toàn app. | Hoàn thiện `TeacherScheduleTab` (`outcomePending=true` + chốt kết quả buổi). | Hoàn thiện form nộp phiếu đánh giá (`teacherAssigned`) và form chấm bài tập (`0.5`). | Bắt đầu viết widget/repo test cho các màn vừa ghép; rà soát timezone & tiếng Việt. |
| **Tuần 3 (N11–N12)** | Nối nút **Vào lớp** từ `StudentHomeTab`, `StudentScheduleTab`, `TeacherScheduleTab` vào `Classroom`. | Phối hợp nối nút Vào lớp, xử lý edge case phân trang `/sessions` & khoảng 30 ngày `/slots`. | Hoàn thiện xem phiếu đánh giá cũ, lọc bài tập `PENDING/SUBMITTED/GRADED`. | Chạy dry-run test suite + hoàn thiện checklist QA cho Emulator. |
| **Tuần 3 (N13–N14)** | Vá bug từ QA; chạy cập nhật `graphify-out` (`--update`) theo `AGENTS.md`. | Vá bug luồng lịch học / chốt buổi. | Vá bug luồng lộ trình / phiếu đánh giá / chấm bài. | **QA tổng lực** trên Android Emulator + backend `local,demo-seed`; xác nhận `flutter analyze` & `flutter test` pass 100%. |
| **Tuần 3 (N15)** | **Code Freeze**, tổng duyệt kịch bản Demo Học viên + Giáo viên. | Demo luồng đặt/hủy lịch & chốt buổi. | Demo luồng lộ trình, phiếu đánh giá & chấm bài. | Demo thông báo, lịch rảnh, hồ sơ & báo cáo kết quả QA. |

---

## 6. Quy trình Git, PR & Quy chuẩn dự án KemCap

1. **Quy trình nhánh & PR** (theo `README.md`):
   - Trunk-based từ `main`: tạo nhánh ngắn hạn theo tên quy định (`feat/...`, `fix/...`, `test/...`), giữ mỗi PR nhỏ gọn (**mục tiêu dưới 400 dòng**) để review nhanh và merge trong 1–2 ngày.
   - Mỗi PR bắt buộc có ít nhất **1 người review chéo**; mọi PR chạm `core/`, `app_router.dart`, `student_shell.dart`, `teacher_shell.dart` hoặc `pubspec.yaml` do **Duy** review cuối.
   - Không tự ý thêm package mới vào `pubspec.yaml` (ngoài `url_launcher` cho Phương án A) nếu chưa thống nhất với cả 4 người để tránh kẹt `pubspec.lock`.
2. **Quy tắc bắt buộc từ `AGENTS.md`**:
   - **Không thêm `Co-authored-by`** (hoặc bất kỳ trailer AI nào) vào commit message.
   - **Không commit secrets / token / IP thật** (CI chạy `gitleaks`).
   - Toàn bộ copy hướng người dùng dùng **tiếng Việt**; timestamp lưu UTC trên server và hiển thị đúng múi giờ người dùng.
   - Không sửa code Backend nếu chưa trao đổi cả nhóm; nếu phát hiện bug Backend, tạo issue/PR Backend riêng kèm test tái hiện.
   - Sau khi hoàn thành milestone lớn ở `mobile/`, chạy cập nhật `graphify-out` (`--update`).

---

## 7. Điểm mù kỹ thuật & Cách phòng tránh (Pitfalls trích từ FE & Backend)

1. **`GET /notifications` và `GET /enrollments/{id}/payments` trả Object bọc, không phải Mảng**:
   - `GET /notifications` trả `NotificationPageResponse { items[], totalElements, totalPages, page, size, unreadCount }` ([`notifications.ts`](../frontend/src/lib/api/notifications.ts)).
   - `GET /enrollments/{id}/payments` trả `StatementDto { enrollmentId, amountDueVnd, amountPaidVnd, debtVnd, payments[] }` ([`billing.ts`](../frontend/src/lib/api/billing.ts)).
   - Parse trực tiếp thành `List` sẽ crash lúc runtime.
2. **`GET /students/{id}/learning-path` trả `404` khi chưa có lộ trình & `SessionItem` không có sẵn tên**:
   - Khi học viên chưa được lập lộ trình, backend trả `404` → `LearningRepository` phải bắt `404` và trả `null` để hiện empty state (như [`learning.ts`](../frontend/src/lib/api/learning.ts)), không bắn thông báo lỗi.
   - `SessionItem` từ Backend chỉ chứa `teacherId` và `studentId`, không trả sẵn `teacherName`/`studentName` ([`feature-resources.md`](../frontend/docs/feature-resources.md)).
3. **Trạng thái gói hết buổi là `EXHAUSTED` (không phải `COMPLETED`) & nhận diện `PROSPECT`**:
   - Backend trả `EXHAUSTED` khi hết buổi ([`StatusBadge.tsx`](../frontend/src/components/StatusBadge.tsx)).
   - `UserRole` chỉ gồm `ADMIN | TEACHER | STUDENT`; `PROSPECT` được xác định qua `GET /me/student-status` (`{ prospect: true }`), không phải enum role riêng.
4. **Khác biệt giữa `JoinKind.EXTERNAL` và `JoinKind.EMBEDDED` ở `POST /sessions/{id}/join`**:
   - Backend (`VideoRoomProvider.java`) trả về `JoinInfo(kind, url, serverUrl, token, roomName)`.
   - Khi `VIDEO_PROVIDER=external-link`, `kind = EXTERNAL` và có `url` (mở trực tiếp bằng `url_launcher`).
   - Khi `VIDEO_PROVIDER=livekit` hoặc `fake`, `kind = EMBEDDED` trả `serverUrl` (`ws://...`), `token`, `roomName` và `url = null` — **không thể** truyền `ws://` thẳng vào `url_launcher`. Khi gặp `403 ROOM_NOT_OPEN`, port luồng `CRS-002` từ [`ClassroomPage.tsx`](../frontend/src/features/classroom/ClassroomPage.tsx) để hiện `WaitingRoom` đếm ngược nếu buổi `BOOKED` chưa bắt đầu.
5. **Lệch ngày trước 7h sáng giờ Việt Nam & chuẩn hóa SĐT**:
   - Không cắt ngày kiểu `.toUtc().toIso8601String().substring(0, 10)` vì trước 7h sáng giờ Việt Nam (UTC+7) sẽ bị lùi về hôm trước ([`feature-resources.md`](../frontend/docs/feature-resources.md)). Thống nhất dùng helper trong `core/utils/date_time_utils.dart` theo `user.timezone`.
   - Với SĐT (`PATCH /me`), port `normalizePhone()` từ [`phone.ts`](../frontend/src/lib/phone.ts) để lọc bỏ dấu cách/chấm/gạch trước khi validate và gửi API.
6. **Lệch tên trường JSON do chưa có codegen**:
   - Web có `npm run gen:api` (`schema.d.ts`), còn Flutter viết `fromJson` thủ công. Mọi thành viên **phải** đối chiếu `frontend/src/lib/api/` + Swagger UI (`http://localhost:8080/swagger-ui.html`) trước khi chốt DTO.
7. **Chạy Backend trên Windows PowerShell**:
   - Nhớ mở **Docker Desktop** trước khi chạy `docker compose up -d`.
   - Khi chạy Maven trên PowerShell phải bọc tham số trong dấu ngoặc kép:
     `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,demo-seed"`.

---

## 8. Bộ tiêu chí nghiệm thu (Definition of Done) & Kịch bản kiểm chứng

### 8.1 Kiểm thử tự động (bắt buộc xanh trước khi merge PR và trước Demo)
Chạy tại `mobile/`:
```powershell
flutter analyze   # Phải đạt: No issues found! (exit code 0)
flutter test      # Phải đạt: 100% test pass (exit code 0)
```

### 8.2 Kịch bản kiểm chứng vật lý trên Android Emulator (`flutter run -d emulator-5554`)
Kết nối với Backend local đang chạy profile `local,demo-seed`:
1. **Phiên & Bảo mật**: Đăng nhập sai mật khẩu báo lỗi đúng; đăng nhập `admin@demo.local` bị chặn lịch sự; giả lập token hết hạn + mở màn nhiều API song song không bị văng 401; tài khoản có `consentRequired = true` bắt buộc qua màn đồng ý chính sách mới vào app.
2. **Học viên (`student1@demo.local` / `Demo@1234`)**:
   - Xem Trang chủ (buổi sắp tới, số buổi còn lại, giáo viên phụ trách từ `GET /me/teacher`).
   - Đặt 1 buổi học mới từ slot trống GV → kiểm tra xuất hiện ở tab Lịch học.
   - Mở hủy/đổi lịch → thấy cảnh báo từ `cancel-preview` (`willConsume`, `cutoffAt`).
   - Bấm Vào lớp → kiểm tra đúng hành vi trong và ngoài cửa sổ `[-10p, +15p]`.
   - Xem Lộ trình & Tiến độ, xem phiếu đánh giá cũ, nộp 1 bài tập dạng text.
   - Đọc thông báo, kiểm tra badge chưa đọc giảm về 0; sửa SĐT ở Hồ sơ (thử SĐT sai định dạng bị chặn ở client) và xem lịch sử thanh toán.
3. **Giáo viên (`teacher1@demo.local` / `Demo@1234`)**:
   - Xem Lịch dạy + danh sách buổi `outcomePending=true`, chốt kết quả 1 buổi học.
   - Nộp phiếu đánh giá buổi (`PUT /sessions/{id}/report`) kèm giao bài tập mới.
   - Mở Học viên → chấm 1 bài tập đã nộp (thử nhập `8.3` bị chặn, nhập `8.5` lưu thành công).
   - Cập nhật Lịch rảnh hằng tuần & thử thêm ngày nghỉ trùng buổi `BOOKED` → thấy thông báo `409` kèm buổi bị trùng.
   - Đọc thông báo & cập nhật Hồ sơ giáo viên (`bio`, `specialties`).

---

## 9. Hướng dẫn khởi chạy nhanh cho thành viên mới

```powershell
# 1. Mở Docker Desktop, sau đó khởi động PostgreSQL / Mailpit / LiveKit
cd c:\LapTrinh\Projects\KemCap\KemCap
docker compose up -d

# 2. Chạy Backend (dữ liệu demo)
cd c:\LapTrinh\Projects\KemCap\KemCap\backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,demo-seed"

# 3. Chạy Mobile trên Android Emulator (tự gọi http://10.0.2.2:8080/api/v1)
cd c:\LapTrinh\Projects\KemCap\KemCap\mobile
flutter pub get
flutter run -d emulator-5554

# Hoặc chạy trên điện thoại thật cùng Wi-Fi (thay bằng IP LAN của máy chạy backend):
flutter run --dart-define=API_BASE_URL=http://<IP_LAN>:8080/api/v1
```

Tài khoản demo (mật khẩu `Demo@1234`, có nút điền nhanh trong bản Debug):
- **Học viên**: `student1@demo.local` … `student5@demo.local`
- **Giáo viên**: `teacher1@demo.local`, `teacher2@demo.local`
- **Giáo vụ (chỉ Web, bị chặn trên Mobile)**: `admin@demo.local`

---

## 10. Kế hoạch vận hành kết hợp GitHub (Trunk-based + Issues/Projects + Squash & Merge)

### 10.1 Chiến lược nhánh & Chu trình 1 tác vụ (`Issue -> Branch -> PR -> Squash & Merge`)
Nhóm áp dụng **Trunk-based Development** trực tiếp vào nhánh `main` (đồng bộ với `README.md` của repo KemCap):
- Mỗi Issue chỉ tách 1 nhánh ngắn hạn từ `main`, giữ mỗi Pull Request gọn (**dưới 400 dòng**), review và merge trong vòng 1–2 ngày.
- Dùng **Squash & Merge** làm chiến lược hợp nhất mặc định để lịch sử `main` gọn gàng (`1 PR = 1 commit`), đồng thời vẫn ghi nhận đầy đủ đóng góp theo tác giả PR trên GitHub Insights.

```mermaid
flowchart LR
    I["Issue trên Kanban<br/>(Todo)"] --> B["Tách nhánh từ main<br/>(git checkout -b feat/...)"]
    B --> C["Code + chạy local<br/>(flutter analyze & test)"]
    C --> P["Push & mở PR vào main<br/>(ghi Closes #<id>)"]
    P --> R["CI xanh (mobile + secrets)<br/>& >= 1 Review Approve"]
    R --> M["Squash & Merge vào main<br/>(tự đóng Issue & xóa nhánh)"]
```

**Bộ lệnh Git chuẩn cho mỗi tác vụ:**
```powershell
# 1. Luôn đồng bộ main mới nhất trước khi tách nhánh
git checkout main
git fetch origin
git pull --ff-only origin main
git checkout -b feat/mobile-scheduling-models

# 2. Code xong, kiểm tra tĩnh & test tại mobile/
cd mobile
flutter analyze
flutter test
cd ..

# 3. Commit theo Conventional Commits (TUYỆT ĐỐI không thêm Co-authored-by)
git status -sb
git add <file-da-kiem-tra>
git commit -m "feat(mobile): add scheduling DTOs and unit tests"

# 4. Nếu main có cập nhật trong lúc đang làm, rebase trước khi push
git fetch origin
git rebase origin/main
git push -u origin feat/mobile-scheduling-models
```
Khi mở PR trên GitHub, dùng mẫu `.github/PULL_REQUEST_TEMPLATE.md` và ghi `Closes #<số-issue>` để GitHub tự chuyển thẻ sang **Done** và đóng Issue sau khi merge.

---

### 10.2 Cấu hình GitHub Repository (`duystts/KemCap`)
Sau khi merge thiết lập ban đầu, **Phạm Anh Duy** bật các tùy chọn sau trong **Settings** của repo `duystts/KemCap`:

1. **General -> Pull Requests**:
   - Chỉ giữ **Allow squash merging** (đặt tiêu đề mặc định theo PR title + PR number); tắt merge commit/rebase merge nếu muốn lịch sử `main` đồng nhất.
   - Bật **Automatically delete head branches** để tự dọn nhánh sau khi merge.
2. **Branches -> Branch protection rule (hoặc Rulesets) cho `main`**:
   - Chặn push trực tiếp lên `main`, chặn force-push và chặn xóa nhánh `main`.
   - Bật **Require a pull request before merging** -> **Required approvals: `1`**.
   - Bật **Dismiss stale pull request approvals when new commits are pushed**.
   - Bật **Require status checks to pass before merging**, chọn các check bắt buộc: `backend`, `frontend`, `secrets`, và bổ sung `mobile` ngay sau khi PR `MOB-02` thêm job CI `mobile` được merge lên `main`.
   - Bật **Require review from Code Owners** (đã điền sẵn đủ 4 username thật `@duystts`, `@nhatnguyen120805-gif`, `@ngohung55235-cmd`, `@bornbe` trong `.github/CODEOWNERS`).

---

### 10.3 Hệ thống Labels, 3 Milestones & GitHub Projects (Kanban)

**10 Labels chuẩn cho mảng Mobile:**

| Label | Màu (Hex) | Ý nghĩa sử dụng |
|---|---|---|
| `mobile` | `#1D76DB` | Toàn bộ công việc thuộc ứng dụng Flutter `mobile/` |
| `phase:0-blocker` | `#B60205` | Hạng mục nền tảng chặn các nhóm khác tách nhánh |
| `area:core` | `#5319E7` | Mạng, Auth, Consent, Router, Theme, CI/Android |
| `area:scheduling` | `#0E8A16` | Lịch học HV, lịch dạy GV, đặt/hủy/đổi/chốt buổi, lịch rảnh |
| `area:learning` | `#006B75` | Lộ trình, tiến độ, phiếu đánh giá, bài tập, chấm bài |
| `area:notifications` | `#FBCA04` | Thông báo trong app & badge chưa đọc |
| `area:profile` | `#D93F0B` | Hồ sơ cá nhân, giáo viên phụ trách, thanh toán, hồ sơ GV |
| `area:classroom` | `#0052CC` | Phòng học trực tuyến (`POST /sessions/{id}/join`) |
| `area:qa` | `#C2E0C6` | Bộ test tự động, kịch bản kiểm thử Emulator, sửa lỗi UAT |
| `priority:high` | `#E11D48` | Đường găng (Critical Path) cần ưu tiên review & merge ngay |

**3 Milestones theo lộ trình 3 tuần:**
1. `Mobile M1 — Core & Data Models (Tuần 1)`
2. `Mobile M2 — Student & Teacher Features (Tuần 2)`
3. `Mobile M3 — Classroom, QA & Demo (Tuần 3)`

**Bảng GitHub Projects (v2 — Kanban 5 cột):**
- Tạo Project tên **`KemCap Mobile (3 Weeks)`**, liên kết repo `duystts/KemCap`, chế độ Board gồm 5 cột:
  `Backlog` -> `Todo` -> `In Progress` -> `In Review` -> `Done`.
- Bật **Built-in Workflows** của GitHub Projects:
  - `Item added to project` -> đặt Status `Backlog` (hoặc `Todo` cho M1).
  - `Pull request linked` / review requested -> kéo thủ công hoặc tự động sang `In Review`.
  - `Item closed` / `Pull request merged` -> tự chuyển sang `Done`.

---

### 10.4 Backlog 18 GitHub Issues (`MOB-01` -> `MOB-18`)

| Mã | Tiêu đề Issue | Phụ trách | Milestone | Nhánh Git | Phụ thuộc | Review chính |
|---|---|---|---|---|---|---|
| `MOB-01` | `[MOB-01] Phase 0A: Vá api_client (Queued refresh), ApiError + ERROR_MESSAGES FE, StatusBadge, DateTimeUtils & Unit Test` | Duy (`2380600371`) | M1 | `feat/mobile-core-network` | Không | Nhật |
| `MOB-02` | `[MOB-02] Phase 0B: Refactor app_router (refreshListenable + StatefulShellRoute), Theme #B4532F, Consent Gate, AndroidManifest & CI` | Duy (`2380600371`) | M1 | `feat/mobile-router-consent-ci` | `MOB-01` | Đức |
| `MOB-03` | `[MOB-03] Domain scheduling: DTO Models khớp FE (Enrollment, StudentStatus, Session, Slot, CancelPreview, Feedback) & Unit Test` | Nhật (`2380601556`) | M1 | `feat/mobile-scheduling-models` | Không *(song song N1–N3)* | Duy |
| `MOB-04` | `[MOB-04] Domain learning: DTO Models khớp FE (LearningPath, Progress, Proficiency, SessionReport, Assignment) + Validator 0.5` | Mạnh Hùng (`2380600773`) | M1 | `feat/mobile-learning-models` | Không *(song song N1–N3)* | Nhật |
| `MOB-05` | `[MOB-05] Domain notifications, profile & availability: DTO Models (NotificationPageResponse, StatementDto) + normalizePhone` | Đức (`2380600542`) | M1 | `feat/mobile-shared-models` | Không *(song song N1–N3)* | Mạnh Hùng |
| `MOB-06` | `[MOB-06] Thiết lập GitHub Repo: CODEOWNERS, Branch Protection main, chạy script tạo Labels/Milestones/Issues & Kanban` | Duy (`2380600371`) | M1 | `chore/mobile-github-setup` | Không *(Ngày 1)* | Đức |
| `MOB-07` | `[MOB-07] SchedulingRepository & StudentHomeTab khớp FE (buổi sắp tới, buổi còn lại, mời đánh giá sao, xử lý PROSPECT)` | Nhật (`2380601556`) | M2 | `feat/mobile-student-home` | `MOB-02`, `MOB-03` | Duy |
| `MOB-08` | `[MOB-08] StudentScheduleTab (đặt lịch 30 ngày, cancel-preview, hủy/đổi lịch, đánh giá sao 7 ngày)` | Nhật (`2380601556`) | M2 | `feat/mobile-student-schedule` | `MOB-07` | Mạnh Hùng |
| `MOB-09` | `[MOB-09] LearningRepository (404 -> null) & StudentLearningTab (lộ trình ACTIVE/archived, tiến độ, phiếu đánh giá, nộp bài)` | Mạnh Hùng (`2380600773`) | M2 | `feat/mobile-student-learning` | `MOB-02`, `MOB-04` | Nhật |
| `MOB-10` | `[MOB-10] NotificationsTab (NotificationPageResponse + badge) & ProfileTab (PATCH /me, StatementDto, GET /me/teacher, hồ sơ GV)` | Đức (`2380600542`) | M2 | `feat/mobile-notifications-profile` | `MOB-02`, `MOB-05` | Duy |
| `MOB-11` | `[MOB-11] AvailabilityRepository & TeacherAvailabilityTab (lịch rảnh tuần + ngày nghỉ ngoại lệ 409)` | Đức (`2380600542`) | M2 | `feat/mobile-teacher-availability` | `MOB-02`, `MOB-05` | Nhật |
| `MOB-12` | `[MOB-12] Integration Checkpoint: Ghép đủ 5 tab vào StudentShell & TeacherShell (StatefulShellRoute)` | Duy (`2380600371`) | M2 | `feat/mobile-shell-integration` | `MOB-07`–`MOB-11` | Đức |
| `MOB-13` | `[MOB-13] TeacherScheduleTab (lịch dạy, lọc outcomePending=true, chốt kết quả buổi & báo nghỉ)` | Nhật (`2380601556`) | M2 | `feat/mobile-teacher-schedule` | `MOB-07` | Mạnh Hùng |
| `MOB-14` | `[MOB-14] TeacherStudentsTab (học viên, PendingReportsList, nộp phiếu teacherAssigned, chấm bài tập bước 0.5)` | Mạnh Hùng (`2380600773`) | M2 | `feat/mobile-teacher-students-grading` | `MOB-09` | Đức |
| `MOB-15` | `[MOB-15] Module classroom (POST /sessions/{id}/join: EXTERNAL, EMBEDDED, WaitingRoom CRS-002 khi 403 ROOM_NOT_OPEN)` | Duy (`2380600371`) | M3 | `feat/mobile-classroom` | `MOB-12`, `MOB-13` | Nhật |
| `MOB-16` | `[MOB-16] Bộ Widget/Integration Test mở rộng & Kịch bản QA vật lý Android Emulator (Student + Teacher)` | Đức (`2380600542`) | M3 | `test/mobile-qa-suite` | `MOB-12`–`MOB-15` | Duy |
| `MOB-17` | `[MOB-17] Vá bug hồi quy sau QA Emulator, rà soát tiếng Việt/timezone & đạt 100% CI xanh` | Cả 4 người (Đức điều phối) | M3 | `fix/mobile-qa-*` | `MOB-16` | Duy & Đức |
| `MOB-18` | `[MOB-18] Cập nhật graphify-out (--update), Code Freeze & Diễn tập Demo E2E 2 vai trò` | Duy (`2380600371`) | M3 | `chore/mobile-release-demo` | `MOB-17` | Đức |

---

### 10.5 Quy tắc Review chéo & Xử lý Conflict
- **Review vòng tròn (giảm tải cho Leader)**:
  - Nhật <-> Mạnh Hùng và Đức <-> Mạnh Hùng review chéo cho các PR thuần tính năng trong domain của nhau.
  - **Duy** giữ quyền duyệt cuối bắt buộc đối với mọi PR chạm `mobile/lib/core/**`, `app_router.dart`, `student_shell.dart`, `teacher_shell.dart`, `pubspec.yaml`, `mobile/android/**`, hoặc `.github/**`.
- **Xử lý khi nhánh bị lỗi thời so với `main`**:
  - Luôn chạy `git fetch origin` -> `git rebase origin/main` (tránh tạo merge commit rác từ `main` vào nhánh tính năng), giải quyết xung đột tại máy cá nhân rồi chạy lại `flutter analyze` và `flutter test` trước khi `git push --force-with-lease`.

---

### 10.6 Bộ file tự động hóa GitHub đi kèm trong repo
Repo đã chuẩn bị sẵn các file sau để cả nhóm sử dụng ngay:
- `.github/PULL_REQUEST_TEMPLATE.md`: Mẫu mô tả PR & checklist kiểm chứng bắt buộc.
- `.github/ISSUE_TEMPLATE/mobile_task.yml`: Biểu mẫu tạo Issue mới chuẩn theo format `[MOB-XX]`.
- `.github/CODEOWNERS`: Tự động gắn người review theo vùng thư mục cho cả 4 thành viên (`@duystts`, `@nhatnguyen120805-gif`, `@ngohung55235-cmd`, `@bornbe`).
- `scripts/setup-mobile-github.ps1`: Script PowerShell tự động khởi tạo 10 Labels, 3 Milestones và 18 Issues (`MOB-01`..`MOB-18`) lên `duystts/KemCap` bằng GitHub CLI (`gh`), đã cấu hình mặc định đủ 4 username Assignee.

**Cách chạy script khởi tạo trên GitHub (chạy 1 lần bởi Duy hoặc thành viên có quyền Write):**
```powershell
# 1. Kiểm tra trước (không đẩy gì lên GitHub)
powershell -ExecutionPolicy Bypass -File .\scripts\setup-mobile-github.ps1 -DryRun

# 2. Đăng nhập GitHub CLI (nếu chưa đăng nhập)
gh auth login

# 3. Chạy thật (đã gắn sẵn mặc định @duystts, @nhatnguyen120805-gif, @ngohung55235-cmd, @bornbe)
powershell -ExecutionPolicy Bypass -File .\scripts\setup-mobile-github.ps1
```
