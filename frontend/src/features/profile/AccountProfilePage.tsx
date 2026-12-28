import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useMemo, useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import { toast } from 'sonner'
import { z } from 'zod'
import { useAuth } from '@/app/AuthProvider'
import { StatusBadge } from '@/components/StatusBadge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { FieldError, Input, Label } from '@/components/ui/input'
import { useApiErrorToast } from '@/components/useApiErrorToast'
import { passwordSchema } from '@/features/auth/AuthCard'
import { authApi } from '@/lib/api/auth'
import { ApiError } from '@/lib/api/client'
import type { Role } from '@/lib/api/types'
import { normalizePhone, PHONE_ERROR, PHONE_PATTERN } from '@/lib/phone'
import { utcOffsetLabel } from '@/lib/timeZone'

const ROLE_LABEL: Record<Role, string> = {
  ADMIN: 'Giáo vụ',
  TEACHER: 'Giáo viên',
  STUDENT: 'Học viên',
}

const COMMON_TIMEZONES = [
  'Asia/Ho_Chi_Minh',
  'Asia/Bangkok',
  'Asia/Singapore',
  'Asia/Tokyo',
  'Asia/Seoul',
  'Asia/Shanghai',
  'Australia/Sydney',
  'Europe/London',
  'Europe/Paris',
  'Europe/Berlin',
  'America/New_York',
  'America/Chicago',
  'America/Los_Angeles',
  'UTC',
]

const profileSchema = z.object({
  fullName: z.string().trim().min(1, 'Nhập họ và tên').max(150, 'Họ tên tối đa 150 ký tự'),
  phone: z
    .string()
    .transform(normalizePhone)
    .refine((v) => v === '' || PHONE_PATTERN.test(v), PHONE_ERROR),
  timezone: z.string().min(1, 'Chọn múi giờ'),
})

type ProfileFormInput = z.input<typeof profileSchema>
type ProfileFormValues = z.output<typeof profileSchema>

const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Nhập mật khẩu hiện tại'),
    newPassword: passwordSchema,
    confirmPassword: z.string().min(1, 'Nhập lại mật khẩu mới'),
  })
  .refine((v) => v.newPassword === v.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu nhập lại không khớp',
  })

type ChangePasswordValues = z.infer<typeof changePasswordSchema>

function formatNowInTimezone(timeZone: string, at: Date): string {
  try {
    return new Intl.DateTimeFormat('vi-VN', {
      dateStyle: 'full',
      timeStyle: 'short',
      timeZone,
    }).format(at)
  } catch {
    return timeZone
  }
}

