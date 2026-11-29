import { useState, type FormEvent } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { createConsultation, listMyConsultations } from '@/lib/api/catalog'
import { ApiError } from '@/lib/api/client'
import type { ConsultationRequest } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { errorMessage } from '@/components/useApiErrorToast'
import { CONSULTATION_STATUS_LABEL } from './consultationLabels'

const PHONE_PATTERN = /^[0-9+(). -]{8,20}$/

/** Tóm tắt một yêu cầu tư vấn của học viên. */
export function ConsultationSummary({ request }: { request: ConsultationRequest }) {
  return (
    <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
      <dt className="text-muted-foreground">Trạng thái</dt>
      <dd>{CONSULTATION_STATUS_LABEL[request.status]}</dd>
      <dt className="text-muted-foreground">Gửi lúc</dt>
      <dd>{new Date(request.createdAt).toLocaleString('vi-VN')}</dd>
      <dt className="text-muted-foreground">Số điện thoại</dt>
      <dd>{request.phone}</dd>
      {request.preferredTime && (
        <>
          <dt className="text-muted-foreground">Khung giờ</dt>
          <dd>{request.preferredTime}</dd>
        </>
      )}
      {request.note && (
        <>
          <dt className="text-muted-foreground">Ghi chú</dt>
          <dd className="whitespace-pre-line">{request.note}</dd>
        </>
      )}
    </dl>
  )
}

/**
 * Form yêu cầu tư vấn (S-US4.1, FR-S21): số điện thoại bắt buộc (điền sẵn từ hồ sơ nếu có), khung
 * giờ và ghi chú tùy chọn. Đã có yêu cầu đang mở (409) thì hiện yêu cầu đó thay vì báo lỗi chung.
 */
export function ConsultationForm({
  defaultPhone,
  onCreated,
}: {
  defaultPhone?: string | null
  onCreated?: (request: ConsultationRequest) => void
}) {
  const queryClient = useQueryClient()
  const [phone, setPhone] = useState(defaultPhone ?? '')
  const [preferredTime, setPreferredTime] = useState('')
  const [note, setNote] = useState('')
  const [phoneError, setPhoneError] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [openRequest, setOpenRequest] = useState<ConsultationRequest | null>(null)

  const create = useMutation({
    mutationFn: () =>
      createConsultation({
        phone: phone.trim(),
        preferredTime: preferredTime.trim() || undefined,
        note: note.trim() || undefined,
      }),
    onSuccess: async (request) => {
      await queryClient.invalidateQueries({ queryKey: ['my-consultations'] })
      onCreated?.(request)
    },
    onError: async (err) => {
      if (err instanceof ApiError && err.code === 'CONSULTATION_OPEN_EXISTS') {
        const mine = await listMyConsultations().catch(() => [])
        setOpenRequest(mine.find((r) => r.status !== 'CLOSED') ?? null)
        setError('Bạn đã có một yêu cầu tư vấn đang được xử lý. Trung tâm sẽ sớm liên hệ.')
        return
      }
      setError(errorMessage(err))
    },
  })

  const onSubmit = (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    const value = phone.trim()
    if (!value) {
      setPhoneError('Vui lòng nhập số điện thoại.')
      return
    }
    if (!PHONE_PATTERN.test(value)) {
      setPhoneError('Số điện thoại chỉ gồm chữ số, dấu cách, +, -, dài 8–20 ký tự.')
      return
    }
    create.mutate()
  }

  if (openRequest) {
    return (
      <div role="alert" className="space-y-3 rounded-xl border border-border bg-white p-5">
        <p className="text-sm">{error}</p>
        <h3 className="font-serif text-base font-semibold">Yêu cầu đang mở</h3>
        <ConsultationSummary request={openRequest} />
      </div>
    )
  }

  return (
    <form
      onSubmit={onSubmit}
      noValidate
      className="space-y-4 rounded-xl border border-border bg-white p-5 shadow-sm"
    >
      <div className="space-y-1">
        <label htmlFor="consult-phone" className="block text-sm font-medium">
          Số điện thoại <span className="text-destructive">*</span>
        </label>
        <Input
          id="consult-phone"
          type="tel"
          inputMode="tel"
          autoComplete="tel"
          maxLength={20}
          value={phone}
          aria-invalid={phoneError ? true : undefined}
          aria-describedby={phoneError ? 'consult-phone-error' : undefined}
          onChange={(e) => {
            setPhone(e.target.value)
            setPhoneError(null)
          }}
        />
        {phoneError && (
          <p id="consult-phone-error" className="text-xs text-destructive">
            {phoneError}
          </p>
        )}
      </div>
      <div className="space-y-1">
        <label htmlFor="consult-time" className="block text-sm font-medium">
          Khung giờ tiện liên hệ (không bắt buộc)
        </label>
        <Input
          id="consult-time"
          maxLength={200}
          placeholder="Ví dụ: tối thứ 3 và thứ 5, sau 19 giờ"
          value={preferredTime}
          onChange={(e) => setPreferredTime(e.target.value)}
        />
      </div>
      <div className="space-y-1">
        <label htmlFor="consult-note" className="block text-sm font-medium">
          Ghi chú (không bắt buộc)
        </label>
        <textarea
          id="consult-note"
          maxLength={1000}
          rows={3}
          placeholder="Mục tiêu học, kỳ thi dự định, câu hỏi cho trung tâm…"
          className="w-full rounded-md border border-border bg-white px-3 py-2 text-sm focus:outline-hidden focus:ring-2 focus:ring-primary/40"
          value={note}
          onChange={(e) => setNote(e.target.value)}
        />
      </div>
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
      <Button type="submit" disabled={create.isPending}>
        {create.isPending ? 'Đang gửi…' : 'Gửi yêu cầu tư vấn'}
      </Button>
    </form>
  )
}
