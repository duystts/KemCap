import { lazy, Suspense } from 'react'
import type { ReactNode } from 'react'
import { createBrowserRouter } from 'react-router'
import { AppLayout } from './AppLayout'
import { HomeRedirect, RequireRole } from './RequireRole'

// Route lazy để giảm bundle ban đầu (NFR-PERF-07)
const LoginPage = lazy(() => import('@/features/auth/LoginPage'))
const AcceptInvitePage = lazy(() => import('@/features/auth/AcceptInvitePage'))
const ForgotPasswordPage = lazy(() => import('@/features/auth/ForgotPasswordPage'))
const ResetPasswordPage = lazy(() => import('@/features/auth/ResetPasswordPage'))
const PolicyPage = lazy(() => import('@/features/auth/PolicyPage'))
// export để nhánh khác bỏ trang giữ chỗ cuối cùng không làm lỗi noUnusedLocals; xóa khi hết dùng
export const PlaceholderPage = lazy(() => import('./PlaceholderPage'))

// Scheduling & Video features (U3)
const AvailabilityEditor = lazy(() => import('@/features/scheduling/AvailabilityEditor'))
const BookSessionPage = lazy(() => import('@/features/scheduling/BookSessionPage'))
const loadScheduleCalendar = () => import('@/features/scheduling/ScheduleCalendar')
const ScheduleCalendar = lazy(loadScheduleCalendar)
const SessionDetailPage = lazy(() => import('@/features/scheduling/SessionDetailPage'))
const ClassroomPage = lazy(() => import('@/features/classroom/ClassroomPage'))

// User Management, Catalog & Profiles (U2)
const UsersPage = lazy(() => import('@/features/admin/users/UsersPage'))
const CoursesPage = lazy(() => import('@/features/catalog/courses/CoursesPage'))
const PackagesPage = lazy(() => import('@/features/catalog/packages/PackagesPage'))
const StudentsListPage = lazy(() => import('@/features/catalog/profiles/StudentsListPage'))
const StudentProfilePage = lazy(() => import('@/features/catalog/profiles/StudentProfilePage'))
const TeacherProfilePage = lazy(() => import('@/features/catalog/profiles/TeacherProfilePage'))
const EnrollmentDetailPage = lazy(
  () => import('@/features/catalog/enrollments/EnrollmentDetailPage'),
)
const StudentPackagesPage = lazy(() => import('@/features/catalog/enrollments/StudentPackagesPage'))
const DataSubjectRequestsPage = lazy(
  () => import('@/features/admin/privacy/DataSubjectRequestsPage'),
)
const PersonalDataSummaryPage = lazy(
  () => import('@/features/admin/privacy/PersonalDataSummaryPage'),
)
const ProgressPage = lazy(() => import('@/features/learning/progress/ProgressPage'))
const ReceivablesPage = lazy(() => import('@/features/billing/ReceivablesPage'))
const DashboardPage = lazy(() => import('@/features/admin/dashboard/DashboardPage'))

// Learning & Proficiency (U4)
const loadStudentLearningPath = () => import('@/features/learning/path/StudentLearningPathPage')
const StudentLearningPathPage = lazy(loadStudentLearningPath)
const TeacherHomePage = lazy(() => import('@/features/learning/report/TeacherHomePage'))
const StudentHomePage = lazy(() => import('@/features/learning/feedback/StudentHomePage'))
const AssignmentsPage = lazy(() => import('@/features/learning/assignments/AssignmentsPage'))
const AccountProfilePage = lazy(() => import('@/features/profile/AccountProfilePage'))
const LandingPage = lazy(() => import('@/features/public/LandingPage'))

