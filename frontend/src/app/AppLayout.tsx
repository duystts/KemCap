import { useQuery } from '@tanstack/react-query'
import { Link, NavLink, Outlet } from 'react-router'
import { Button } from '@/components/ui/button'
import { AiChatWidget } from '@/features/ai/AiChatWidget'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { getStudentStatus } from '@/lib/api/catalog'
import type { Role } from '@/lib/api/types'
import { cn } from '@/lib/utils'
import { useAuth } from './AuthProvider'
import { ThemeSelect } from './ThemeSelect'

interface NavItem {
  to: string
  label: string
  /** Chỉ dùng cho học viên: mục hiện với học viên tiềm năng (chưa có ghi danh nào, FR-S05, M-14). */
  prospect?: boolean
  /** Chỉ hiện với học viên tiềm năng. */
  onlyProspect?: boolean
}

// Mục menu theo vai trò; các unit sau thêm route tương ứng.
const NAV: Record<Role, NavItem[]> = {
  ADMIN: [
    { to: '/admin', label: 'Tổng quan' },
    { to: '/admin/users', label: 'Người dùng' },
    { to: '/admin/students', label: 'Học viên' },
    { to: '/admin/courses', label: 'Khóa học & gói' },
    { to: '/admin/schedule', label: 'Lịch học' },
    { to: '/admin/billing', label: 'Học phí' },
    { to: '/admin/tests', label: 'Bài kiểm tra' },
    { to: '/admin/test-topics', label: 'Chủ đề câu hỏi' },
    { to: '/admin/grading', label: 'Chấm bài' },
    { to: '/admin/placement', label: 'Test đầu vào' },
    { to: '/admin/video-setting', label: 'Phòng học video' },
    { to: '/admin/consultations', label: 'Yêu cầu tư vấn' },
    { to: '/admin/privacy', label: 'Dữ liệu cá nhân' },
    { to: '/admin/ai-knowledge', label: 'Kiến thức AI (RAG)' },
  ],
  TEACHER: [
    { to: '/teacher', label: 'Trang chủ' },
    { to: '/teacher/schedule', label: 'Lịch dạy' },
    { to: '/teacher/availability', label: 'Lịch rảnh' },
    { to: '/teacher/students', label: 'Học viên của tôi' },
    { to: '/teacher/assignments', label: 'Bài tập' },
    { to: '/teacher/tests', label: 'Bài kiểm tra' },
    { to: '/teacher/grading', label: 'Chấm bài' },
    { to: '/teacher/profile', label: 'Hồ sơ & Link phòng học' },
  ],
  STUDENT: [
    { to: '/student/welcome', label: 'Trang chào', prospect: true, onlyProspect: true },
    { to: '/student', label: 'Trang chủ', prospect: false },
    { to: '/student/book', label: 'Đặt lịch', prospect: false },
    { to: '/student/schedule', label: 'Lịch học', prospect: false },
    { to: '/student/learning-path', label: 'Lộ trình', prospect: false },
    { to: '/student/assignments', label: 'Bài tập', prospect: false },
    { to: '/student/progress', label: 'Tiến bộ', prospect: false },
    { to: '/student/placement', label: 'Test thử trình độ', prospect: true },
    { to: '/student/tests', label: 'Bài kiểm tra được giao', prospect: true },
    { to: '/student/offerings', label: 'Gói mở bán', prospect: true },
    { to: '/student/consultation', label: 'Tư vấn', prospect: true },
    { to: '/student/packages', label: 'Gói học', prospect: true },
    { to: '/student/ai-assistant', label: 'Trợ lý AI', prospect: true },
  ],
}

/**
 * Lọc menu học viên theo `GET /me/student-status`: học viên tiềm năng chỉ thấy mục có `prospect`;
 * chưa biết trạng thái (đang tải, lỗi) thì giữ menu thường.
 */
function visibleNav(items: NavItem[], prospect: boolean | undefined): NavItem[] {
  if (prospect === true) return items.filter((item) => item.prospect)
  return items.filter((item) => !item.onlyProspect)
}

const ROLE_LABEL: Record<Role, string> = {
  ADMIN: 'Giáo vụ',
  TEACHER: 'Giáo viên',
  STUDENT: 'Học viên',
}

export function AppLayout() {
  const { me, logout } = useAuth()
  const isStudent = me?.role === 'STUDENT'
  const { data: studentStatus } = useQuery({
    queryKey: ['student-status'],
    queryFn: getStudentStatus,
    enabled: isStudent,
    retry: false,
  })
  if (!me) return null
  const nav = isStudent ? visibleNav(NAV.STUDENT, studentStatus?.prospect) : NAV[me.role]
  return (
    <div className="flex min-h-full flex-col md:flex-row">
      {/* Màn rộng: menu đứng yên khi cuộn trang, tự cuộn riêng nếu dài hơn màn hình */}
      <aside className="border-b border-border bg-muted md:sticky md:top-0 md:h-screen md:w-60 md:shrink-0 md:self-start md:overflow-y-auto md:border-b-0 md:border-r print:hidden">
        <div className="px-4 py-4">
          <p className="text-base font-semibold">English 1-1</p>
          <p className="text-xs text-muted-foreground">{ROLE_LABEL[me.role]}</p>
        </div>
        <nav className="flex gap-1 overflow-x-auto px-2 pb-2 md:flex-col md:pb-4">
          {nav.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to.split('/').length === 2}
              className={({ isActive }) =>
                cn(
                  'whitespace-nowrap rounded-md px-3 py-2 text-sm',
                  isActive ? 'bg-white font-medium text-primary shadow-sm' : 'hover:bg-white/60',
                )
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      </aside>
      <div className="flex flex-1 flex-col">
        <header className="flex items-center justify-end gap-3 border-b border-border px-4 py-3 print:hidden">
          <ThemeSelect />
          <NotificationBell />
          <Link
            to="/profile"
            title="Tài khoản & Hồ sơ cá nhân"
            className="min-w-0 truncate rounded-md px-2 py-1 text-sm font-medium text-foreground transition-colors hover:bg-muted hover:text-primary"
          >
            {me.fullName}
          </Link>
          <Button
            variant="ghost"
            size="sm"
            className="shrink-0"
            onClick={() => void logout()}
            aria-label="Đăng xuất"
          >
            Đăng xuất
          </Button>
        </header>
        <main className="flex-1 p-4 md:p-6 print:p-0">
          <Outlet />
        </main>
      </div>
      <AiChatWidget />
    </div>
  )
}