/** Trang Tài khoản / Hồ sơ cá nhân dùng chung cho mọi vai trò: sửa tên, SĐT, múi giờ và đổi mật khẩu. */
export default function AccountProfilePage() {
  const { me, reloadMe } = useAuth()
  const showError = useApiErrorToast()
  const [now] = useState(() => new Date())
  const browserTz = useMemo(() => Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC', [])

  const timezoneOptions = useMemo(() => {
    const set = new Set<string>(COMMON_TIMEZONES)
    if (me?.timezone) set.add(me.timezone)
    if (browserTz) set.add(browserTz)
    return Array.from(set)
  }, [me?.timezone, browserTz])

  const profileForm = useForm<ProfileFormInput, unknown, ProfileFormValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: {
      fullName: me?.fullName ?? '',
      phone: me?.phone ?? '',
      timezone: me?.timezone ?? 'Asia/Ho_Chi_Minh',
    },
  })

  useEffect(() => {
    if (me) {
      profileForm.reset({
        fullName: me.fullName,
        phone: me.phone ?? '',
        timezone: me.timezone,
      })
    }
  }, [me, profileForm])

  const passwordForm = useForm<ChangePasswordValues>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: {
      currentPassword: '',
      newPassword: '',
      confirmPassword: '',
    },
  })

  if (!me) return null

  const selectedTimezone = profileForm.watch('timezone') || me.timezone

  const onSaveProfile = profileForm.handleSubmit(async (values) => {
    try {
      await authApi.updateMe({
        fullName: values.fullName,
        phone: values.phone,
        timezone: values.timezone,
      })
      await reloadMe()
      toast.success('Đã cập nhật thông tin tài khoản.')
    } catch (error) {
      if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
        let mapped = false
        for (const e of error.errors) {
          if (e.field === 'fullName' || e.field === 'phone' || e.field === 'timezone') {
            profileForm.setError(e.field, { message: e.message })
            mapped = true
          }
        }
        if (mapped) return
      }
      showError(error)
    }
  })

  const onChangePassword = passwordForm.handleSubmit(async (values) => {
    try {
      await authApi.changePassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      })
      passwordForm.reset()
      toast.success('Đã đổi mật khẩu thành công.')
    } catch (error) {
      if (error instanceof ApiError && error.code === 'VALIDATION_FAILED') {
        let mapped = false
        for (const e of error.errors) {
          if (e.field === 'currentPassword' || e.field === 'newPassword') {
            passwordForm.setError(e.field, { message: e.message })
            mapped = true
          }
        }
        if (mapped) return
      }
      showError(error)
    }
  })

  return (
    <div className="mx-auto max-w-3xl space-y-6 p-4 sm:p-6">
      <div className="space-y-1">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">
          Tài khoản &amp; Hồ sơ cá nhân
        </h1>
        <p className="text-sm text-slate-500">
          Cập nhật họ tên, số điện thoại, múi giờ hiển thị lịch học và đổi mật khẩu đăng nhập.
        </p>
      </div>

      {/* Card 1: Thông tin cá nhân & Múi giờ */}
      <Card>
        <CardHeader className="pb-3 border-b">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <CardTitle className="text-base font-bold text-slate-800">
              Thông tin cá nhân &amp; Múi giờ
            </CardTitle>
            <StatusBadge status={me.status} />
          </div>
        </CardHeader>
        <CardContent className="pt-5 space-y-5">
          <dl className="grid grid-cols-1 sm:grid-cols-2 gap-3 rounded-xl border bg-slate-50 p-4 text-sm">
            <div>
              <dt className="text-xs font-medium text-slate-500">Email</dt>
              <dd className="font-medium text-slate-900 break-all">{me.email}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Vai trò</dt>
              <dd className="font-medium text-slate-900">{ROLE_LABEL[me.role]}</dd>
            </div>
          </dl>

          {me.role === 'TEACHER' && (
            <div className="rounded-xl border border-indigo-100 bg-indigo-50/50 px-4 py-3 text-sm flex flex-wrap items-center justify-between gap-2">
              <span className="text-slate-700">
                Muốn sửa tiểu sử, chuyên môn, chứng chỉ hoặc link phòng học?
              </span>
              <Link
                to="/teacher/profile"
                className="font-semibold text-indigo-700 hover:underline whitespace-nowrap"
              >
                Quản lý hồ sơ chuyên môn &amp; Link phòng học →
              </Link>
            </div>
          )}

          <form onSubmit={onSaveProfile} className="space-y-4" noValidate>
            <div className="space-y-1.5">
              <Label htmlFor="profile-fullName">Họ và tên</Label>
              <Input
                id="profile-fullName"
                autoComplete="name"
                aria-invalid={!!profileForm.formState.errors.fullName}
                {...profileForm.register('fullName')}
              />
              <FieldError message={profileForm.formState.errors.fullName?.message} />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="profile-phone">Số điện thoại (tùy chọn)</Label>
              <Input
                id="profile-phone"
                type="tel"
                autoComplete="tel"
                placeholder="Ví dụ: 0901234567"
                aria-invalid={!!profileForm.formState.errors.phone}
                {...profileForm.register('phone')}
              />
              <FieldError message={profileForm.formState.errors.phone?.message} />
              <p className="text-xs text-slate-400">Để trống rồi lưu nếu muốn xóa số điện thoại.</p>
            </div>

            <div className="space-y-1.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <Label htmlFor="profile-timezone">Múi giờ hiển thị</Label>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() =>
                    profileForm.setValue('timezone', browserTz, {
                      shouldDirty: true,
                      shouldValidate: true,
                    })
                  }
                >
                  Dùng múi giờ trình duyệt
                </Button>
              </div>
              <select
                id="profile-timezone"
                className="flex h-10 w-full rounded-[var(--radius)] border border-input bg-white px-3 py-2 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                aria-invalid={!!profileForm.formState.errors.timezone}
                {...profileForm.register('timezone')}
              >
                {timezoneOptions.map((tz) => (
                  <option key={tz} value={tz}>
                    {tz} ({utcOffsetLabel(tz, now)})
                  </option>
                ))}
              </select>
              <FieldError message={profileForm.formState.errors.timezone?.message} />
              <p className="text-xs text-slate-500">
                Giờ hiện tại theo múi giờ đã chọn:{' '}
                <strong className="text-slate-800">
                  {formatNowInTimezone(selectedTimezone, now)}
                </strong>
              </p>
            </div>

            <div className="flex justify-end pt-2 border-t">
              <Button type="submit" disabled={profileForm.formState.isSubmitting}>
                {profileForm.formState.isSubmitting ? 'Đang lưu…' : 'Lưu thay đổi'}
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>

      {/* Card 2: Đổi mật khẩu */}
      <Card>
        <CardHeader className="pb-3 border-b">
          <CardTitle className="text-base font-bold text-slate-800">Đổi mật khẩu</CardTitle>
        </CardHeader>
        <CardContent className="pt-5">
          <form onSubmit={onChangePassword} className="space-y-4" noValidate>
            <div className="space-y-1.5">
              <Label htmlFor="current-password">Mật khẩu hiện tại</Label>
              <Input
                id="current-password"
                type="password"
                autoComplete="current-password"
                aria-invalid={!!passwordForm.formState.errors.currentPassword}
                {...passwordForm.register('currentPassword')}
              />
              <FieldError message={passwordForm.formState.errors.currentPassword?.message} />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="new-password">Mật khẩu mới</Label>
              <Input
                id="new-password"
                type="password"
                autoComplete="new-password"
                aria-invalid={!!passwordForm.formState.errors.newPassword}
                {...passwordForm.register('newPassword')}
              />
              <FieldError message={passwordForm.formState.errors.newPassword?.message} />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="confirm-password">Nhập lại mật khẩu mới</Label>
              <Input
                id="confirm-password"
                type="password"
                autoComplete="new-password"
                aria-invalid={!!passwordForm.formState.errors.confirmPassword}
                {...passwordForm.register('confirmPassword')}
              />
              <FieldError message={passwordForm.formState.errors.confirmPassword?.message} />
            </div>

            <div className="flex justify-end pt-2 border-t">
              <Button type="submit" disabled={passwordForm.formState.isSubmitting}>
                {passwordForm.formState.isSubmitting ? 'Đang cập nhật…' : 'Đổi mật khẩu'}
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>
    </div>
  )
}