// 002 — tự đăng ký, test thử trình độ, bài kiểm tra. Mỗi trang là chunk lazy riêng; trình soạn
// chỉ nằm trong chunk của nó (NFR-PERF-08). Unit sau chỉ thay nội dung tệp trang.
const RegisterPage = lazy(() => import('@/features/auth/RegisterPage'))
const RegisterSentPage = lazy(() => import('@/features/auth/RegisterSentPage'))
const VerifyEmailPage = lazy(() => import('@/features/auth/VerifyEmailPage'))
const GuardianPendingPage = lazy(() => import('@/features/auth/GuardianPendingPage'))
const ResendVerificationPage = lazy(() => import('@/features/auth/ResendVerificationPage'))
const ProspectHome = lazy(() => import('@/features/prospect/ProspectHome'))
const OfferingsPage = lazy(() => import('@/features/prospect/OfferingsPage'))
const ConsultationPage = lazy(() => import('@/features/prospect/ConsultationPage'))
const TestLibraryPage = lazy(() => import('@/features/tests/authoring/TestLibraryPage'))
const TestEditorPage = lazy(() => import('@/features/tests/authoring/TestEditorPage'))
const TestPreviewPage = lazy(() => import('@/features/tests/authoring/PreviewPage'))
const PlacementPage = lazy(() => import('@/features/tests/taking/PlacementPage'))
const AttemptPage = lazy(() => import('@/features/tests/taking/AttemptPage'))
const ResultPage = lazy(() => import('@/features/tests/taking/ResultPage'))
const GradingQueuePage = lazy(() => import('@/features/tests/grading/GradingQueuePage'))
const GradeAttemptPage = lazy(() => import('@/features/tests/grading/GradeAttemptPage'))
const MyAssignedTestsPage = lazy(() => import('@/features/tests/assignment/MyAssignedTestsPage'))
const PlacementSettingPage = lazy(() => import('@/features/admin/placement/PlacementSettingPage'))
const VideoSettingPage = lazy(() => import('@/features/admin/video/VideoSettingPage'))
const TopicsPage = lazy(() => import('@/features/admin/tests/TopicsPage'))
const ConsultationsPage = lazy(() => import('@/features/admin/consultations/ConsultationsPage'))
const AiAssistantPage = lazy(() => import('@/features/ai/AiAssistantPage'))
const AdminAiKnowledgePage = lazy(() => import('@/features/ai/AdminAiKnowledgePage'))

function page(node: ReactNode) {
  return <Suspense fallback={<div className="p-8 text-sm">Đang tải…</div>}>{node}</Suspense>
}

/**
 * Trang nặng mở thẳng bằng URL (tải lại, link trong email): tải code trang ngay lúc khởi động, song
 * song với refresh → /me → student-status, thay vì đợi RequireRole xong mới tải (T143, LCP mobile).
 */
const PRELOAD_ON_ENTRY: [RegExp, () => Promise<unknown>][] = [
  [/^\/(student|teacher|admin)\/schedule\/?$/, loadScheduleCalendar],
  [/^\/student\/learning-path\/?$/, loadStudentLearningPath],
]
if (typeof window !== 'undefined') {
  PRELOAD_ON_ENTRY.find(([path]) => path.test(window.location.pathname))?.[1]()
}

