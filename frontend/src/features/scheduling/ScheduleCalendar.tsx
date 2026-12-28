import { useCallback, useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import FullCalendar from '@fullcalendar/react'
import type { DatesSetArg } from '@fullcalendar/core'
import dayGridPlugin from '@fullcalendar/daygrid'
import timeGridPlugin from '@fullcalendar/timegrid'
import interactionPlugin from '@fullcalendar/interaction'
import { useAuth } from '@/app/AuthProvider'
import { fetchSessions, type SessionStatus } from '@/lib/api/scheduling'
import { fetchStudents } from '@/lib/api/catalog'
import { fetchUsers } from '@/lib/api/users'
import SessionDetailDrawer from './SessionDetailDrawer'
import { statusLabel } from '@/components/StatusBadge'
import { Card, CardContent } from '@/components/ui/card'
import { useMediaQuery } from '@/lib/useMediaQuery'

// Màu cho 8 trạng thái buổi học, lấy từ biến CSS để đổi theo theme
const STATUS_COLORS: Record<SessionStatus, { bg: string; border: string; text: string }> = {
  BOOKED: {
    bg: 'var(--color-blue-100)',
    border: 'var(--color-blue-500)',
    text: 'var(--color-blue-800)',
  },
  COMPLETED: {
    bg: 'var(--color-emerald-100)',
    border: 'var(--color-emerald-500)',
    text: 'var(--color-emerald-800)',
  },
  STUDENT_NO_SHOW: {
    bg: 'var(--color-rose-100)',
    border: 'var(--color-rose-500)',
    text: 'var(--color-rose-800)',
  },
  TEACHER_ABSENT: {
    bg: 'var(--color-indigo-100)',
    border: 'var(--color-indigo-500)',
    text: 'var(--color-indigo-800)',
  },
  CANCELLED_ON_TIME: {
    bg: 'var(--color-slate-100)',
    border: 'var(--color-slate-400)',
    text: 'var(--color-slate-600)',
  },
  CANCELLED_LATE: {
    bg: 'var(--color-rose-100)',
    border: 'var(--color-rose-600)',
    text: 'var(--color-rose-800)',
  },
  CANCELLED_SYSTEM: {
    bg: 'var(--color-slate-100)',
    border: 'var(--color-slate-500)',
    text: 'var(--color-slate-700)',
  },
  INTERRUPTED: {
    bg: 'var(--color-ochre-100)',
    border: 'var(--color-ochre-500)',
    text: 'var(--color-ochre-800)',
  },
}

export default function ScheduleCalendar() {
  const { me } = useAuth()
  const isStudent = me?.role === 'STUDENT'
  const isTeacher = me?.role === 'TEACHER'
  // Điện thoại: 7 cột của chế độ tuần quá hẹp để đọc, nên mặc định xem theo ngày
  const narrow = useMediaQuery('(max-width: 639px)')

  const isAdmin = me?.role === 'ADMIN'
  const [outcomePendingOnly, setOutcomePendingOnly] = useState(false)
  const [teacherFilter, setTeacherFilter] = useState('')
  const [studentFilter, setStudentFilter] = useState('')

  const { data: teachers = [] } = useQuery({
    queryKey: ['users', 'TEACHER'],
    queryFn: () => fetchUsers({ role: 'TEACHER' }),
    enabled: isAdmin,
  })
  const { data: students = [] } = useQuery({
    queryKey: ['students'],
    queryFn: () => fetchStudents(),
    enabled: isAdmin,
  })
  const [selectedSessionId, setSelectedSessionId] = useState<string | null>(null)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [visibleRange, setVisibleRange] = useState<{ from: string; to: string } | null>(null)

  const handleDatesSet = useCallback((arg: DatesSetArg) => {
    const from = arg.start.toISOString()
    const to = arg.end.toISOString()
    setVisibleRange((prev) => (prev && prev.from === from && prev.to === to ? prev : { from, to }))
  }, [])

  // Fetch danh sách buổi học theo khoảng thời gian đang xem trên FullCalendar
  const { data: sessions = [], isFetching } = useQuery({
    queryKey: [
      'my-sessions',
      me?.id,
      outcomePendingOnly,
      teacherFilter,
      studentFilter,
      outcomePendingOnly ? null : visibleRange?.from,
      outcomePendingOnly ? null : visibleRange?.to,
    ],
    queryFn: () =>
      fetchSessions({
        from: outcomePendingOnly ? undefined : visibleRange?.from,
        to: outcomePendingOnly ? undefined : visibleRange?.to,
        teacherId: isTeacher ? me?.id : teacherFilter || undefined,
        studentId: isStudent ? me?.id : studentFilter || undefined,
        outcomePending: outcomePendingOnly ? true : undefined,
        size: 500,
      }),
    enabled: !!me?.id && (outcomePendingOnly || !!visibleRange),
    placeholderData: keepPreviousData,
  })

  const calendarEvents = sessions.map((s) => {
    const style = STATUS_COLORS[s.status] || STATUS_COLORS.BOOKED
    return {
      id: s.id,
      title: statusLabel(s.status),
      start: s.startsAt,
      end: s.endsAt,
      backgroundColor: style.bg,
      borderColor: style.border,
      textColor: style.text,
      extendedProps: s,
    }
  })

  const handleEventClick = (info: any) => {
    setSelectedSessionId(info.event.id)
    setDrawerOpen(true)
  }

  return (
    <div className="space-y-6 max-w-6xl mx-auto p-4 sm:p-6">
      {/* Header & Bộ lọc */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 flex items-center gap-2">
            {isTeacher
              ? 'Lịch giảng dạy 1 kèm 1'
              : isStudent
                ? 'Lịch học cá nhân'
                : 'Quản lý Lịch toàn hệ thống'}
          </h1>
          <p className="text-sm text-slate-500 mt-1">
            Hiển thị theo múi giờ: <strong>{me?.timezone || 'Asia/Ho_Chi_Minh'}</strong>. Bấm vào
            buổi học để xem chi tiết hoặc vào lớp.
          </p>
        </div>

        {/* Lọc buổi chưa chốt (cho GV và Admin) */}
        {!isStudent && (
          <div className="flex flex-wrap items-center gap-2 bg-slate-50 border p-2 rounded-xl text-xs">
            {isAdmin && (
              <>
                <select
                  aria-label="Lọc theo giáo viên"
                  value={teacherFilter}
                  onChange={(e) => setTeacherFilter(e.target.value)}
                  className="h-8 px-2 rounded-lg border bg-white"
                >
                  <option value="">Tất cả giáo viên</option>
                  {teachers.map((t) => (
                    <option key={t.id} value={t.id}>
                      {t.fullName}
                    </option>
                  ))}
                </select>
                <select
                  aria-label="Lọc theo học viên"
                  value={studentFilter}
                  onChange={(e) => setStudentFilter(e.target.value)}
                  className="h-8 px-2 rounded-lg border bg-white"
                >
                  <option value="">Tất cả học viên</option>
                  {students.map((s) => (
                    <option key={s.id} value={s.id}>
                      {s.fullName}
                    </option>
                  ))}
                </select>
              </>
            )}
            <label className="flex items-center gap-1.5 cursor-pointer font-medium text-slate-700">
              <input
                type="checkbox"
                checked={outcomePendingOnly}
                onChange={(e) => setOutcomePendingOnly(e.target.checked)}
                className="rounded text-indigo-600 focus:ring-indigo-500"
              />
              Chỉ hiện buổi chưa chốt kết quả
            </label>
          </div>
        )}
      </div>

      {/* Chú giải trạng thái */}
      <div className="flex flex-wrap items-center gap-2 p-3 bg-white border rounded-xl text-xs text-slate-600">
        <span className="font-semibold text-slate-700">Trạng thái:</span>
        <span className="flex items-center gap-1">
          <span className="w-2.5 h-2.5 rounded-full bg-blue-500"></span> Đã đặt (Sắp diễn ra)
        </span>
        <span className="flex items-center gap-1">
          <span className="w-2.5 h-2.5 rounded-full bg-emerald-500"></span> Hoàn thành
        </span>
        <span className="flex items-center gap-1">
          <span className="w-2.5 h-2.5 rounded-full bg-red-500"></span> Vắng mặt / Hủy muộn
        </span>
        <span className="flex items-center gap-1">
          <span className="w-2.5 h-2.5 rounded-full bg-slate-400"></span> Đã hủy đúng hạn
        </span>
      </div>

      {/* Lịch FullCalendar — luôn giữ mounted để chuyển tuần/tháng không bị reset về hôm nay */}
      <Card className="overflow-hidden">
        <CardContent className="p-4 sm:p-6 space-y-3">
          {isFetching && (
            <div className="flex justify-end">
              <span className="text-xs font-medium text-indigo-700 bg-indigo-50 px-2.5 py-1 rounded-full">
                Đang tải lịch…
              </span>
            </div>
          )}
          {sessions.length >= 500 && (
            <p
              role="status"
              className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-900"
            >
              Khoảng thời gian này có từ 500 buổi trở lên. Hãy lọc theo giáo viên/học viên hoặc
              chuyển sang chế độ Tuần/Ngày để xem đầy đủ.
            </p>
          )}
          <div
            className={`calendar-container transition-opacity ${isFetching ? 'opacity-60' : ''}`}
          >
            <FullCalendar
              // initialView chỉ đọc lúc mount: đổi khóa để dựng lại khi chuyển cỡ màn hình
              key={narrow ? 'narrow' : 'wide'}
              plugins={[dayGridPlugin, timeGridPlugin, interactionPlugin]}
              initialView={narrow ? 'timeGridDay' : 'timeGridWeek'}
              headerToolbar={
                narrow
                  ? { left: 'title', right: 'prev,next' }
                  : {
                      left: 'prev,next today',
                      center: 'title',
                      right: 'timeGridWeek,dayGridMonth,timeGridDay',
                    }
              }
              footerToolbar={narrow ? { left: 'today', right: 'timeGridDay,dayGridMonth' } : false}
              // ADM-003: nút lùi/tới dùng chữ thay font icon của FullCalendar (có máy hiện ô vuông)
              buttonIcons={false}
              buttonText={{
                prev: '‹ Trước',
                next: 'Sau ›',
                today: 'Hôm nay',
                month: 'Tháng',
                week: 'Tuần',
                day: 'Ngày',
              }}
              locale="vi"
              firstDay={1}
              slotMinTime="06:00:00"
              slotMaxTime="23:00:00"
              allDaySlot={false}
              events={calendarEvents}
              datesSet={handleDatesSet}
              eventClick={handleEventClick}
              height="auto"
              eventTimeFormat={{
                hour: '2-digit',
                minute: '2-digit',
                hour12: false,
              }}
            />
          </div>
        </CardContent>
      </Card>

      {/* Drawer chi tiết buổi học */}
      <SessionDetailDrawer
        sessionId={selectedSessionId}
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
      />
    </div>
  )
}
