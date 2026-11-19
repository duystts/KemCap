import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { FieldError, Input, Label } from '@/components/ui/input'
import { authApi } from '@/lib/api/auth'
import { AuthCard } from './AuthCard'
import { signupErrorMessage } from './signupErrors'

const schema = z.object({
  email: z.string().trim().min(1, 'Nhập email').email('Email không hợp lệ'),
})
type FormValues = z.infer<typeof schema>

/** Gửi lại link xác thực (002 FR-S02); không cho biết email có tồn tại hay không. */
export default function ResendVerificationPage() {
  const [sent, setSent] = useState(false)
  const [serverError, setServerError] = useState<string | null>(null)
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({ resolver: zodResolver(schema) })

  const onSubmit = handleSubmit(async ({ email }) => {
    setServerError(null)
    try {
      await authApi.resendVerification(email)
      setSent(true)
    } catch (error) {
      setServerError(signupErrorMessage(error))
    }
  })

  return (
    <AuthCard title="Gửi lại email xác thực" subtitle="Nhập email bạn đã dùng để đăng ký">
      {sent ? (
        <p className="text-sm">
          Nếu email này đang chờ xác thực, bạn sẽ nhận được link mới trong vài phút. Link cũ không
          còn dùng được. Nhớ kiểm tra cả thư mục Thư rác.
        </p>
      ) : (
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
          {serverError && (
            <p role="alert" className="text-sm text-destructive">
              {serverError}
            </p>
          )}
          <Button type="submit" className="w-full" disabled={isSubmitting}>
            Gửi lại link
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
