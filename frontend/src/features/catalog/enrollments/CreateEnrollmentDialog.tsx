import { useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import {
  createEnrollment,
  currentTeacherId,
  fetchEnrollments,
  fetchPackages,
  calculateTierPricing,
  type PackageItem,
} from '@/lib/api/catalog'
import { fetchUsers, type UserItem } from '@/lib/api/users'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { useApiErrorToast } from '@/components/useApiErrorToast'

interface CreateEnrollmentDialogProps {
  defaultStudentId?: string
  open: boolean
  onClose: () => void
}

export default function CreateEnrollmentDialog({
  defaultStudentId,
  open,
  onClose,
}: CreateEnrollmentDialogProps) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()

  const [studentId, setStudentId] = useState(defaultStudentId || '')
  const [packageId, setPackageId] = useState('')
  const [months, setMonths] = useState(1)
  const [teacherId, setTeacherId] = useState('')
  const [priceVnd, setPriceVnd] = useState<number | ''>('')

  // Lấy danh sách học viên
  const { data: students = [] } = useQuery({
    queryKey: ['users', 'STUDENT'],
    queryFn: () => fetchUsers({ role: 'STUDENT', status: 'ACTIVE' }),
    enabled: open && !defaultStudentId,
  })

  // Lấy danh sách giáo viên
  const { data: teachers = [] } = useQuery({
    queryKey: ['users', 'TEACHER'],
    queryFn: () => fetchUsers({ role: 'TEACHER', status: 'ACTIVE' }),
    enabled: open,
  })

  // Lấy danh sách gói học đang mở bán
  const { data: packages = [] } = useQuery({
    queryKey: ['packages'],
    queryFn: () => fetchPackages(),
    enabled: open,
  })

  // FR-S32: học viên đã có giáo viên thì gói mới dùng chung giáo viên đó, không chọn khác được
  const targetStudentId = defaultStudentId || studentId
  const { data: studentEnrollments, isFetching: loadingStudentEnrollments } = useQuery({
    queryKey: ['enrollments', 'student', targetStudentId],
    queryFn: () => fetchEnrollments({ studentId: targetStudentId }),
    enabled: open && !!targetStudentId,
  })
  const lockedTeacherId = studentEnrollments ? currentTeacherId(studentEnrollments) : null
  const effectiveTeacherId = lockedTeacherId ?? teacherId

  const activePackages = packages.filter((p: PackageItem) => p.status === 'ACTIVE')
  const selectedPkg = activePackages.find((p: PackageItem) => p.id === packageId)
  const selectedTier = selectedPkg?.discountTiers?.find((t) => t.months === months)
  const activePricing = selectedPkg
    ? calculateTierPricing(selectedPkg, months, selectedTier?.discountPercent ?? 0)
    : null

  // Khi chọn gói học, tự động điền học phí mặc định từ gói (T055)
  const handleSelectPackage = (pkgId: string) => {
    setPackageId(pkgId)
    setMonths(1)
    const pkg = activePackages.find((p: PackageItem) => p.id === pkgId)
    if (pkg) {
      setPriceVnd(pkg.priceVnd)
    }
  }

  const handleSelectMonths = (nextMonths: number) => {
    setMonths(nextMonths)
    if (!selectedPkg) return
    const tier = selectedPkg.discountTiers?.find((t) => t.months === nextMonths)
    const pricing = calculateTierPricing(selectedPkg, nextMonths, tier?.discountPercent ?? 0)
    setPriceVnd(pricing.finalPriceVnd)
  }

  const createMutation = useMutation({
    mutationFn: () =>
      createEnrollment({
        studentId: targetStudentId,
        packageId,
        teacherId: effectiveTeacherId,
        priceVnd: priceVnd !== '' ? Number(priceVnd) : undefined,
        months: months > 1 ? months : undefined,
      }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['enrollments'] })
      queryClient.invalidateQueries({ queryKey: ['students'] })
      toast.success('Đã tạo ghi danh mới thành công! Trạng thái: Chờ thanh toán (PENDING_PAYMENT).')
      onClose()
      setPackageId('')
      setMonths(1)
      setTeacherId('')
      setPriceVnd('')
    },
    onError: (err) => showError(err),
  })

  if (!open) return null

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!targetStudentId || !packageId || !effectiveTeacherId) {
      toast.error('Vui lòng chọn đầy đủ Học viên, Gói học và Giáo viên phụ trách!')
      return
    }
    createMutation.mutate()
  }

  return (
    <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
      <div className="bg-white rounded-2xl shadow-xl max-w-lg w-full overflow-hidden animate-in fade-in zoom-in-95 duration-200">
        <div className="p-5 border-b flex items-center justify-between">
          <div className="flex items-center gap-2">
            <h2 className="text-lg font-bold text-slate-800">Tạo ghi danh học tập mới</h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="p-1 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100"
          >
            Đóng
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          {!defaultStudentId && (
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">
                Học viên <span className="text-red-500">*</span>
              </label>
              <select
                value={studentId}
                onChange={(e) => setStudentId(e.target.value)}
                className="w-full px-3 py-2 text-sm border rounded-lg focus:outline-hidden focus:ring-2 focus:ring-indigo-500 bg-white"
                required
              >
                <option value="">-- Chọn học viên --</option>
                {students.map((s: UserItem) => (
                  <option key={s.id} value={s.id}>
                    {s.fullName} ({s.email})
                  </option>
                ))}
              </select>
            </div>
          )}

          <div>
            <label
              htmlFor="enrollment-package"
              className="block text-xs font-semibold text-slate-700 mb-1"
            >
              Gói học đăng ký <span className="text-red-500">*</span>
            </label>
            <select
              id="enrollment-package"
              value={packageId}
              onChange={(e) => handleSelectPackage(e.target.value)}
              className="w-full px-3 py-2 text-sm border rounded-lg focus:outline-hidden focus:ring-2 focus:ring-indigo-500 bg-white"
              required
            >
              <option value="">-- Chọn gói học --</option>
              {activePackages.map((p: PackageItem) => (
                <option key={p.id} value={p.id}>
                  {p.name} — {p.sessionCount} buổi ({p.sessionMinutes}p) —{' '}
                  {p.priceVnd.toLocaleString('vi-VN')} đ
                </option>
              ))}
            </select>
          </div>

          {selectedPkg?.discountTiers && selectedPkg.discountTiers.length > 0 && (
            <div>
              <label
                htmlFor="enrollment-months"
                className="block text-xs font-semibold text-slate-700 mb-1"
              >
                Kỳ hạn đăng ký
              </label>
              <select
                id="enrollment-months"
                value={months}
                onChange={(e) => handleSelectMonths(Number(e.target.value))}
                className="w-full px-3 py-2 text-sm border rounded-lg focus:outline-hidden focus:ring-2 focus:ring-indigo-500 bg-white"
              >
                <option value={1}>
                  1 tháng (giá gốc — {selectedPkg.priceVnd.toLocaleString('vi-VN')} đ)
                </option>
                {selectedPkg.discountTiers.map((tier) => {
                  const p = calculateTierPricing(selectedPkg, tier.months, tier.discountPercent)
                  return (
                    <option key={tier.months} value={tier.months}>
                      {tier.months} tháng (-{tier.discountPercent}%) —{' '}
                      {p.finalPriceVnd.toLocaleString('vi-VN')} đ ({p.sessions} buổi)
                    </option>
                  )
                })}
              </select>
              {activePricing && months > 1 && (
                <p className="text-xs text-indigo-700 mt-1">
                  {activePricing.sessions} buổi · hạn {activePricing.validityDays} ngày · giảm{' '}
                  {activePricing.discountPercent}% từ{' '}
                  {activePricing.listPriceVnd.toLocaleString('vi-VN')} đ
                </p>
              )}
            </div>
          )}

          <div>
            <label
              htmlFor="enrollment-teacher"
              className="block text-xs font-semibold text-slate-700 mb-1"
            >
              Giáo viên 1 kèm 1 phụ trách <span className="text-red-500">*</span>
            </label>
            <select
              id="enrollment-teacher"
              value={effectiveTeacherId}
              onChange={(e) => setTeacherId(e.target.value)}
              disabled={!!lockedTeacherId || loadingStudentEnrollments}
              aria-describedby={lockedTeacherId ? 'enrollment-teacher-locked' : undefined}
              className="w-full px-3 py-2 text-sm border rounded-lg focus:outline-hidden focus:ring-2 focus:ring-indigo-500 bg-white disabled:bg-slate-50 disabled:text-slate-600"
              required
            >
              <option value="">-- Phân công giáo viên --</option>
              {lockedTeacherId && !teachers.some((t: UserItem) => t.id === lockedTeacherId) && (
                <option value={lockedTeacherId}>Giáo viên hiện tại của học viên</option>
              )}
              {teachers.map((t: UserItem) => (
                <option key={t.id} value={t.id}>
                  {t.fullName} ({t.email})
                </option>
              ))}
            </select>
            {lockedTeacherId && (
              <p id="enrollment-teacher-locked" className="text-xs text-slate-500 mt-1">
                Học viên đã có giáo viên phụ trách nên mọi gói học dùng chung giáo viên này. Muốn
                đổi, hãy dùng nút "Đổi giáo viên" ở trang học viên.
              </p>
            )}
          </div>

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Học phí áp dụng (VND){' '}
              <span className="text-slate-400 font-normal">(cho phép chỉnh sửa chỉ lúc tạo)</span>
            </label>
            <Input
              type="number"
              min={0}
              step={1000}
              value={priceVnd}
              onChange={(e) => setPriceVnd(e.target.value ? Number(e.target.value) : '')}
              placeholder="Học phí thực thu"
              required
            />
          </div>

          <div className="p-3 bg-slate-50 border rounded-xl text-xs text-slate-600 space-y-1">
            <div className="font-semibold text-slate-800 flex items-center gap-1.5">
              Quy trình kích hoạt:
            </div>
            <p>
              Ghi danh ban đầu sẽ ở trạng thái <strong>Chờ thanh toán (PENDING_PAYMENT)</strong>.
              Sau khi học viên thanh toán chuyển khoản hoặc tiền mặt, gói học sẽ chính thức được
              kích hoạt và học viên có thể đặt lịch học.
            </p>
          </div>

          <div className="pt-4 border-t flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>
              Hủy
            </Button>
            <Button type="submit" disabled={createMutation.isPending}>
              {createMutation.isPending ? 'Đang tạo…' : 'Xác nhận ghi danh'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}
