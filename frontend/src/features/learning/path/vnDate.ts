const VN_DATE = new Intl.DateTimeFormat('vi-VN', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  timeZone: 'Asia/Ho_Chi_Minh',
})

/** Ngày dd/MM/yyyy theo giờ Việt Nam (003 UX-03), cùng cách backend ghi vào lý do duyệt. */
export function formatVnDate(iso: string): string {
  return VN_DATE.format(new Date(iso))
}
