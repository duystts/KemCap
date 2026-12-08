import { useQuery } from '@tanstack/react-query'
import { fetchMyTeacher } from '@/lib/api/catalog'

/**
 * Thẻ chữ tóm tắt giáo viên phụ trách (STU-005) phía trên lưới chọn giờ: tên, chuyên môn, giới
 * thiệu ngắn. Chỉ chữ, không ảnh đại diện hay biểu tượng. Chưa có giáo viên hoặc lỗi tải thì ẩn,
 * không cản việc đặt lịch.
 */
export default function MyTeacherCard() {
  const { data: teacher } = useQuery({
    queryKey: ['me', 'teacher'],
    queryFn: fetchMyTeacher,
    staleTime: 5 * 60_000,
  })
  if (!teacher) return null

  return (
    <section
      aria-labelledby="my-teacher-title"
      className="rounded-xl border border-slate-200 bg-white px-5 py-4 space-y-1.5"
    >
      <p className="text-xs uppercase tracking-wider text-slate-500">Giáo viên phụ trách</p>
      <h2 id="my-teacher-title" className="font-serif text-lg font-semibold text-slate-900">
        {teacher.fullName}
      </h2>
      {teacher.specialties.length > 0 && (
        <p className="text-sm text-slate-700">
          <span className="font-medium">Chuyên môn:</span> {teacher.specialties.join(', ')}
        </p>
      )}
      {teacher.bio && (
        <p className="text-sm text-slate-600 whitespace-pre-line line-clamp-3">{teacher.bio}</p>
      )}
    </section>
  )
}
