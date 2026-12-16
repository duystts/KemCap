import { useState, useEffect } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import {
  createPackage,
  updatePackage,
  fetchCourses,
  calculateTierPricing,
  type PackageItem,
  type PackageDiscountTier,
  type CourseItem,
} from '@/lib/api/catalog'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { useApiErrorToast } from '@/components/useApiErrorToast'

const EMPTY_COURSES: CourseItem[] = []

interface PackageFormDialogProps {
  packageToEdit?: PackageItem | null
  defaultCourseId?: string
  open: boolean
  onClose: () => void
}

export default function PackageFormDialog({
  packageToEdit,
  defaultCourseId,
  open,
  onClose,
}: PackageFormDialogProps) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()

  const { data: courses = EMPTY_COURSES } = useQuery({
    queryKey: ['courses'],
    queryFn: fetchCourses,
    enabled: open,
  })

  const [courseId, setCourseId] = useState(defaultCourseId || '')
  const [name, setName] = useState('')
  const [sessionMinutes, setSessionMinutes] = useState<25 | 45 | 60 | 90>(60)
  const [sessionCount, setSessionCount] = useState(10)
  const [priceVnd, setPriceVnd] = useState(4500000)
  const [validityDays, setValidityDays] = useState(60)
  const [openForSelfEnrollment, setOpenForSelfEnrollment] = useState(false)
  const [discountTiers, setDiscountTiers] = useState<PackageDiscountTier[]>([])

  useEffect(() => {
    if (!open) return
    if (packageToEdit) {
      setCourseId(packageToEdit.courseId)
      setName(packageToEdit.name)
      setSessionMinutes(packageToEdit.sessionMinutes)
      setSessionCount(packageToEdit.sessionCount)
      setPriceVnd(packageToEdit.priceVnd)
      setValidityDays(packageToEdit.validityDays)
      setOpenForSelfEnrollment(packageToEdit.openForSelfEnrollment ?? false)
      setDiscountTiers(
        [...(packageToEdit.discountTiers ?? [])].sort((a, b) => a.months - b.months),
      )
    } else {
      setCourseId(defaultCourseId || '')
      setName('')
      setSessionMinutes(60)
      setSessionCount(10)
      setPriceVnd(4500000)
      setValidityDays(60)
      setOpenForSelfEnrollment(false)
      setDiscountTiers([])
    }
  }, [packageToEdit, defaultCourseId, open])

  useEffect(() => {
    if (open && !packageToEdit && !courseId && courses.length > 0) {
      setCourseId(courses[0].id)
    }
  }, [open, packageToEdit, courseId, courses])

  const saveMutation = useMutation({
    mutationFn: async () => {
      const sortedTiers = [...discountTiers]
        .map((t) => ({ months: Number(t.months), discountPercent: Number(t.discountPercent) }))
        .sort((a, b) => a.months - b.months)
      const spec = {
        name: name.trim(),
        sessionMinutes,
        sessionCount: Number(sessionCount),
        priceVnd: Number(priceVnd),
        validityDays: Number(validityDays),
        discountTiers: sortedTiers,
      }
      if (packageToEdit) {
        return updatePackage(packageToEdit.id, {
          ...spec,
          status: packageToEdit.status,
          openForSelfEnrollment,
        })
      }
      // tạo kèm cờ mở bán trong một lần gọi: không còn gói "đã tạo nhưng chưa mở bán" (review U7 F8)
      return createPackage({ courseId, ...spec, openForSelfEnrollment })
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['packages'] })
      toast.success(
        packageToEdit ? 'Đã cập nhật gói học thành công!' : 'Đã tạo gói học mới thành công!',
      )
      onClose()
    },
    onError: (err) => showError(err),
  })

  if (!open) return null

  const QUICK_PRESETS: PackageDiscountTier[] = [
    { months: 3, discountPercent: 10 },
    { months: 6, discountPercent: 15 },
    { months: 12, discountPercent: 20 },
  ]

  const addTier = (preset?: PackageDiscountTier) => {
    if (discountTiers.length >= 10) {
      toast.error('Tối đa 10 bậc giảm giá cho mỗi gói!')
      return
    }
    if (preset) {
      if (discountTiers.some((t) => t.months === preset.months)) return
      setDiscountTiers((prev) => [...prev, preset].sort((a, b) => a.months - b.months))
      return
    }
    const used = new Set(discountTiers.map((t) => t.months))
    const nextMonth = [2, 3, 4, 6, 9, 12, 18, 24].find((m) => !used.has(m)) ?? 2
    setDiscountTiers((prev) => [...prev, { months: nextMonth, discountPercent: 10 }])
  }

  const updateTier = (index: number, patch: Partial<PackageDiscountTier>) => {
    setDiscountTiers((prev) => prev.map((t, i) => (i === index ? { ...t, ...patch } : t)))
  }

  const removeTier = (index: number) => {
    setDiscountTiers((prev) => prev.filter((_, i) => i !== index))
  }

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!name.trim()) {
      toast.error('Vui lòng nhập tên gói học!')
      return
    }
    if (!courseId) {
      toast.error('Vui lòng chọn khóa học tương ứng!')
      return
    }
    const seenMonths = new Set<number>()
    for (const tier of discountTiers) {
      if (!Number.isInteger(tier.months) || tier.months < 2 || tier.months > 24) {
        toast.error('Số tháng giảm giá phải từ 2 đến 24!')
        return
      }
      if (
        !Number.isInteger(tier.discountPercent) ||
        tier.discountPercent < 1 ||
        tier.discountPercent > 90
      ) {
        toast.error('Phần trăm giảm giá phải từ 1% đến 90%!')
        return
      }
      if (seenMonths.has(tier.months)) {
        toast.error(`Bị trùng mức ${tier.months} tháng trong danh sách giảm giá!`)
        return
      }
      seenMonths.add(tier.months)
    }
    saveMutation.mutate()
  }

  return (
    <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
      <div className="bg-white rounded-2xl shadow-xl max-w-lg w-full max-h-[90vh] flex flex-col overflow-hidden animate-in fade-in zoom-in-95 duration-200">
        <div className="p-5 border-b flex items-center justify-between shrink-0">
          <div className="flex items-center gap-2">
            <h2 className="text-lg font-bold text-slate-800">
              {packageToEdit ? 'Chỉnh sửa gói học' : 'Tạo gói học mới'}
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100"
          >
            Đóng
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-4 overflow-y-auto">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Khóa học <span className="text-red-500">*</span>
            </label>
            <select
              value={courseId}
              onChange={(e) => setCourseId(e.target.value)}
              disabled={!!packageToEdit}
              className="w-full px-3 py-2 text-sm border rounded-lg focus:outline-hidden focus:ring-2 focus:ring-indigo-500 bg-white disabled:bg-slate-100"
              required
            >
              <option value="">-- Chọn khóa học --</option>
              {courses.map((c: CourseItem) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Tên gói học <span className="text-red-500">*</span>
            </label>
            <Input
              placeholder="Ví dụ: Gói 10 buổi (60 phút)"
              value={name}
              onChange={(e) => setName(e.target.value)}
              required
            />
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Thời lượng mỗi buổi <span className="text-red-500">*</span>
              </label>
              <select
                value={sessionMinutes}
                onChange={(e) => setSessionMinutes(Number(e.target.value) as 25 | 45 | 60 | 90)}
                className="w-full px-3 py-2 text-sm border rounded-lg focus:outline-hidden focus:ring-2 focus:ring-indigo-500 bg-white"
              >
                <option value={25}>25 phút</option>
                <option value={45}>45 phút</option>
                <option value={60}>60 phút</option>
                <option value={90}>90 phút</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Số buổi học <span className="text-red-500">*</span>
              </label>
              <Input
                type="number"
                min={1}
                max={200}
                value={sessionCount}
                onChange={(e) => setSessionCount(Number(e.target.value))}
                required
              />
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Học phí (VND) <span className="text-red-500">*</span>
              </label>
              <Input
                type="number"
                min={0}
                step={1000}
                value={priceVnd}
                onChange={(e) => setPriceVnd(Number(e.target.value))}
                required
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Thời hạn (ngày) <span className="text-red-500">*</span>
              </label>
              <Input
                type="number"
                min={1}
                max={720}
                value={validityDays}
                onChange={(e) => setValidityDays(Number(e.target.value))}
                required
              />
            </div>
          </div>

          <div className="space-y-3 rounded-xl border border-slate-200 bg-slate-50/70 p-3.5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <p className="text-xs font-semibold text-slate-800">Ưu đãi đăng ký nhiều tháng</p>
                <p className="text-[11px] text-slate-500">
                  Tự nhân số buổi, hạn dùng và áp dụng % giảm khi chọn nhiều tháng.
                </p>
              </div>
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => addTier()}
                className="h-7 text-xs"
              >
                + Thêm mức khác
              </Button>
            </div>

            <div className="flex flex-wrap gap-1.5">
              {QUICK_PRESETS.map((preset) => {
                const exists = discountTiers.some((t) => t.months === preset.months)
                return (
                  <button
                    key={preset.months}
                    type="button"
                    disabled={exists}
                    onClick={() => addTier(preset)}
                    className="px-2.5 py-1 rounded-full text-xs font-medium border border-indigo-200 bg-white text-indigo-700 hover:bg-indigo-50 disabled:opacity-40 disabled:cursor-not-allowed"
                  >
                    + {preset.months} tháng (-{preset.discountPercent}%)
                  </button>
                )
              })}
            </div>

            {discountTiers.length > 0 && (
              <div className="space-y-2">
                {discountTiers.map((tier, idx) => {
                  const preview = calculateTierPricing(
                    {
                      sessionCount: Number(sessionCount) || 0,
                      validityDays: Number(validityDays) || 0,
                      priceVnd: Number(priceVnd) || 0,
                    },
                    tier.months,
                    tier.discountPercent,
                  )
                  return (
                    <div
                      key={idx}
                      className="rounded-lg border border-slate-200 bg-white p-2.5 space-y-1.5"
                    >
                      <div className="flex items-center gap-2">
                        <div className="flex-1">
                          <label className="block text-[11px] text-slate-500 mb-0.5">
                            Số tháng
                          </label>
                          <Input
                            type="number"
                            min={2}
                            max={24}
                            aria-label={`Số tháng mức ${idx + 1}`}
                            value={tier.months}
                            onChange={(e) => updateTier(idx, { months: Number(e.target.value) })}
                            className="h-8 text-xs"
                          />
                        </div>
                        <div className="flex-1">
                          <label className="block text-[11px] text-slate-500 mb-0.5">
                            Giảm (%)
                          </label>
                          <Input
                            type="number"
                            min={1}
                            max={90}
                            aria-label={`Phần trăm giảm mức ${idx + 1}`}
                            value={tier.discountPercent}
                            onChange={(e) =>
                              updateTier(idx, { discountPercent: Number(e.target.value) })
                            }
                            className="h-8 text-xs"
                          />
                        </div>
                        <button
                          type="button"
                          onClick={() => removeTier(idx)}
                          aria-label={`Xóa mức ${tier.months} tháng`}
                          className="mt-4 px-2 py-1 text-xs text-red-600 hover:bg-red-50 rounded"
                        >
                          Xóa
                        </button>
                      </div>
                      <p className="text-[11px] text-slate-600">
                        {preview.sessions} buổi · {preview.validityDays} ngày ·{' '}
                        <span className="line-through text-slate-400">
                          {preview.listPriceVnd.toLocaleString('vi-VN')} đ
                        </span>{' '}
                        <strong className="text-indigo-600">
                          {preview.finalPriceVnd.toLocaleString('vi-VN')} đ
                        </strong>
                      </p>
                    </div>
                  )
                })}
              </div>
            )}
          </div>

          <div className="flex items-start gap-2">
            <input
              id="package-open-self"
              type="checkbox"
              className="mt-0.5 h-4 w-4 accent-primary"
              checked={openForSelfEnrollment}
              onChange={(e) => setOpenForSelfEnrollment(e.target.checked)}
            />
            <label htmlFor="package-open-self" className="text-sm text-slate-700">
              Mở bán cho tự đăng ký
              <span className="block text-xs text-slate-500">
                Học viên tiềm năng thấy gói này ở trang "Gói mở bán" và tự đăng ký được.
              </span>
            </label>
          </div>

          <div className="pt-4 border-t flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>
              Hủy
            </Button>
            <Button type="submit" disabled={saveMutation.isPending}>
              {saveMutation.isPending
                ? 'Đang lưu…'
                : packageToEdit
                  ? 'Lưu thay đổi'
                  : 'Tạo gói học'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}
