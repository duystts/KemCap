import { useState } from 'react'
import { Link } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@/app/AuthProvider'
import { fetchSessionReports } from '@/lib/api/learning'
import { DateTimeText } from '@/components/DateTimeText'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { filterPendingReports } from './pendingFilter'

/** Trang chủ giáo viên: các phiếu đánh giá chưa nộp, phiếu sắp hết hạn trước. */
export default function PendingReportsList({ embedded = false }: { embedded?: boolean } = {}) {
  const { me } = useAuth()
  const timeZone = me?.timezone ?? 'Asia/Ho_Chi_Minh'
  const [query, setQuery] = useState('')
  const [day, setDay] = useState('')
  const {
    data: reports = [],
    isLoading,
    isError,
  } = useQuery({
    queryKey: ['session-reports', 'PENDING'],
    queryFn: () => fetchSessionReports('PENDING'),
  })

  const sorted = [...reports].sort((a, b) => a.dueAt.localeCompare(b.dueAt))
  const filtering = !!query.trim() || !!day
  const visible = filterPendingReports(sorted, { query, day }, timeZone)

  const Wrapper = embedded ? 'section' : 'div'

  return (
    <Wrapper className={embedded ? 'space-y-4' : 'space-y-6 max-w-7xl mx-auto p-4 sm:p-6'}>
      <div>
        {embedded ? (
          <h2 className="text-lg font-bold tracking-tight text-slate-900">
            Phiếu đánh giá cần nộp
          </h2>
        ) : (
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Phiếu đánh giá cần nộp
          </h1>
        )}
        <p className="text-sm text-slate-500 mt-1">
          Mỗi buổi đã hoàn thành có một phiếu, hạn nộp 24 giờ sau khi buổi kết thúc.
        </p>
      </div>

      {/* TCH-004: tìm theo tên học viên và ngày dạy, lọc ngay trên danh sách đã tải */}
      {sorted.length > 0 && (
        <div className="bg-white p-4 rounded-xl border border-slate-200 flex flex-wrap items-end gap-3">
          <label className="text-xs font-medium text-slate-700 grow sm:grow-0 sm:w-72">
            Tên học viên
            <Input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Gõ một phần tên, không cần dấu"
              className="mt-1 font-normal"
            />
          </label>
          <label className="text-xs font-medium text-slate-700">
            Ngày dạy
            <Input
              type="date"
              value={day}
              onChange={(e) => setDay(e.target.value)}
              className="mt-1 font-normal"
            />
          </label>
          {filtering && (
            <Button
              type="button"
              variant="outline"
              onClick={() => {
                setQuery('')
                setDay('')
              }}
            >
              Xóa lọc
            </Button>
          )}
          <p className="text-xs text-slate-500 sm:ml-auto" aria-live="polite">
            {filtering ? `${visible.length}/${sorted.length} phiếu` : `${sorted.length} phiếu`}
          </p>
        </div>
      )}

      <div className="bg-white rounded-xl border border-slate-200 overflow-hidden shadow-2xs">
        {isLoading ? (
          <div className="p-12 text-center text-sm text-slate-400">Đang tải phiếu…</div>
        ) : isError ? (
          <div className="p-12 text-center text-sm text-rose-600">
            Không tải được danh sách phiếu. Vui lòng thử lại.
          </div>
        ) : sorted.length === 0 ? (
          <div className="p-12 text-center text-sm text-slate-500">
            Bạn đã nộp đủ phiếu đánh giá.
          </div>
        ) : visible.length === 0 ? (
          <div className="p-12 text-center text-sm text-slate-500">
            Không có phiếu nào khớp bộ lọc.
          </div>
        ) : (
          <ul className="divide-y divide-slate-100">
            {visible.map((r) => (
              <li key={r.sessionId}>
                <Link
                  to={`/sessions/${r.sessionId}`}
                  className="flex items-center justify-between gap-4 p-4 hover:bg-slate-50/70 transition-colors"
                >
                  <div>
                    <div className="font-semibold text-slate-900 text-sm">
                      {r.studentName || 'Không rõ tên'}
                    </div>
                    <div className="text-xs text-slate-500 mt-0.5">
                      Buổi kết thúc: <DateTimeText value={r.sessionEndsAt} /> · Hạn nộp:{' '}
                      <DateTimeText value={r.dueAt} />
                    </div>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    {r.overdue && (
                      <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-rose-100 text-rose-700">
                        Quá hạn
                      </span>
                    )}
                    <span className="text-xs font-semibold text-indigo-700">Điền phiếu</span>
                  </div>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </div>
    </Wrapper>
  )
}
