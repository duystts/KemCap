import { useQuery } from '@tanstack/react-query'
import { Navigate, Outlet, useLocation } from 'react-router'
import type { Role } from '@/lib/api/types'
import { getStudentStatus } from '@/lib/api/catalog'
import { ConsentGatePage } from '@/features/auth/ConsentGatePage'
import { useAuth } from './AuthProvider'
import { loginPath } from './loginRedirect'

export const HOME_BY_ROLE: Record<Role, string> = {
  ADMIN: '/admin',
  TEACHER: '/teacher',
  STUDENT: '/student',
}

export const PROSPECT_HOME = '/student/welcome'

/**
 * Trang học viên tiềm năng được mở (002 FR-S05): trang chào, test thử, làm bài, gói mở bán, tư vấn,
 * bài được giao, gói học, thông báo, hồ sơ. Trang khác (trang chủ học, đặt lịch…) chuyển về trang
 * chào; backend vẫn là lớp chặn thật.
 */
const PROSPECT_ALLOWED = [
  'welcome',
  'placement',
  'attempts',
  'offerings',
  'consultation',
  'tests',
  'packages',
  'notifications',
  'profile',
  'ai-assistant',
]

function prospectMayOpen(pathname: string): boolean {
  if (!pathname.startsWith('/student')) return true
  const first = pathname.replace(/^\/student\/?/, '').split('/')[0]
  return PROSPECT_ALLOWED.includes(first)
}

/** Chặn route theo vai trò (chỉ là lớp giao diện; backend mới là lớp bảo vệ — constitution V). */
export function RequireRole({ roles }: { roles: Role[] }) {
  const { status, me } = useAuth()
  const location = useLocation()
  const isStudent = status === 'authenticated' && me?.role === 'STUDENT'
  // cùng khóa với menu ở AppLayout nên chỉ gọi một lần
  const studentStatus = useQuery({
    queryKey: ['student-status'],
    queryFn: getStudentStatus,
    enabled: isStudent,
    retry: false,
  })

  if (status === 'loading') {
    return <div className="p-8 text-sm text-muted-foreground">Đang tải…</div>
  }
  if (status === 'anonymous' || !me) {
    // PUB-004: đích quay lại nằm trên URL để tải lại trang đăng nhập vẫn giữ được
    return (
      <Navigate
        to={loginPath(location.pathname + location.search)}
        replace
        state={{ from: location.pathname }}
      />
    )
  }
  if (me.consentRequired) {
    return <ConsentGatePage />
  }
  if (!roles.includes(me.role)) {
    return <Navigate to={HOME_BY_ROLE[me.role]} replace />
  }
  if (isStudent && studentStatus.isPending) {
    return <div className="p-8 text-sm text-muted-foreground">Đang tải…</div>
  }
  if (isStudent && studentStatus.data?.prospect && !prospectMayOpen(location.pathname)) {
    return <Navigate to={PROSPECT_HOME} replace />
  }
  return <Outlet />
}

export function HomeRedirect() {
  const { status, me } = useAuth()
  if (status === 'loading') return null
  if (!me) return <Navigate to="/login" replace />
  return <Navigate to={HOME_BY_ROLE[me.role]} replace />
}
