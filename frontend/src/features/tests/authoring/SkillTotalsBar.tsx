import type { Cefr, TestSkill, TestTopic } from '@/lib/api/types'
import { formatPoints, SKILL_LABEL } from '../shared/labels'
import { CEFR_LEVELS, SKILLS } from './editorReducer'

/**
 * Số câu theo mức CEFR và theo chủ đề (S-US2.15), ngay dưới tổng điểm. Mức chưa có câu thì ẩn;
 * câu chưa gán mức đếm riêng để người soạn thấy còn thiếu bao nhiêu.
 */
export function LabelTotalsBar({
  levels,
  topics,
  catalog,
}: {
  levels: Record<Cefr | 'none', number>
  topics: Map<string, number>
  catalog: TestTopic[]
}) {
  const names = new Map(catalog.map((t) => [t.id, t.name]))
  const usedLevels = CEFR_LEVELS.filter((level) => levels[level] > 0)
  const topicEntries = [...topics.entries()]
    .map(([id, count]) => ({ id, count, name: names.get(id) ?? 'Chủ đề không xác định' }))
    .sort((a, b) => b.count - a.count || a.name.localeCompare(b.name, 'vi'))
  return (
    <section aria-label="Số câu theo mức và chủ đề" className="space-y-1 text-sm">
      <p className="flex flex-wrap items-baseline gap-x-4 gap-y-1">
        <span className="font-medium">Theo mức:</span>
        {usedLevels.length === 0 && (
          <span className="text-muted-foreground">chưa có câu nào gán mức</span>
        )}
        {usedLevels.map((level) => (
          <span key={level}>
            {level}: <strong>{levels[level]}</strong>
          </span>
        ))}
        {levels.none > 0 && (
          <span className="text-muted-foreground">
            Chưa gán mức: <strong>{levels.none}</strong>
          </span>
        )}
      </p>
      <p className="flex flex-wrap items-baseline gap-x-4 gap-y-1">
        <span className="font-medium">Theo chủ đề:</span>
        {topicEntries.length === 0 && (
          <span className="text-muted-foreground">chưa có câu nào gắn chủ đề</span>
        )}
        {topicEntries.map((t) => (
          <span key={t.id}>
            {t.name}: <strong>{t.count}</strong>
          </span>
        ))}
      </p>
    </section>
  )
}

/** Tổng điểm theo kỹ năng, luôn hiện trên đầu trình soạn (NFR-UX-01). */
export function SkillTotalsBar({
  totals,
  questionCount,
}: {
  totals: Record<TestSkill, number>
  questionCount: number
}) {
  const sum = SKILLS.reduce((acc, skill) => acc + totals[skill], 0)
  return (
    <section
      aria-label="Tổng điểm theo kỹ năng"
      className="flex flex-wrap items-baseline gap-x-5 gap-y-1 text-sm"
    >
      {SKILLS.map((skill) => (
        <span key={skill} className={totals[skill] === 0 ? 'text-muted-foreground' : undefined}>
          {SKILL_LABEL[skill]}: <strong>{formatPoints(totals[skill])}</strong>
        </span>
      ))}
      <span className="ml-auto">
        {questionCount} câu · Tổng <strong>{formatPoints(Math.round(sum * 100) / 100)}</strong> điểm
      </span>
    </section>
  )
}
