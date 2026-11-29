import { useQuery } from '@tanstack/react-query'
import { getPaymentInstructions } from '@/lib/api/catalog'

/**
 * Hướng dẫn thanh toán thủ công lấy từ cấu hình triển khai (FR-S22, spec M-16). Dùng ở trang gói mở
 * bán sau khi đăng ký và ở thẻ ghi danh đang chờ thanh toán.
 */
export function PaymentInstructions() {
  const query = useQuery({
    queryKey: ['payment-instructions'],
    queryFn: getPaymentInstructions,
    staleTime: 5 * 60_000,
  })
  return (
    <div className="space-y-1 rounded-lg border border-border bg-muted/40 p-4">
      <h3 className="text-sm font-semibold">Hướng dẫn thanh toán</h3>
      {query.isError ? (
        <p className="text-sm text-muted-foreground">
          Chưa tải được hướng dẫn thanh toán. Vui lòng liên hệ giáo vụ.
        </p>
      ) : (
        <p className="whitespace-pre-line text-sm">{query.data?.text ?? 'Đang tải…'}</p>
      )}
    </div>
  )
}
