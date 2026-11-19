import { useQuery } from '@tanstack/react-query'
import { Link, Navigate, useSearchParams } from 'react-router'
import { authApi } from '@/lib/api/auth'
import { AuthCard } from './AuthCard'

/**
 * Bấm link trong email (002 FR-S02). Token chỉ dùng được một lần nên gọi qua `useQuery` với khóa
 * theo token: hai lần render (StrictMode) dùng chung một request, không tự gọi lại.
 */
export default function VerifyEmailPage() {
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const result = useQuery({
    queryKey: ['verify-email', token],
    queryFn: () => authApi.verifyEmail(token),
    enabled: token !== '',
    retry: false,
    staleTime: Infinity,
    gcTime: Infinity,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })

  if (result.data?.status === 'AWAITING_GUARDIAN_CONSENT') {
    return <Navigate to="/guardian-pending" replace />
  }

  if (token !== '' && result.isPending) {
    return (
      <AuthCard title="Xác thực email">
        <p className="text-sm text-muted-foreground">Đang xác thực…</p>
      </AuthCard>
    )
  }

  if (result.data?.status === 'ACTIVE') {
    return (
      <AuthCard title="Xác thực thành công">
        <p className="text-sm">Email đã được xác thực. Bạn có thể đăng nhập ngay bây giờ.</p>
        <Link
          to="/login"
          className="inline-flex h-10 w-full items-center justify-center rounded-md bg-primary px-4 text-sm font-medium text-primary-foreground hover:opacity-90"
        >
          Đăng nhập
        </Link>
      </AuthCard>
    )
  }

  return (
    <AuthCard title="Không xác thực được">
      <p className="text-sm">
        Link xác thực đã hết hạn hoặc đã được dùng. Nếu bạn vừa xin gửi lại, chỉ link trong email
        mới nhất còn hiệu lực.
      </p>
      <p className="text-center text-sm">
        <Link to="/resend-verification" className="text-primary hover:underline">
          Gửi lại email xác thực
        </Link>
      </p>
    </AuthCard>
  )
}
