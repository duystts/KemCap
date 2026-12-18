param(
    [string]$Repo = "duystts/KemCap",
    [string]$DuyUser = "duystts",
    [string]$NhatUser = "nhatnguyen120805-gif",
    [string]$HungUser = "ngohung55235-cmd",
    [string]$DucUser = "bornbe",
    [switch]$DryRun
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

function Resolve-Assignees {
    param([string[]]$Keys)

    $resolved = @()
    foreach ($key in $Keys) {
        $candidate = ""
        switch ($key) {
            "duy"  { $candidate = $DuyUser }
            "nhat" { $candidate = $NhatUser }
            "hung" { $candidate = $HungUser }
            "duc"  { $candidate = $DucUser }
        }
        if (-not [string]::IsNullOrWhiteSpace($candidate)) {
            $trimmed = $candidate.Trim().TrimStart('@')
            if ($resolved -notcontains $trimmed) {
                $resolved += $trimmed
            }
        }
    }
    return $resolved
}

$labels = @(
    @{ Name = "mobile";             Color = "1D76DB"; Description = "Toàn bộ công việc thuộc ứng dụng Flutter mobile/" }
    @{ Name = "phase:0-blocker";    Color = "B60205"; Description = "Hạng mục nền tảng chặn các nhóm khác tách nhánh" }
    @{ Name = "area:core";          Color = "5319E7"; Description = "Mạng, Auth, Consent, Router, Theme, CI và Android" }
    @{ Name = "area:scheduling";    Color = "0E8A16"; Description = "Lịch học HV, lịch dạy GV, đặt/hủy/đổi/chốt buổi, lịch rảnh" }
    @{ Name = "area:learning";      Color = "006B75"; Description = "Lộ trình, tiến độ, phiếu đánh giá, bài tập, chấm bài" }
    @{ Name = "area:notifications"; Color = "FBCA04"; Description = "Thông báo trong app và badge chưa đọc" }
    @{ Name = "area:profile";       Color = "D93F0B"; Description = "Hồ sơ cá nhân, giáo viên phụ trách, thanh toán, hồ sơ GV" }
    @{ Name = "area:classroom";     Color = "0052CC"; Description = "Phòng học trực tuyến (POST /sessions/{id}/join)" }
    @{ Name = "area:qa";            Color = "C2E0C6"; Description = "Bộ test tự động, kiểm thử Emulator, vá lỗi UAT" }
    @{ Name = "priority:high";      Color = "E11D48"; Description = "Đường găng (Critical Path) cần ưu tiên review và merge" }
)

$milestones = @(
    @{
        Title       = "Mobile M1 — Core & Data Models (Tuần 1)"
        Description = "Hoàn thành Phase 0 (Core Hardening, Router, Consent Gate, CI) và toàn bộ DTO Models + Unit Test cho 3 domain."
    }
    @{
        Title       = "Mobile M2 — Student & Teacher Features (Tuần 2)"
        Description = "Hoàn thành toàn bộ tính năng 5 tab cho Học viên & Giáo viên và ghép vào StudentShell / TeacherShell."
    }
    @{
        Title       = "Mobile M3 — Classroom, QA & Demo (Tuần 3)"
        Description = "Hoàn thành phòng học trực tuyến (Phương án A), QA vật lý trên Android Emulator, vá bug hồi quy và diễn tập Demo."
    }
)

$m1 = $milestones[0].Title
$m2 = $milestones[1].Title
$m3 = $milestones[2].Title

$issues = @(
    @{
        Code      = "MOB-01"
        Title     = "[MOB-01] Phase 0A: Vá api_client (Queued refresh), ApiError + ERROR_MESSAGES FE, StatusBadge, DateTimeUtils & Unit Test"
        Owner     = "Phạm Anh Duy (2380600371)"
        Keys      = @("duy")
        Milestone = $m1
        Labels    = @("mobile", "phase:0-blocker", "area:core", "priority:high")
        Branch    = "feat/mobile-core-network"
        DependsOn = "Không"
        Reviewer  = "Nguyễn Văn Nhật"
        RefFE     = "frontend/src/lib/api/client.ts, frontend/src/components/useApiErrorToast.ts, frontend/src/components/StatusBadge.tsx, frontend/src/lib/timeZone.ts"
        Scope     = "Sửa race condition refresh token trong api_client.dart bằng Completer<String?> (cả TOKEN_EXPIRED & UNAUTHENTICATED); phân biệt lỗi mạng vs thu hồi phiên để báo authProvider về /login; port ApiError (có details & Retry-After cho 429) + 50+ mã ERROR_MESSAGES từ useApiErrorToast.ts; port StatusBadge (EXHAUSTED: Hết buổi) và DateTimeUtils tránh lệch ngày trước 7h sáng VN."
        DoD       = "Unit test 3 request 401 song song chỉ refresh 1 lần; lỗi mạng không xóa TokenStorage; ApiError/StatusBadge khớp FE; flutter analyze & flutter test pass."
    }
    @{
        Code      = "MOB-02"
        Title     = "[MOB-02] Phase 0B: Refactor app_router (refreshListenable + StatefulShellRoute), Theme #B4532F, Consent Gate, AndroidManifest & CI"
        Owner     = "Phạm Anh Duy (2380600371)"
        Keys      = @("duy")
        Milestone = $m1
        Labels    = @("mobile", "phase:0-blocker", "area:core", "priority:high")
        Branch    = "feat/mobile-router-consent-ci"
        DependsOn = "MOB-01"
        Reviewer  = "Nguyễn Tiến Đức"
        RefFE     = "frontend/src/index.css, frontend/src/app/RequireRole.tsx, frontend/src/features/auth/ConsentGatePage.tsx, frontend/src/app/AuthProvider.tsx"
        Scope     = "Đồng bộ AppTheme Terracotta #B4532F / #D97757 từ index.css; sửa user_summary.dart bỏ UserRole.prospect (giữ 3 role ADMIN|TEACHER|STUDENT + dùng GET /me/student-status); đổi app_router.dart sang refreshListenable + StatefulShellRoute.indexedStack; gọi GET /me và thêm PolicyConsentScreen (/consent -> POST /me/consents); thêm quyền INTERNET & usesCleartextTraffic vào AndroidManifest; bổ sung job mobile vào .github/workflows/ci.yml."
        DoD       = "Widget test Consent Gate & role/prospect guard pass; CI mobile chạy xanh flutter analyze + flutter test."
    }
    @{
        Code      = "MOB-03"
        Title     = "[MOB-03] Domain scheduling: DTO Models khớp FE (Enrollment, StudentStatus, Session, Slot, CancelPreview, Feedback) & Unit Test"
        Owner     = "Nguyễn Văn Nhật (2380601556)"
        Keys      = @("nhat")
        Milestone = $m1
        Labels    = @("mobile", "area:scheduling")
        Branch    = "feat/mobile-scheduling-models"
        DependsOn = "Không (chạy song song Ngày 1–3 từ FE & Swagger)"
        Reviewer  = "Phạm Anh Duy"
        RefFE     = "frontend/src/lib/api/scheduling.ts, frontend/src/lib/api/catalog.ts, frontend/src/lib/api/schema.d.ts, frontend/docs/feature-resources.md"
        Scope     = "Đối chiếu scheduling.ts, catalog.ts và Swagger /v3/api-docs để viết các DTO models trong mobile/lib/features/scheduling/models/ (EnrollmentDto dùng EXHAUSTED, StudentStatusDto, SessionDto lưu ý không có sẵn teacherName/studentName, SlotDto + slotMinutes, CancelPreviewDto, SessionFeedbackDto)."
        DoD       = "Unit test parse JSON thực tế & xử lý null fields pass 100%; flutter analyze 0 issues."
    }
    @{
        Code      = "MOB-04"
        Title     = "[MOB-04] Domain learning: DTO Models khớp FE (LearningPath, Progress, Proficiency, SessionReport, Assignment) + Validator 0.5"
        Owner     = "Ngô Mạnh Hùng (2380600773)"
        Keys      = @("hung")
        Milestone = $m1
        Labels    = @("mobile", "area:learning")
        Branch    = "feat/mobile-learning-models"
        DependsOn = "Không (chạy song song Ngày 1–3 từ FE & Swagger)"
        Reviewer  = "Nguyễn Văn Nhật"
        RefFE     = "frontend/src/lib/api/learning.ts, frontend/src/lib/api/schema.d.ts, frontend/docs/feature-resources.md"
        Scope     = "Đối chiếu learning.ts và Swagger viết DTO models trong mobile/lib/features/learning/models/ (LearningPathDto, ProgressDto, ProficiencyDto, SessionReportDto có teacherAssigned, AssignmentDto, StudentSummaryDto) và validator điểm chấm bài bước 0.5 (0..10 theo BUG-TCH-001)."
        DoD       = "Unit test parse JSON và rule điểm bước 0.5 (8.5 hợp lệ, 8.3 bị chặn) pass 100%."
    }
    @{
        Code      = "MOB-05"
        Title     = "[MOB-05] Domain notifications, profile & availability: DTO Models (NotificationPageResponse, StatementDto) + normalizePhone"
        Owner     = "Nguyễn Tiến Đức (2380600542)"
        Keys      = @("duc")
        Milestone = $m1
        Labels    = @("mobile", "area:notifications", "area:profile", "area:scheduling")
        Branch    = "feat/mobile-shared-models"
        DependsOn = "Không (chạy song song Ngày 1–3 từ FE & Swagger)"
        Reviewer  = "Ngô Mạnh Hùng"
        RefFE     = "frontend/src/lib/api/notifications.ts, frontend/src/lib/api/billing.ts, frontend/src/lib/api/catalog.ts, frontend/src/lib/phone.ts"
        Scope     = "Viết DTO models khớp 1-1 FE: NotificationPageResponse {items, unreadCount} (không phải List), StatementDto {amountDueVnd, amountPaidVnd, debtVnd, payments[]} + PAYMENT_METHOD_LABEL, TeacherProfile (certificates, meetingUrl), AssignedTeacherDto, AvailabilityRule/Exception và port normalizePhone() + regex ^(0|+84)[0-9]{9}$ từ phone.ts."
        DoD       = "Unit test parse NotificationPageResponse, StatementDto và normalizePhone/phoneError pass 100%; flutter analyze 0 issues."
    }
    @{
        Code      = "MOB-06"
        Title     = "[MOB-06] Thiết lập GitHub Repo: CODEOWNERS, Branch Protection main, chạy script tạo Labels/Milestones/Issues & Kanban"
        Owner     = "Phạm Anh Duy (2380600371)"
        Keys      = @("duy")
        Milestone = $m1
        Labels    = @("mobile", "area:core", "priority:high")
        Branch    = "chore/mobile-github-setup"
        DependsOn = "Không (Ngày 1)"
        Reviewer  = "Nguyễn Tiến Đức"
        RefFE     = "docs/MOBILE_PLAN.md, .github/CODEOWNERS, scripts/setup-mobile-github.ps1"
        Scope     = "Cập nhật username GitHub thật cho Hùng & Đức vào .github/CODEOWNERS, bật Squash & Merge + Branch Protection trên main, chạy setup-mobile-github.ps1 và dựng bảng GitHub Projects Kanban 5 cột."
        DoD       = "Toàn bộ 18 Issues xuất hiện trên Kanban kèm Milestone; main chặn push trực tiếp và yêu cầu >= 1 approval."
    }
    @{
        Code      = "MOB-07"
        Title     = "[MOB-07] SchedulingRepository & StudentHomeTab khớp FE (buổi sắp tới, buổi còn lại, mời đánh giá sao, xử lý PROSPECT)"
        Owner     = "Nguyễn Văn Nhật (2380601556)"
        Keys      = @("nhat")
        Milestone = $m2
        Labels    = @("mobile", "area:scheduling", "priority:high")
        Branch    = "feat/mobile-student-home"
        DependsOn = "MOB-02, MOB-03"
        Reviewer  = "Phạm Anh Duy"
        RefFE     = "frontend/src/features/learning/feedback/StudentHomePage.tsx, frontend/src/features/learning/feedback/canRate.ts, frontend/src/features/prospect/ProspectHome.tsx"
        Scope     = "Xây dựng SchedulingRepository và StudentHomeTab bám sát StudentHomePage.tsx: tối đa 3 buổi sắp tới, tổng sessionsRemaining của gói ACTIVE, danh sách mời đánh giá sao buổi COMPLETED trong 7 ngày chưa chấm (canRate); hiển thị hướng dẫn thân thiện nếu GET /me/student-status trả prospect=true."
        DoD       = "Widget test trạng thái có gói, PROSPECT và lời mời đánh giá sao pass; repo test mock Dio pass; chạy thật trên Emulator với student1@demo.local."
    }
    @{
        Code      = "MOB-08"
        Title     = "[MOB-08] StudentScheduleTab (đặt lịch 30 ngày, cancel-preview, hủy/đổi lịch, đánh giá sao 7 ngày)"
        Owner     = "Nguyễn Văn Nhật (2380601556)"
        Keys      = @("nhat")
        Milestone = $m2
        Labels    = @("mobile", "area:scheduling")
        Branch    = "feat/mobile-student-schedule"
        DependsOn = "MOB-07"
        Reviewer  = "Ngô Mạnh Hùng"
        RefFE     = "frontend/src/features/scheduling/BookSessionPage.tsx, SlotPicker.tsx, slotDays.ts, SessionDetailPage.tsx"
        Scope     = "Hoàn thiện StudentScheduleTab: đặt lịch từ GET /enrollments/{id}/slots (tối đa 30 ngày), xử lý 409 SLOT_TAKEN / NO_SESSIONS_LEFT; gọi GET /sessions/{id}/cancel-preview trước khi hủy/đổi; đánh giá sao buổi COMPLETED trong 7 ngày."
        DoD       = "Test repo lỗi 409 SLOT_TAKEN & CANCEL_WINDOW_PASSED pass; widget test cảnh báo willConsume = true pass."
    }
    @{
        Code      = "MOB-09"
        Title     = "[MOB-09] LearningRepository (404 -> null) & StudentLearningTab (lộ trình ACTIVE/archived, tiến độ, phiếu đánh giá, nộp bài)"
        Owner     = "Ngô Mạnh Hùng (2380600773)"
        Keys      = @("hung")
        Milestone = $m2
        Labels    = @("mobile", "area:learning", "priority:high")
        Branch    = "feat/mobile-student-learning"
        DependsOn = "MOB-02, MOB-04"
        Reviewer  = "Nguyễn Văn Nhật"
        RefFE     = "frontend/src/lib/api/learning.ts, frontend/src/features/learning/path/StudentLearningPathPage.tsx, progress/ProgressPage.tsx, assignments/AssignmentsPage.tsx"
        Scope     = "Xây dựng LearningRepository (bắt 404 của GET /students/{id}/learning-path trả về null như learning.ts) và StudentLearningTab: lộ trình ACTIVE + archived, tiến độ & năng lực, xem phiếu đánh giá sau buổi (GET /sessions/{id}/report), danh sách bài tập và form nộp textAnswer (PUT /assignments/{id}/submission)."
        DoD       = "Test repo xử lý 404 learning-path trả null pass; widget test chặn nộp textAnswer rỗng và hiển thị lộ trình pass."
    }
    @{
        Code      = "MOB-10"
        Title     = "[MOB-10] NotificationsTab (NotificationPageResponse + badge) & ProfileTab (PATCH /me, StatementDto, GET /me/teacher, hồ sơ GV)"
        Owner     = "Nguyễn Tiến Đức (2380600542)"
        Keys      = @("duc")
        Milestone = $m2
        Labels    = @("mobile", "area:notifications", "area:profile")
        Branch    = "feat/mobile-notifications-profile"
        DependsOn = "MOB-02, MOB-05"
        Reviewer  = "Phạm Anh Duy"
        RefFE     = "frontend/src/features/notifications/NotificationBell.tsx, frontend/src/lib/api/notifications.ts, billing.ts, catalog.ts, phone.ts"
        Scope     = "Xây dựng NotificationsTab (parse NotificationPageResponse, lọc chưa đọc, đọc 1/tất cả, badge unreadCount) và ProfileTab dùng chung (PATCH /me dùng normalizePhone, đổi Sáng/Tối, đăng xuất; HV xem GET /me/teacher & StatementDto thanh toán từ GET /enrollments/{id}/payments; GV xem/sửa GET/PUT /teachers/{id}/profile & PUT /teachers/{id}/meeting-url)."
        DoD       = "Widget test badge thông báo, StatementDto & validate SĐT pass; chạy thật cho cả student1 và teacher1."
    }
    @{
        Code      = "MOB-11"
        Title     = "[MOB-11] AvailabilityRepository & TeacherAvailabilityTab (lịch rảnh tuần + ngày nghỉ ngoại lệ 409)"
        Owner     = "Nguyễn Tiến Đức (2380600542)"
        Keys      = @("duc")
        Milestone = $m2
        Labels    = @("mobile", "area:scheduling")
        Branch    = "feat/mobile-teacher-availability"
        DependsOn = "MOB-02, MOB-05"
        Reviewer  = "Nguyễn Văn Nhật"
        RefFE     = "frontend/src/features/scheduling/AvailabilityEditor.tsx, frontend/src/lib/api/scheduling.ts"
        Scope     = "Tạo mobile/lib/features/scheduling/data/availability_repository.dart và TeacherAvailabilityTab: GET/PUT /teachers/{id}/availability, thêm/xóa exceptions; khi gặp 409 EXCEPTION_OVERLAPS_SESSIONS hiển thị rõ danh sách buổi BOOKED bị trùng từ ApiError.details['sessions']."
        DoD       = "Test xử lý 409 EXCEPTION_OVERLAPS_SESSIONS kèm sessions[] pass; chạy thật trên Emulator."
    }
    @{
        Code      = "MOB-12"
        Title     = "[MOB-12] Integration Checkpoint: Ghép đủ 5 tab vào StudentShell & TeacherShell (StatefulShellRoute)"
        Owner     = "Phạm Anh Duy (2380600371)"
        Keys      = @("duy")
        Milestone = $m2
        Labels    = @("mobile", "area:core", "priority:high")
        Branch    = "feat/mobile-shell-integration"
        DependsOn = "MOB-07, MOB-08, MOB-09, MOB-10, MOB-11"
        Reviewer  = "Nguyễn Tiến Đức"
        RefFE     = "frontend/src/app/AppLayout.tsx, frontend/src/app/RequireRole.tsx"
        Scope     = "Ghép toàn bộ tab của Nhật, Hùng, Đức vào StudentShell và TeacherShell qua StatefulShellRoute.indexedStack + gắn badge thông báo chưa đọc + áp dụng PROSPECT guard giống AppLayout.tsx; xác nhận chuyển tab giữ scroll và không gọi API trùng lặp."
        DoD       = "Chạy liên thông đủ 5 tab cho cả Student và Teacher trên Emulator; flutter analyze & flutter test xanh."
    }
    @{
        Code      = "MOB-13"
        Title     = "[MOB-13] TeacherScheduleTab (lịch dạy, lọc outcomePending=true, chốt kết quả buổi & báo nghỉ)"
        Owner     = "Nguyễn Văn Nhật (2380601556)"
        Keys      = @("nhat")
        Milestone = $m2
        Labels    = @("mobile", "area:scheduling")
        Branch    = "feat/mobile-teacher-schedule"
        DependsOn = "MOB-07"
        Reviewer  = "Ngô Mạnh Hùng"
        RefFE     = "frontend/src/features/scheduling/ScheduleCalendar.tsx, SessionOutcomeDialog.tsx, SessionDetailPage.tsx"
        Scope     = "Xây dựng TeacherScheduleTab: danh sách buổi dạy, tab lọc outcomePending=true, form chốt kết quả POST /sessions/{id}/outcome (COMPLETED, STUDENT_NO_SHOW, INTERRUPTED, TEACHER_ABSENT) và báo nghỉ buổi."
        DoD       = "Unit/Widget test chốt kết quả buổi pass; chạy thật với teacher1@demo.local."
    }
    @{
        Code      = "MOB-14"
        Title     = "[MOB-14] TeacherStudentsTab (học viên, PendingReportsList, nộp phiếu teacherAssigned, chấm bài tập bước 0.5)"
        Owner     = "Ngô Mạnh Hùng (2380600773)"
        Keys      = @("hung")
        Milestone = $m2
        Labels    = @("mobile", "area:learning")
        Branch    = "feat/mobile-teacher-students-grading"
        DependsOn = "MOB-09"
        Reviewer  = "Nguyễn Tiến Đức"
        RefFE     = "frontend/src/features/learning/report/PendingReportsList.tsx, frontend/src/features/catalog/profiles/StudentsListPage.tsx, StudentProfilePage.tsx, frontend/src/features/learning/assignments/AssignmentsPage.tsx"
        Scope     = "Xây dựng TeacherStudentsTab: khu vực Phiếu đánh giá chờ nộp (PendingReportsList -> GET /session-reports?status=PENDING), danh sách học viên (GET /students), nộp phiếu PUT /sessions/{id}/report (ẩn taughtTopicIds/completedTopicIds nếu teacherAssigned == false), chấm bài POST /assignments/{id}/grade (validate bước 0.5)."
        DoD       = "Widget test rule teacherAssigned == false và validate điểm 0.5 pass; chạy thật với teacher1@demo.local."
    }
    @{
        Code      = "MOB-15"
        Title     = "[MOB-15] Module classroom (POST /sessions/{id}/join: EXTERNAL, EMBEDDED, WaitingRoom CRS-002 khi 403 ROOM_NOT_OPEN)"
        Owner     = "Phạm Anh Duy (2380600371)"
        Keys      = @("duy")
        Milestone = $m3
        Labels    = @("mobile", "area:classroom", "priority:high")
        Branch    = "feat/mobile-classroom"
        DependsOn = "MOB-12, MOB-13"
        Reviewer  = "Nguyễn Văn Nhật"
        RefFE     = "frontend/src/features/classroom/ClassroomPage.tsx, WaitingRoom.tsx, countdown.ts"
        Scope     = "Xây dựng features/classroom/ port luồng ClassroomPage.tsx & WaitingRoom.tsx (CRS-002): gọi POST /sessions/{id}/join; khi 403 ROOM_NOT_OPEN gọi GET /sessions/{id}, nếu BOOKED chưa tới giờ thì hiện Phòng chờ đếm ngược; xử lý JoinKind.EXTERNAL (url_launcher) & JoinKind.EMBEDDED (Pre-join + điểm danh); nối nút Vào lớp ở Home/Schedule HV & GV."
        DoD       = "Unit/Widget test đủ 4 kịch bản EXTERNAL, EMBEDDED, WaitingRoom 403 ROOM_NOT_OPEN (BOOKED) và lỗi khác pass."
    }
    @{
        Code      = "MOB-16"
        Title     = "[MOB-16] Bộ Widget/Integration Test mở rộng & Kịch bản QA vật lý Android Emulator (Student + Teacher)"
        Owner     = "Nguyễn Tiến Đức (2380600542)"
        Keys      = @("duc")
        Milestone = $m3
        Labels    = @("mobile", "area:qa", "priority:high")
        Branch    = "test/mobile-qa-suite"
        DependsOn = "MOB-12, MOB-13, MOB-14, MOB-15"
        Reviewer  = "Phạm Anh Duy"
        RefFE     = "docs/MOBILE_PLAN.md (Mục 8), frontend/e2e/demo.spec.ts"
        Scope     = "Bổ sung test giao cắt trong mobile/test/, chạy trọn bộ kịch bản kiểm thử vật lý mục 8.2 trong docs/MOBILE_PLAN.md trên Android Emulator với Backend local,demo-seed; mở bug report cho mọi lỗi phát hiện."
        DoD       = "Có báo cáo kết quả test chi tiết cho Student + Teacher; danh sách bug đã gán đúng người."
    }
    @{
        Code      = "MOB-17"
        Title     = "[MOB-17] Vá bug hồi quy sau QA Emulator, rà soát tiếng Việt/timezone & đạt 100% CI xanh"
        Owner     = "Cả 4 thành viên (Nguyễn Tiến Đức điều phối)"
        Keys      = @("duy", "nhat", "hung", "duc")
        Milestone = $m3
        Labels    = @("mobile", "area:qa", "priority:high")
        Branch    = "fix/mobile-qa-*"
        DependsOn = "MOB-16"
        Reviewer  = "Phạm Anh Duy & Nguyễn Tiến Đức"
        RefFE     = "frontend/src/components/useApiErrorToast.ts, frontend/src/components/StatusBadge.tsx"
        Scope     = "Mỗi thành viên vá dứt điểm các bug thuộc mảng mình phát sinh từ MOB-16, thêm regression test tương ứng và rà soát 100% text tiếng Việt, bảng màu Terracotta, StatusBadge + múi giờ."
        DoD       = "0 bug nghiêm trọng còn mở; flutter analyze & flutter test pass 100% trên CI."
    }
    @{
        Code      = "MOB-18"
        Title     = "[MOB-18] Cập nhật graphify-out (--update), Code Freeze & Diễn tập Demo E2E 2 vai trò"
        Owner     = "Phạm Anh Duy (2380600371)"
        Keys      = @("duy")
        Milestone = $m3
        Labels    = @("mobile", "area:core", "area:qa")
        Branch    = "chore/mobile-release-demo"
        DependsOn = "MOB-17"
        Reviewer  = "Nguyễn Tiến Đức"
        RefFE     = "AGENTS.md, graphify-out/GRAPH_REPORT.md"
        Scope     = "Chạy incremental graphify update theo AGENTS.md, khóa code trên main, kiểm tra lại tài khoản demo và chạy diễn tập Demo E2E cho cả Học viên và Giáo viên."
        DoD       = "CI trên main xanh 100%; kịch bản Demo chạy trơn tru trên Emulator."
    }
)

if ($DryRun) {
    Write-Host "=== DRY RUN: KemCap Mobile GitHub Setup ===" -ForegroundColor Cyan
    Write-Host "Repo: $Repo"
    Write-Host ""
    Write-Host "--- 10 LABELS ---" -ForegroundColor Yellow
    foreach ($label in $labels) {
        Write-Host ("  - {0,-18} #{1} | {2}" -f $label.Name, $label.Color, $label.Description)
    }
    Write-Host ""
    Write-Host "--- 3 MILESTONES ---" -ForegroundColor Yellow
    foreach ($ms in $milestones) {
        Write-Host ("  - {0}" -f $ms.Title)
    }
    Write-Host ""
    Write-Host "--- 18 ISSUES ---" -ForegroundColor Yellow
    foreach ($issue in $issues) {
        $assignees = @(Resolve-Assignees -Keys $issue.Keys)
        $assigneeDisplay = if ($assignees.Count -gt 0) { "@" + ($assignees -join ", @") } else { "(chưa gắn — truyền -HungUser / -DucUser)" }
        Write-Host ("  - {0} | {1} | Assignee: {2} | Branch: {3}" -f $issue.Code, $issue.Milestone.Split('—')[0].Trim(), $assigneeDisplay, $issue.Branch)
        Write-Host ("    {0}" -f $issue.Title)
    }
    Write-Host ""
    Write-Host "Dry run hoàn tất (chưa gọi API GitHub)." -ForegroundColor Green
    exit 0
}

if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
    Write-Error "Không tìm thấy GitHub CLI (gh). Vui lòng cài đặt gh CLI trước."
    exit 1
}

