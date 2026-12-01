import { describe, expect, it } from 'vitest'
import type { ReportListItem } from '@/lib/api/learning'
import { dayInZone, filterPendingReports, foldVietnamese } from './pendingFilter'

const TZ = 'Asia/Ho_Chi_Minh'

function report(sessionId: string, studentName: string, sessionEndsAt: string): ReportListItem {
  return {
    sessionId,
    teacherId: 't-1',
    studentId: `s-${sessionId}`,
    studentName,
    status: 'PENDING',
    sessionEndsAt,
    dueAt: sessionEndsAt,
    overdue: false,
  }
}

const reports = [
  report('1', 'Nguyễn Thị Lan', '2026-11-30T03:00:00Z'),
  report('2', 'Trần Đức Minh', '2026-11-30T18:00:00Z'), // 01:00 ngày 01/12 giờ Việt Nam
  report('3', 'Lê Hoàng An', '2026-11-29T10:00:00Z'),
]

describe('lọc phiếu chờ viết (TCH-004)', () => {
  it('bỏ dấu tiếng Việt khi so tên', () => {
    expect(foldVietnamese('Trần Đức Minh')).toBe('tran duc minh')
  })

  it('tìm theo một phần tên, không phân biệt dấu và hoa thường', () => {
    const ids = (q: string) =>
      filterPendingReports(reports, { query: q, day: '' }, TZ).map((r) => r.sessionId)
    expect(ids('lan')).toEqual(['1'])
    expect(ids('  ĐỨC ')).toEqual(['2'])
    expect(ids('')).toEqual(['1', '2', '3'])
    expect(ids('không có')).toEqual([])
  })

  it('ngày dạy tính theo giờ Việt Nam', () => {
    expect(dayInZone('2026-11-30T18:00:00Z', TZ)).toBe('2026-12-01')
    const ids = (day: string) =>
      filterPendingReports(reports, { query: '', day }, TZ).map((r) => r.sessionId)
    expect(ids('2026-11-30')).toEqual(['1'])
    expect(ids('2026-12-01')).toEqual(['2'])
  })

  it('kết hợp tên và ngày', () => {
    expect(
      filterPendingReports(reports, { query: 'an', day: '2026-11-29' }, TZ).map((r) => r.sessionId),
    ).toEqual(['3'])
  })
})
