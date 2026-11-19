import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { FieldError, Input, Label } from '@/components/ui/input'
import { authApi } from '@/lib/api/auth'
import { ApiError } from '@/lib/api/client'
import { AuthCard, passwordSchema } from './AuthCard'
import { PolicyLink } from './PolicyLink'
import { signupErrorMessage } from './signupErrors'

const PHONE_PATTERN = /^(0|\+84)\d{9,10}$/

function todayIso() {
  const now = new Date()
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 10)
}

const schema = z.object({
  fullName: z.string().trim().min(1, 'Nhập họ và tên').max(150, 'Họ tên tối đa 150 ký tự'),
  email: z.string().trim().min(1, 'Nhập email').email('Email không hợp lệ'),
  dateOfBirth: z
    .string()
    .min(1, 'Nhập ngày sinh')
    .refine((v) => v < todayIso(), 'Ngày sinh phải trước hôm nay'),
  password: passwordSchema,
  phone: z
    .string()
    .transform((v) => v.replace(/[\s.-]/g, ''))
    .refine(
      (v) => v === '' || PHONE_PATTERN.test(v),
      'Số điện thoại gồm 10–11 chữ số, bắt đầu bằng 0 hoặc +84',
    ),
  accepted: z.boolean().refine((v) => v, 'Bạn cần đồng ý điều khoản và chính sách dữ liệu'),
})
type FormInput = z.input<typeof schema>
type FormValues = z.output<typeof schema>

const FIELDS = ['fullName', 'email', 'dateOfBirth', 'password', 'phone'] as const

/** Tự đăng ký (002 FR-S01, NFR-UX-02): 4 trường bắt buộc, SĐT tùy chọn, một ô đồng ý. */
export default function RegisterPage() {
  const navigate = useNavigate()
  const [serverError, setServerError] = useState<string | null>(null)
  const policy = useQuery({ queryKey: ['auth-policy'], queryFn: () => authApi.policy() })
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<FormInput, unknown, FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      fullName: '',
      email: '',
      dateOfBirth: '',
      password: '',
      phone: '',
      accepted: false,
    },
  })

  const onSubmit = handleSubmit(async (values) => {
    setServerError(null)
    try {
      const version =
        policy.data?.currentPolicyVersion ?? (await authApi.policy()).currentPolicyVersion
      await authApi.register({
        fullName: values.fullName,
        email: values.email,
        dateOfBirth: values.dateOfBirth,
        password: values.password,
        ...(values.phone ? { phone: values.phone } : {}),
        acceptedPolicyVersion: version,
        timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      })
      navigate('/register/sent', { state: { email: values.email } })
    } catch (error) {
      if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
        let mapped = false
        for (const e of error.errors) {
          const field = FIELDS.find((f) => f === e.field)
          if (field) {
            setError(field, { message: e.message })
            mapped = true
          }
        }
        if (mapped) return
      }
      setServerError(signupErrorMessage(error))
    }
  })

  return (
    <AuthCard title="Đăng ký tài khoản" subtitle="Tạo tài khoản học viên để làm test thử trình độ">
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        <div className="space-y-1.5">
          <Label htmlFor="fullName">Họ và tên</Label>
          <Input
            id="fullName"
            autoComplete="name"
            aria-invalid={!!errors.fullName}
            {...register('fullName')}
          />
          <FieldError message={errors.fullName?.message} />
        </div>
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
          <Label htmlFor="dateOfBirth">Ngày sinh</Label>
          <Input
            id="dateOfBirth"
            type="date"
            max={todayIso()}
            aria-invalid={!!errors.dateOfBirth}
            {...register('dateOfBirth')}
          />
          <FieldError message={errors.dateOfBirth?.message} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="password">Mật khẩu</Label>
          <Input
            id="password"
            type="password"
            autoComplete="new-password"
            aria-invalid={!!errors.password}
            {...register('password')}
          />
          <FieldError message={errors.password?.message} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="phone">Số điện thoại (không bắt buộc)</Label>
          <Input
            id="phone"
            type="tel"
            autoComplete="tel"
            aria-invalid={!!errors.phone}
            {...register('phone')}
          />
          <FieldError message={errors.phone?.message} />
        </div>
        <div className="space-y-1.5">
          <label className="flex items-start gap-2 text-sm">
            <input type="checkbox" className="mt-1" {...register('accepted')} />
            <span>
              Tôi đồng ý với <PolicyLink>điều khoản và chính sách dữ liệu</PolicyLink> của trung
              tâm.
            </span>
          </label>
          <FieldError message={errors.accepted?.message} />
        </div>
        {serverError && (
          <p role="alert" className="rounded-md bg-red-50 p-3 text-sm text-destructive">
            {serverError}
          </p>
        )}
        <Button type="submit" className="w-full" disabled={isSubmitting}>
          Đăng ký
        </Button>
        <p className="text-center text-sm">
          Đã có tài khoản?{' '}
          <Link to="/login" className="text-primary hover:underline">
            Đăng nhập
          </Link>
        </p>
      </form>
    </AuthCard>
  )
}
