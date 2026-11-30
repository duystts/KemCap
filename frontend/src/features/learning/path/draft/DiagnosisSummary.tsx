import type { DiagnosisSnapshot } from '@/lib/api/learning'
import {
  cefrLabel,
  formatPoints,
  KNOWLEDGE_LABEL,
  SKILL_LABEL,
  SKILL_ORDER,
} from '@/features/tests/shared/labels'
import { formatVnDate } from '../vnDate'

/**
 * Tóm tắt chẩn đoán của lượt test đầu vào đã sinh bản nháp (FR-P11, UX-02): mức tổng, mức từng
 * kỹ năng, chủ đề yếu (sai/tổng), loại kiến thức, mức từ vựng, ngày làm. Chỉ đọc từ bản chụp lúc
 * sinh; không có đề, đáp án hay câu trả lời.
 */
export default function DiagnosisSummary({ diagnosis }: { diagnosis: DiagnosisSnapshot }) {
  return (
    <section
      aria-labelledby="diagnosis-summary-title"
      className="space-y-4 rounded-xl border border-border bg-muted/30 p-4"
    >
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 id="diagnosis-summary-title" className="font-serif text-base font-semibold">
          Tóm tắt chẩn đoán test đầu vào
        </h3>
        <p className="text-xs text-muted-foreground">
          Ngày làm test: {formatVnDate(diagnosis.submittedAt)}
        </p>
      </div>

      <p className="text-sm">
        Mức tổng: <strong>{cefrLabel(diagnosis.overallCefr)}</strong>
      </p>

      <ul aria-label="Mức theo kỹ năng" className="grid grid-cols-2 gap-2">
        {SKILL_ORDER.map((skill) => {
          const row = diagnosis.skills.find((s) => s.skill === skill)
          const notAssessed = diagnosis.notAssessed.includes(skill) || !row || !row.cefr
          return (
            <li key={skill} className="rounded-lg bg-white px-3 py-2">
              <span className="block text-xs text-muted-foreground">{SKILL_LABEL[skill]}</span>
              <span className="text-sm font-semibold">
                {notAssessed ? 'Chưa đánh giá' : cefrLabel(row?.cefr)}
              </span>
            </li>
          )
        })}
      </ul>

      <div className="space-y-4">
        <div className="space-y-1">
          <h4 className="text-sm font-semibold">Chủ đề yếu</h4>
          {diagnosis.weakTopics.length === 0 ? (
            <p className="text-sm text-muted-foreground">Không có chủ đề yếu.</p>
          ) : (
            <ol aria-label="Chủ đề yếu" className="list-decimal space-y-0.5 pl-5 text-sm">
              {diagnosis.weakTopics.map((t) => (
                <li key={t.topicId}>
                  {t.name} — sai {t.wrong}/{t.total}
                </li>
              ))}
            </ol>
          )}
        </div>

        <div className="space-y-1">
          <h4 className="text-sm font-semibold">Loại kiến thức</h4>
          {diagnosis.knowledge.length === 0 ? (
            <p className="text-sm text-muted-foreground">Không có dữ liệu.</p>
          ) : (
            <ul aria-label="Điểm theo loại kiến thức" className="space-y-0.5 text-sm">
              {diagnosis.knowledge.map((k) => (
                <li key={k.knowledge}>
                  {KNOWLEDGE_LABEL[k.knowledge]} — đúng {formatPoints(k.earned)}/
                  {formatPoints(k.max)} điểm
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="space-y-1">
          <h4 className="text-sm font-semibold">Mức từ vựng ước lượng</h4>
          <p className="text-sm">
            {diagnosis.vocabLevel ? cefrLabel(diagnosis.vocabLevel) : 'Chưa đủ dữ liệu'}
          </p>
          <p className="text-xs text-muted-foreground">
            Từ học viên đánh dấu chưa biết: {diagnosis.unknownWords.length}
          </p>
        </div>
      </div>
    </section>
  )
}
