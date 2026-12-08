import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import { ERROR_MESSAGES, errorMessage } from '@/components/useApiErrorToast'
import { Button } from '@/components/ui/button'
import { FieldError, Input, Label } from '@/components/ui/input'
import { authApi } from '@/lib/api/auth'
import { ApiError } from '@/lib/api/client'
import { AuthCard } from './AuthCard'

const schema = z.object({
  email: z.string().trim().min(1, 'Nhập email').email('Email không hợp lệ (ví dụ: ten@domain.com)'),
})
type FormValues = z.infer<typeof schema>

/** 429 RATE_LIMITED: thông điệp tiếng Việt kèm số phút chờ (từ `Retry-After`) — 002 NFR-SEC-05. */
function forgotErrorMessage(error: unknown): string {
  if (error instanceof ApiError && error.code === 'RATE_LIMITED') {
    const seconds = Number(error.details.retryAfterSeconds)
    if (Number.isFinite(seconds) && seconds > 0) {
      const minutes = Math.ceil(seconds / 60)
      return `Bạn thao tác quá nhiều lần. Vui lòng thử lại sau khoảng ${minutes} phút.`
    }
    return ERROR_MESSAGES.RATE_LIMITED
  }
  return errorMessage(error)
}

export default function ForgotPasswordPage() {
  const [sent, setSent] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)
  // PUB-003: kiểm định dạng ngay khi rời ô (rồi theo từng phím), không đợi bấm gửi
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({ resolver: zodResolver(schema), mode: 'onTouched' })

  const onSubmit = handleSubmit(async ({ email }) => {
    setServerError(null)
    try {
      await authApi.forgotPassword(email)
      setSent(true)
    } catch (error) {
      setServerError(forgotErrorMessage(error))
    }
  })

  return (
    <AuthCard title="Quên mật khẩu" subtitle="Nhập email để nhận link đặt lại mật khẩu">
      {sent ? (
        <p className="text-sm">
          Nếu email tồn tại trong hệ thống, bạn sẽ nhận được link đặt lại mật khẩu trong vài phút.
          Link có hiệu lực 30 phút.
        </p>
      ) : (
        <form onSubmit={onSubmit} className="space-y-4" noValidate>
          <div className="space-y-1.5">
            <Label htmlFor="email">Email</Label>
            <Input
              id="email"
              type="email"
              autoComplete="email"
              placeholder="ten@domain.com"
              aria-invalid={!!errors.email}
              aria-describedby={errors.email ? 'email-error' : undefined}
              {...register('email')}
            />
            <FieldError id="email-error" message={errors.email?.message} />
          </div>
          {serverError && (
            <p role="alert" className="text-sm text-destructive">
              {serverError}
            </p>
          )}
          <Button type="submit" className="w-full" disabled={isSubmitting}>
            Gửi link đặt lại
          </Button>
        </form>
      )}
      <p className="text-center text-sm">
        <Link to="/login" className="text-primary hover:underline">
          Quay lại đăng nhập
        </Link>
      </p>
    </AuthCard>
  )
}
