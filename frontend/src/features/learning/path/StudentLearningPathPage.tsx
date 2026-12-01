import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '@/app/AuthProvider'
import { fetchLearningPath } from '@/lib/api/learning'
import { Button } from '@/components/ui/button'
import LearningPathView from './LearningPathView'
import GoalsPanel from '../proficiency/GoalsPanel'
import ProficiencyPanel from '../proficiency/ProficiencyPanel'
import { formatVnDate } from './vnDate'

export default function StudentLearningPathPage() {
  const { me } = useAuth()
  const studentId = me?.id || ''
  const [printedAt] = useState(() => new Date().toISOString())
  // cùng khóa với LearningPathView nên không gọi API thêm lần nữa
  const path = useQuery({
    queryKey: ['learning-path', studentId],
    queryFn: () => fetchLearningPath(studentId),
    enabled: !!studentId,
  })

  if (!studentId) {
    return (
      <div className="p-8 text-center text-sm text-slate-400">Đang tải thông tin học viên…</div>
    )
  }

  return (
    <div className="learning-path-print space-y-8 max-w-7xl mx-auto p-4 sm:p-6 print:max-w-none print:space-y-4 print:p-0">
      {/* STU-004: in hoặc lưu PDF bằng hộp thoại in của trình duyệt; menu và nút được ẩn khi in */}
      {path.data && (
        <div className="flex flex-wrap items-center justify-between gap-3 print:hidden">
          <p className="text-sm text-slate-500">
            Bản in gồm lộ trình, mục tiêu và năng lực hiện tại, dùng để lưu hoặc gửi phụ huynh.
          </p>
          <Button type="button" variant="outline" onClick={() => window.print()}>
            In / Lưu PDF
          </Button>
        </div>
      )}
      <div className="hidden print:block">
        <p className="text-lg font-semibold">Lộ trình học tập của {me?.fullName}</p>
        <p className="text-xs text-slate-600">In ngày {formatVnDate(printedAt)}</p>
      </div>
      <LearningPathView studentId={studentId} canEdit={false} />
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 print:grid-cols-1 print:gap-4">
        <GoalsPanel studentId={studentId} canEdit={false} />
        <ProficiencyPanel
          studentId={studentId}
          canEdit={false}
          attemptHref={(attemptId) => `/student/attempts/${attemptId}/result`}
        />
      </div>
    </div>
  )
}