& gh auth status 2>$null | Out-Null
if ($LASTEXITCODE -ne 0) {
    Write-Error "Bạn chưa đăng nhập GitHub CLI. Hãy chạy 'gh auth login' trước."
    exit 1
}

Write-Host "1/3 Đang tạo hoặc cập nhật 10 Labels trên $Repo..." -ForegroundColor Cyan
foreach ($label in $labels) {
    & gh label create $label.Name --repo $Repo --color $label.Color --description $label.Description --force | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Không tạo được label $($label.Name)"
    }
}

Write-Host "2/3 Đang kiểm tra và tạo 3 Milestones trên $Repo..." -ForegroundColor Cyan
$existingMilestonesJson = & gh api "repos/$Repo/milestones?state=all&per_page=100"
if ($LASTEXITCODE -ne 0) {
    throw "Không đọc được danh sách milestones từ $Repo"
}
$existingMilestoneTitles = @()
if (-not [string]::IsNullOrWhiteSpace($existingMilestonesJson)) {
    $parsedMilestones = $existingMilestonesJson | ConvertFrom-Json
    foreach ($item in @($parsedMilestones)) {
        if ($null -ne $item -and $item.PSObject.Properties['title']) {
            $existingMilestoneTitles += $item.title
        }
    }
}

foreach ($ms in $milestones) {
    if ($existingMilestoneTitles -contains $ms.Title) {
        Write-Host "  [Skip] Milestone đã tồn tại: $($ms.Title)"
    } else {
        & gh api "repos/$Repo/milestones" -X POST -f "title=$($ms.Title)" -f "state=open" -f "description=$($ms.Description)" | Out-Null
        if ($LASTEXITCODE -ne 0) {
            throw "Không tạo được milestone $($ms.Title)"
        }
        Write-Host "  [Created] $($ms.Title)"
    }
}