export const router = createBrowserRouter([
  { path: '/', element: page(<LandingPage />) },
  { path: '/login', element: page(<LoginPage />) },
  { path: '/accept-invite', element: page(<AcceptInvitePage />) },
  { path: '/forgot-password', element: page(<ForgotPasswordPage />) },
  { path: '/reset-password', element: page(<ResetPasswordPage />) },
  { path: '/policy', element: page(<PolicyPage />) },
  { path: '/register', element: page(<RegisterPage />) },
  { path: '/register/sent', element: page(<RegisterSentPage />) },
  { path: '/verify-email', element: page(<VerifyEmailPage />) },
  { path: '/guardian-pending', element: page(<GuardianPendingPage />) },
  { path: '/resend-verification', element: page(<ResendVerificationPage />) },
  {
    element: <RequireRole roles={['ADMIN']} />,
    children: [
      {
        path: '/admin',
        element: <AppLayout />,
        children: [
          { index: true, element: page(<DashboardPage />) },
          { path: 'users', element: page(<UsersPage />) },
          { path: 'students', element: page(<StudentsListPage />) },
          { path: 'students/:id', element: page(<StudentProfilePage />) },
          { path: 'students/:id/book', element: page(<BookSessionPage />) },
          { path: 'teachers/:id', element: page(<TeacherProfilePage />) },
          { path: 'courses', element: page(<CoursesPage />) },
          { path: 'packages', element: page(<PackagesPage />) },
          { path: 'enrollments/:id', element: page(<EnrollmentDetailPage />) },
          { path: 'schedule', element: page(<ScheduleCalendar />) },
          { path: 'billing', element: page(<ReceivablesPage />) },
          { path: 'privacy', element: page(<DataSubjectRequestsPage />) },
          { path: 'privacy/students/:id', element: page(<PersonalDataSummaryPage />) },
          { path: 'tests', element: page(<TestLibraryPage />) },
          { path: 'tests/:id/edit', element: page(<TestEditorPage />) },
          { path: 'tests/:id/preview', element: page(<TestPreviewPage />) },
          { path: 'test-topics', element: page(<TopicsPage />) },
          { path: 'placement', element: page(<PlacementSettingPage />) },
          { path: 'video-setting', element: page(<VideoSettingPage />) },
          { path: 'consultations', element: page(<ConsultationsPage />) },
          { path: 'grading', element: page(<GradingQueuePage />) },
          { path: 'grading/:attemptId', element: page(<GradeAttemptPage />) },
          { path: 'ai-knowledge', element: page(<AdminAiKnowledgePage />) },
        ],
      },
    ],
  },
  {
    element: <RequireRole roles={['TEACHER']} />,
    children: [
      {
        path: '/teacher',
        element: <AppLayout />,
        children: [
          { index: true, element: page(<TeacherHomePage />) },
          { path: 'schedule', element: page(<ScheduleCalendar />) },
          { path: 'availability', element: page(<AvailabilityEditor />) },
          { path: 'students', element: page(<StudentsListPage />) },
          { path: 'students/:id', element: page(<StudentProfilePage />) },
          { path: 'profile', element: page(<TeacherProfilePage />) },
          { path: 'assignments', element: page(<AssignmentsPage />) },
          { path: 'tests', element: page(<TestLibraryPage />) },
          { path: 'tests/:id/edit', element: page(<TestEditorPage />) },
          { path: 'tests/:id/preview', element: page(<TestPreviewPage />) },
          { path: 'grading', element: page(<GradingQueuePage />) },
          { path: 'grading/:attemptId', element: page(<GradeAttemptPage />) },
        ],
      },
    ],
  },
  {
    element: <RequireRole roles={['STUDENT']} />,
    children: [
      {
        path: '/student',
        element: <AppLayout />,
        children: [
          { index: true, element: page(<StudentHomePage />) },
          { path: 'book', element: page(<BookSessionPage />) },
          { path: 'schedule', element: page(<ScheduleCalendar />) },
          { path: 'learning-path', element: page(<StudentLearningPathPage />) },
          { path: 'assignments', element: page(<AssignmentsPage />) },
          { path: 'progress', element: page(<ProgressPage />) },
          { path: 'packages', element: page(<StudentPackagesPage />) },
          { path: 'welcome', element: page(<ProspectHome />) },
          { path: 'placement', element: page(<PlacementPage />) },
          { path: 'attempts/:id', element: page(<AttemptPage />) },
          { path: 'attempts/:id/result', element: page(<ResultPage />) },
          { path: 'offerings', element: page(<OfferingsPage />) },
          { path: 'consultation', element: page(<ConsultationPage />) },
          { path: 'tests', element: page(<MyAssignedTestsPage />) },
          { path: 'ai-assistant', element: page(<AiAssistantPage />) },
        ],
      },
    ],
  },
  // Hồ sơ tài khoản chung cho mọi vai trò, Chi tiết buổi học & Lớp học trực tuyến WebRTC
  {
    element: <RequireRole roles={['ADMIN', 'TEACHER', 'STUDENT']} />,
    children: [
      {
        path: '/profile',
        element: <AppLayout />,
        children: [{ index: true, element: page(<AccountProfilePage />) }],
      },
      {
        path: '/sessions/:id',
        element: <AppLayout />,
        children: [{ index: true, element: page(<SessionDetailPage />) }],
      },
      {
        path: '/sessions/:id/classroom',
        element: page(<ClassroomPage />),
      },
    ],
  },
  { path: '*', element: <HomeRedirect /> },
])
