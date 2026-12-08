import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { z } from 'zod'
import { useAuth } from '@/app/AuthProvider'
import { HOME_BY_ROLE } from '@/app/RequireRole'
import { safeRedirect } from '@/app/loginRedirect'
import { Button } from '@/components/ui/button'
import { ERROR_MESSAGES } from '@/components/useApiErrorToast'
import { FieldError, Input, Label } from '@/components/ui/input'
import { authApi } from '@/lib/api/auth'
import { ApiError } from '@/lib/api/client'
import { AuthCard } from './AuthCard'
import { signupErrorMessage } from './signupErrors'

const schema = z.object({
  email: z.string().trim().min(1, 'Nhập email').email('Email không hợp lệ'),
  password: z.string().min(1, 'Nhập mật khẩu'),
})
type FormValues = z.infer<typeof schema>

export default function LoginPage() {
  const { status, me, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [serverError, setServerError] = useState<string | null>(null)
  /** 002: email của tài khoản tự đăng ký chưa xác thực, để gửi lại link. */
  const [unverifiedEmail, setUnverifiedEmail] = useState<string | null>(null)
  const [resendNote, setResendNote] = useState<string | null>(null)
  const [resending, setResending] = useState(false)
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  // PUB-004: ưu tiên ?redirect= trên URL, rồi tới state của RequireRole; chỉ nhận đường dẫn nội bộ
  const redirectTarget =
    safeRedirect(new URLSearchParams(location.search).get('redirect')) ??
    safeRedirect((location.state as { from?: string } | null)?.from)

  if (status === 'authenticated' && me)
    return <Navigate to={redirectTarget ?? HOME_BY_ROLE[me.role]} replace />

  const onSubmit = handleSubmit(async (values) => {
    setServerError(null)
    setUnverifiedEmail(null)
    setResendNote(null)
    try {
      const current = await login(values.email, values.password)
      navigate(redirectTarget ?? HOME_BY_ROLE[current.role], { replace: true })
    } catch (error) {
      if (error instanceof ApiError && error.code === 'GUARDIAN_CONSENT_PENDING') {
        navigate('/guardian-pending')
        return
      }
      // CRS-001: đúng mật khẩu nhưng tài khoản bị giáo vụ ngừng → nói rõ, không để tưởng gõ sai
      if (error instanceof ApiError && error.code === 'ACCOUNT_DEACTIVATED') {
        setServerError(ERROR_MESSAGES.ACCOUNT_DEACTIVATED)
        return
      }
      if (error instanceof ApiError && error.code === 'EMAIL_NOT_VERIFIED') {
        setUnverifiedEmail(values.email)
      }
      setServerError(signupErrorMessage(error))
    }
  })

  const resendVerification = async () => {
    if (!unverifiedEmail) return
    setResending(true)
    setResendNote(null)
    try {
      await authApi.resendVerification(unverifiedEmail)
      setResendNote('Đã gửi lại email xác thực. Hãy kiểm tra hộp thư, kể cả thư mục Thư rác.')
    } catch (error) {
      setResendNote(signupErrorMessage(error))
    } finally {
      setResending(false)
    }
  }

  return (
    <AuthCard title="Đăng nhập" subtitle="Dành cho giáo vụ, giáo viên và học viên">
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        <div className="space-y-1.5">
          <Label htmlFor="email">Email</Label>
          <Input
            id="email"
            type="email"
            autoComplete="email"
            aria-invalid={!!errors.email}
            {...register('email')}
          />
          <FieldError message={errors.email?.message} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="password">Mật khẩu</Label>
          <Input
            id="password"
            type="password"
            autoComplete="current-password"
            aria-invalid={!!errors.password}
            {...register('password')}
          />
          <FieldError message={errors.password?.message} />
        </div>
        {serverError && (
          <p role="alert" className="rounded-md bg-red-50 p-3 text-sm text-destructive">
            {serverError}
          </p>
        )}
        {unverifiedEmail && (
          <div className="space-y-2">
            <Button
              type="button"
              variant="outline"
              className="w-full"
              disabled={resending}
              onClick={resendVerification}
            >
              Gửi lại email xác thực
            </Button>
            {resendNote && (
              <p role="status" className="text-sm">
                {resendNote}
              </p>
            )}
          </div>
        )}
        <Button type="submit" className="w-full" disabled={isSubmitting}>
          {isSubmitting ? 'Đang đăng nhập…' : 'Đăng nhập'}
        </Button>
        <p className="flex justify-center gap-4 text-sm">
          <Link to="/forgot-password" className="text-primary hover:underline">
            Quên mật khẩu?
          </Link>
          <Link to="/register" className="text-primary hover:underline">
            Đăng ký
          </Link>
        </p>
      </form>
    </AuthCard>
  )
}