Write-Host "3/3 Đang kiểm tra và tạo 18 Issues trên $Repo..." -ForegroundColor Cyan
$existingIssuesJson = & gh issue list --repo $Repo --state all --limit 200 --json title
if ($LASTEXITCODE -ne 0) {
    throw "Không đọc được danh sách issues từ $Repo"
}
$existingTitles = @()
if (-not [string]::IsNullOrWhiteSpace($existingIssuesJson)) {
    $parsedIssues = $existingIssuesJson | ConvertFrom-Json
    foreach ($item in @($parsedIssues)) {
        if ($null -ne $item -and $item.PSObject.Properties['title']) {
            $existingTitles += $item.title
        }
    }
}

foreach ($issue in $issues) {
    $prefix = "[$($issue.Code)]"
    $alreadyExists = $false
    foreach ($t in $existingTitles) {
        if ($t.StartsWith($prefix)) {
            $alreadyExists = $true
            break
        }
    }
    if ($alreadyExists) {
        Write-Host "  [Skip] Issue đã tồn tại: $($issue.Title)"
        continue
    }

    $body = @"
### Thông tin phân công
- **Mã công việc**: ``$($issue.Code)``
- **Người phụ trách**: $($issue.Owner)
- **Nhánh Git đề xuất**: ``$($issue.Branch)``
- **Phụ thuộc**: $($issue.DependsOn)
- **Người Review chính**: $($issue.Reviewer)
- **Ref FE / Graphify**: ``$($issue.RefFE)``

### Phạm vi & Yêu cầu nghiệp vụ
$($issue.Scope)

### Tiêu chí nghiệm thu (Definition of Done)
- [ ] $($issue.DoD)
- [ ] ``flutter analyze`` đạt ``No issues found!`` và ``flutter test`` pass 100%
- [ ] PR gọn (< 400 dòng), ghi ``Closes #<issue-id>`` và không có ``Co-authored-by``
"@

    $ghArgs = @(
        "issue", "create",
        "--repo", $Repo,
        "--title", $issue.Title,
        "--body", $body,
        "--milestone", $issue.Milestone
    )

    foreach ($lbl in $issue.Labels) {
        $ghArgs += @("--label", $lbl)
    }

    $assignees = @(Resolve-Assignees -Keys $issue.Keys)
    foreach ($assignee in $assignees) {
        $ghArgs += @("--assignee", $assignee)
    }

    $createdUrl = & gh @ghArgs
    if ($LASTEXITCODE -ne 0) {
        throw "Không tạo được issue $($issue.Code)"
    }
    Write-Host "  [Created] $($issue.Code) -> $createdUrl"
}

Write-Host ""
Write-Host "Hoàn tất thiết lập Labels, Milestones và Issues cho $Repo!" -ForegroundColor Green
