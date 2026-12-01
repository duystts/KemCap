import type { ReportListItem } from '@/lib/api/learning'

/** Bỏ dấu và chữ hoa để tìm "lan" ra "Nguyễn Thị Lan", "duc" ra "Đức". */
export function foldVietnamese(text: string): string {
  return text
    .toLowerCase()
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .replace(/đ/g, 'd')
}

/** Ngày dạng YYYY-MM-DD của một thời điểm theo múi giờ người xem. */
export function dayInZone(iso: string, timeZone: string): string {
  return new Date(iso).toLocaleDateString('sv-SE', { timeZone })
}

export interface PendingFilter {
  /** Một phần tên học viên, không phân biệt dấu và hoa thường. */
  query: string
  /** Ngày dạy YYYY-MM-DD theo múi giờ người xem; rỗng là mọi ngày. */
  day: string
}

/** TCH-004: lọc phiếu chờ viết theo tên học viên và ngày dạy (ngày buổi học kết thúc). */
export function filterPendingReports(
  reports: ReportListItem[],
  { query, day }: PendingFilter,
  timeZone: string,
): ReportListItem[] {
  const needle = foldVietnamese(query.trim())
  return reports.filter(
    (r) =>
      (!needle || foldVietnamese(r.studentName ?? '').includes(needle)) &&
      (!day || dayInZone(r.sessionEndsAt, timeZone) === day),
  )
}
