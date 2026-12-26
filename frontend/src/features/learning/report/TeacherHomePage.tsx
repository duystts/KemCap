import { useState } from 'react'
import { Link } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@/app/AuthProvider'
import { DateTimeText } from '@/components/DateTimeText'
import { fetchStudents } from '@/lib/api/catalog'
import { fetchSessions } from '@/lib/api/scheduling'
import PendingReportsList from './PendingReportsList'

const UPCOMING_LIMIT = 5
const OPEN_BEFORE_MS = 10 * 60_000
const CLOSE_AFTER_MS = 15 * 60_000

/** Trang chủ giáo viên: lịch dạy sắp tới, nút vào lớp nhanh, lối tắt và phiếu đánh giá cần nộp. */
export default function TeacherHomePage() {
  const { me } = useAuth()
  const [now] = useState(() => Date.now())

  const {
    data: booked = [],
    isLoading: loadingBooked,
    isError: bookedError,
  } = useQuery({
    queryKey: ['my-sessions', 'booked'],
    queryFn: () => fetchSessions({ status: 'BOOKED' }),
  })

  const { data: students = [] } = useQuery({
    queryKey: ['students'],
    queryFn: () => fetchStudents(),
  })

  const studentNames = new Map(students.map((s) => [s.id, s.fullName]))

  const upcoming = booked
    .filter((s) => new Date(s.endsAt).getTime() + CLOSE_AFTER_MS > now)
    .sort((a, b) => a.startsAt.localeCompare(b.startsAt))
    .slice(0, UPCOMING_LIMIT)

  return (
    <div className="space-y-6 max-w-6xl mx-auto p-4 sm:p-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Trang chủ giáo viên</h1>
        <p className="text-sm text-slate-500 mt-1">
          Xin chào <strong>{me?.fullName}</strong>. Lịch hiển thị theo múi giờ{' '}
          <strong>{me?.timezone || 'Asia/Ho_Chi_Minh'}</strong>.
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <section className="lg:col-span-2 bg-white rounded-xl border border-slate-200 p-5 space-y-3 shadow-2xs">
          <div className="flex items-center justify-between gap-3">
            <h2 className="text-base font-bold text-slate-900">Lịch dạy sắp tới</h2>
            <Link
              to="/teacher/schedule"
              className="text-xs font-semibold text-indigo-700 hover:underline whitespace-nowrap"
            >
              Xem toàn bộ lịch dạy →
            </Link>
          </div>

          {loadingBooked ? (
            <p className="text-sm text-slate-400">Đang tải lịch dạy…</p>
          ) : bookedError ? (
            <p role="alert" className="text-sm text-rose-600">
              Không tải được lịch dạy sắp tới. Vui lòng thử lại.
            </p>
          ) : upcoming.length === 0 ? (
            <p className="text-sm text-slate-500">
              Chưa có buổi dạy nào sắp tới.{' '}
              <Link to="/teacher/availability" className="text-indigo-700 hover:underline">
                Cập nhật lịch rảnh
              </Link>
            </p>
          ) : (
            <ul className="divide-y divide-slate-100">
              {upcoming.map((s) => {
                const startMs = new Date(s.startsAt).getTime()
                const endMs = new Date(s.endsAt).getTime()
                const isRoomOpen = now >= startMs - OPEN_BEFORE_MS && now <= endMs + CLOSE_AFTER_MS
                const studentName = s.studentName || studentNames.get(s.studentId) || 'Học viên'
                return (
                  <li
                    key={s.id}
                    className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 py-3"
                  >
                    <div className="space-y-0.5">
                      <p className="text-sm font-semibold text-slate-900">{studentName}</p>
                      <p className="text-xs text-slate-500">
                        <DateTimeText value={s.startsAt} /> –{' '}
                        <DateTimeText value={s.endsAt} mode="time" />
                      </p>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      {isRoomOpen ? (
                        <Link
                          to={`/sessions/${s.id}/classroom`}
                          className="inline-flex h-8 items-center justify-center rounded-lg bg-indigo-600 px-3 text-xs font-semibold text-white hover:bg-indigo-700"
                        >
                          Vào lớp ngay
                        </Link>
                      ) : (
                        <span className="text-xs text-slate-400">Mở trước 10 phút</span>
                      )}
                      <Link
                        to={`/sessions/${s.id}`}
                        className="inline-flex h-8 items-center justify-center rounded-lg border border-slate-200 px-3 text-xs font-medium text-slate-700 hover:bg-slate-50"
                      >
                        Chi tiết
                      </Link>
                    </div>
                  </li>
                )
              })}
            </ul>
          )}
        </section>

        <section className="bg-white rounded-xl border border-slate-200 p-5 space-y-4 shadow-2xs">
          <div>
            <h2 className="text-base font-bold text-slate-900">Tóm tắt nhanh</h2>
            <p className="text-3xl font-semibold text-slate-900 mt-1">
              {loadingBooked || bookedError ? '—' : upcoming.length}
            </p>
            <p className="text-xs text-slate-500">buổi dạy sắp diễn ra</p>
          </div>
          <nav className="flex flex-col gap-2 text-sm border-t pt-3">
            <Link to="/teacher/schedule" className="text-indigo-700 hover:underline">
              Lịch dạy cá nhân
            </Link>
            <Link to="/teacher/availability" className="text-indigo-700 hover:underline">
              Lịch rảnh &amp; ngày nghỉ
            </Link>
            <Link to="/teacher/profile" className="text-indigo-700 hover:underline">
              Hồ sơ &amp; Link phòng học
            </Link>
          </nav>
        </section>
      </div>

      <PendingReportsList embedded />
    </div>
  )
}
