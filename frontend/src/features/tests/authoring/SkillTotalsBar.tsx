import type { TestSkill } from '@/lib/api/types'
import { formatPoints, SKILL_LABEL } from '../shared/labels'
import { SKILLS } from './editorReducer'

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
