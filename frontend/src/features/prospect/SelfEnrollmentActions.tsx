import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { cancelSelfEnrollment } from '@/lib/api/catalog'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { useApiErrorToast } from '@/components/useApiErrorToast'
import { PaymentInstructions } from './PaymentInstructions'

/**
 * Hướng dẫn thanh toán và nút "Hủy đăng ký" có xác nhận cho ghi danh tự đăng ký đang chờ thanh toán
 * (S-US4.5 #2, S-US4.7). Dùng ở trang chào và trang "Gói học" (review U7 F4). Hủy thành công hay
 * thất bại đều làm mới trạng thái học viên và danh sách gói: lỗi thường do gói vừa được kích hoạt
 * (review U7 F6).
 */
export function SelfEnrollmentActions({
  enrollmentId,
  packageName,
}: {
  enrollmentId: string
  packageName: string
}) {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const [confirming, setConfirming] = useState(false)

  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: ['student-status'] }),
      queryClient.invalidateQueries({ queryKey: ['my-enrollments'] }),
      queryClient.invalidateQueries({ queryKey: ['enrollment', enrollmentId] }),
    ])

  const cancel = useMutation({
    mutationFn: () => cancelSelfEnrollment(enrollmentId),
    onSuccess: async () => {
      setConfirming(false)
      toast.success('Đã hủy đăng ký gói học')
      await refresh()
    },
    onError: async (err) => {
      setConfirming(false)
      showError(err)
      await refresh()
    },
  })

  return (
    <div className="space-y-4">
      <PaymentInstructions />
      <p className="text-xs text-muted-foreground">
        Giáo vụ kích hoạt gói sau khi nhận thanh toán. Bạn chỉ hủy được khi chưa thanh toán.
      </p>
      <Button variant="outline" onClick={() => setConfirming(true)}>
        Hủy đăng ký
      </Button>
      <ConfirmDialog
        open={confirming}
        title="Hủy đăng ký gói học?"
        description={`Gói "${packageName}" sẽ chuyển sang "Đã hủy". Bạn có thể đăng ký lại gói khác sau.`}
        confirmLabel="Hủy đăng ký"
        cancelLabel="Giữ lại"
        destructive
        busy={cancel.isPending}
        onConfirm={() => cancel.mutate()}
        onCancel={() => setConfirming(false)}
      />
    </div>
  )
}
