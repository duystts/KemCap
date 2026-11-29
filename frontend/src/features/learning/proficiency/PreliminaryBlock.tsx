import { Link } from 'react-router'
import type { PreliminaryProficiency } from '@/lib/api/types'
import { cefrLabel, SKILL_LABEL, SKILL_ORDER } from '@/features/tests/shared/labels'

/**
 * Khối "Trình độ sơ bộ (test thử)" trong hồ sơ năng lực (FR-S19, FR-S31; S-US3.9, S-US3.12 AC5):
 * nguồn, ngày làm, CEFR theo kỹ năng, chủ đề yếu, mức từ vựng. Là nhãn phụ, đặt dưới khối kiểm tra
 * chính thức và không thay kiểm tra chính thức. `attemptHref` cho link "Xem bài làm" tới trang bài
 * làm theo vai trò người xem (review B3b F3).
 */
export function PreliminaryBlock({
  preliminary,
  hasOfficial,
  attemptHref,
}: {
  preliminary: PreliminaryProficiency
  hasOfficial: boolean
  attemptHref?: (attemptId: string) => string
}) {
  // Nhân chéo số nguyên, không chia (cùng thứ tự với backend)
  const weakTopics = [...(preliminary.weakTopics ?? [])].sort(
    (a, b) => b.wrong * a.total - a.wrong * b.total || b.wrong - a.wrong,
  )
  return (
    <section
      aria-labelledby="preliminary-title"
      className="space-y-4 rounded-xl border border-dashed border-border bg-white p-5"
    >
      <div className="space-y-1">
        <h2 id="preliminary-title" className="font-serif text-base font-semibold">
          Trình độ sơ bộ (test thử)
        </h2>
        <p className="text-xs text-muted-foreground">
          Nguồn: Test thử trình độ · Ngày làm{' '}
          {new Date(preliminary.submittedAt).toLocaleDateString('vi-VN')}
        </p>
        <p className="text-xs text-muted-foreground">
          {hasOfficial
            ? 'Kết quả tham khảo; kiểm tra đầu vào chính thức ở trên là nguồn chính.'
            : 'Kết quả tham khảo, chưa phải kiểm tra đầu vào chính thức của giáo viên.'}
        </p>
        {attemptHref && (
          <Link
            to={attemptHref(preliminary.attemptId)}
            className="inline-block text-sm font-medium text-primary hover:underline"
          >
            Xem bài làm
          </Link>
        )}
      </div>

      <ul aria-label="Mức theo kỹ năng" className="grid grid-cols-2 gap-2 sm:grid-cols-5">
        {SKILL_ORDER.map((skill) => {
          const row = preliminary.skills.find((s) => s.skill === skill)
          const value = !row ? 'Chưa đánh giá' : row.pending ? 'Đang chờ chấm' : cefrLabel(row.cefr)
          return (
            <li key={skill} className="rounded-lg bg-muted/50 px-3 py-2">
              <span className="block text-xs text-muted-foreground">{SKILL_LABEL[skill]}</span>
              <span className="text-sm font-semibold">{value}</span>
            </li>
          )
        })}
      </ul>

      <div className="grid gap-4 sm:grid-cols-2">
        <div className="space-y-1">
          <h3 className="text-sm font-semibold">Chủ đề cần ôn</h3>
          {weakTopics.length === 0 ? (
            <p className="text-sm text-muted-foreground">Chưa thấy chủ đề yếu rõ rệt.</p>
          ) : (
            <ol aria-label="Chủ đề yếu" className="list-decimal space-y-0.5 pl-5 text-sm">
              {weakTopics.map((t) => (
                <li key={t.topicId}>
                  {t.name} — sai {t.wrong}/{t.total}
                </li>
              ))}
            </ol>
          )}
        </div>
        <div className="space-y-1">
          <h3 className="text-sm font-semibold">Mức từ vựng ước lượng</h3>
          <p className="text-sm">
            {preliminary.vocabLevel ? cefrLabel(preliminary.vocabLevel) : 'Chưa đủ dữ liệu'}
          </p>
        </div>
      </div>
    </section>
  )
}
