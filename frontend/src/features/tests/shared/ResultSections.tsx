import type {
  AttemptAnswerResult,
  AttemptResult,
  Diagnosis,
  PaperQuestion,
  VocabLevel,
  WordCefr,
} from '@/lib/api/types'
import { cefrLabel, formatPoints, KNOWLEDGE_LABEL, SKILL_LABEL, SKILL_ORDER } from './labels'

// Các khối kết quả dùng chung cho trang kết quả của người làm (U6) và trang bài làm của nhân sự
// (GradeAttemptPage, review B3b F3). Không bao giờ hiện đáp án đúng của lượt PLACEMENT (FR-S20).

const WORD_LEVEL_ORDER: WordCefr[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2', 'ABOVE_B2']

/** Người xem kết quả: người làm (xưng "bạn") hoặc nhân sự (giáo vụ, giáo viên). */
export type ResultAudience = 'taker' | 'staff'

function percent(earned: number, max: number): string {
  return max > 0 ? `${Math.round((earned / max) * 100)}%` : '—'
}

/** Thang 0–10 luôn một chữ số thập phân (FR-S26: làm tròn 0,1). */
function formatScore10(value: number): string {
  return value.toLocaleString('vi-VN', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
}

/**
 * Mức tổng (test đầu vào) hoặc điểm thang 10 (bài được giao, FR-S26), điểm và bảng kỹ năng
 * (FR-S17).
 */
export function ResultSummary({ result }: { result: AttemptResult }) {
  const isPlacement = result.source === 'PLACEMENT'
  return (
    <section className="space-y-4 rounded-xl border border-border bg-white p-5">
      <dl className="grid grid-cols-2 gap-4">
        {isPlacement ? (
          <div>
            <dt className="text-sm text-muted-foreground">Mức tổng tham khảo</dt>
            <dd className="font-serif text-2xl font-semibold">{cefrLabel(result.overallCefr)}</dd>
          </div>
        ) : (
          <div>
            <dt className="text-sm text-muted-foreground">Điểm thang 10</dt>
            <dd className="font-serif text-2xl font-semibold">
              {result.score10 != null ? (
                `${formatScore10(result.score10)}/10`
              ) : (
                <span className="text-base font-normal text-amber-700">Đang chờ chấm</span>
              )}
            </dd>
          </div>
        )}
        <div>
          <dt className="text-sm text-muted-foreground">Điểm</dt>
          <dd className="text-lg font-semibold">
            {formatPoints(result.score)}/{formatPoints(result.maxScore)}
          </dd>
        </div>
      </dl>
      <div className="overflow-x-auto">
        <table aria-label="Kết quả theo kỹ năng" className="w-full text-left text-sm">
          <thead className="text-muted-foreground">
            <tr className="border-b border-border">
              <th scope="col" className="py-2 pr-3 font-medium">
                Kỹ năng
              </th>
              <th scope="col" className="py-2 pr-3 font-medium">
                Điểm
              </th>
              <th scope="col" className="py-2 font-medium">
                Mức CEFR
              </th>
            </tr>
          </thead>
          <tbody>
            {SKILL_ORDER.map((skill) => {
              const row = result.skills.find((s) => s.skill === skill)
              return (
                <tr key={skill} className="border-b border-border last:border-0">
                  <th scope="row" className="py-2 pr-3 font-medium">
                    {SKILL_LABEL[skill]}
                  </th>
                  <td className="py-2 pr-3 tabular-nums">
                    {row ? `${formatPoints(row.earned)}/${formatPoints(row.max)}` : '—'}
                  </td>
                  <td className="py-2">
                    {!row ? (
                      <span className="text-muted-foreground">Chưa đánh giá</span>
                    ) : row.pending ? (
                      <span className="text-amber-700">Đang chờ chấm</span>
                    ) : (
                      <span className="font-semibold">{cefrLabel(row.cefr)}</span>
                    )}
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>
    </section>
  )
}

/** Điểm, nhận xét (và đáp án khi bài cho xem) dưới mỗi câu của bài làm. */
export function AnswerFooter({
  question,
  answer,
  revealAllowed,
}: {
  question: PaperQuestion
  answer: AttemptAnswerResult | undefined
  revealAllowed: boolean
}) {
  const letters = (ids: string[]) =>
    question.options
      .map((o, i) => (ids.includes(o.id) ? String.fromCharCode(65 + i) : null))
      .filter(Boolean)
      .join(', ')
  return (
    <div className="space-y-0.5 text-sm">
      {/* Test đầu vào và bài "Cả hai" được giao không trả điểm từng câu trắc nghiệm (không lộ đáp án, M-2) → không hiện dòng điểm */}
      {(answer?.points != null || question.type === 'ESSAY') && (
        <p className="text-muted-foreground">
          {answer?.points == null
            ? 'Đang chờ chấm'
            : `Điểm: ${formatPoints(answer.points)}/${formatPoints(question.points)}`}
        </p>
      )}
      {answer?.graderComment && <p>Nhận xét: {answer.graderComment}</p>}
      {revealAllowed && answer?.correctOptionIds && answer.correctOptionIds.length > 0 && (
        <p className="text-emerald-800">Đáp án đúng: {letters(answer.correctOptionIds)}</p>
      )}
      {revealAllowed && answer?.explanation && (
        <p className="text-muted-foreground">Giải thích: {answer.explanation}</p>
      )}
    </div>
  )
}

export function AnswersWithoutPaper({ answers }: { answers: AttemptAnswerResult[] }) {
  return (
    <ol className="space-y-2 text-sm">
      {answers.map((a, i) => (
        <li key={a.questionId} className="rounded-lg border border-border bg-white px-3 py-2">
          <span className="font-semibold">Câu {i + 1}.</span>{' '}
          {a.points != null
            ? `Điểm: ${formatPoints(a.points)}`
            : a.yourAnswer.textAnswer
              ? 'Đang chờ chấm'
              : null}
          {a.yourAnswer.textAnswer && (
            <p className="whitespace-pre-wrap">{a.yourAnswer.textAnswer}</p>
          )}
          {a.graderComment && <p>Nhận xét: {a.graderComment}</p>}
        </li>
      ))}
    </ol>
  )
}

/** Chẩn đoán của lượt PLACEMENT (FR-S31): loại kiến thức, chủ đề yếu, từ vựng, từ đã đánh dấu. */
export function DiagnosisSection({
  diagnosis,
  vocabLevel,
  markedWords,
  wordLevels,
  audience = 'taker',
}: {
  diagnosis: Diagnosis
  vocabLevel: VocabLevel | null
  markedWords: string[]
  wordLevels: Record<string, WordCefr>
  audience?: ResultAudience
}) {
  const staff = audience === 'staff'
  // Nhân chéo số nguyên, không chia (cùng thứ tự với backend)
  const weakTopics = [...diagnosis.weakTopics].sort(
    (a, b) => b.wrong * a.total - a.wrong * b.total || b.wrong - a.wrong,
  )
  const groups = new Map<WordCefr | null, string[]>()
  for (const word of markedWords) {
    const level = wordLevels[word] ?? null
    groups.set(level, [...(groups.get(level) ?? []), word])
  }
  const orderedLevels = [
    ...WORD_LEVEL_ORDER.filter((l) => groups.has(l)),
    ...(groups.has(null) ? [null] : []),
  ]
  const vocabCorrect = diagnosis.vocabCorrect

  return (
    <section
      aria-labelledby="result-diagnosis"
      className="space-y-5 rounded-xl border border-border bg-white p-5"
    >
      <div className="space-y-1">
        <h2 id="result-diagnosis" className="font-serif text-xl font-semibold">
          Chẩn đoán
        </h2>
        <p className="text-sm text-muted-foreground">
          {staff
            ? 'Tính theo nhãn mức, loại kiến thức và chủ đề của từng câu. Đây là kết quả sơ bộ, chỉ để tham khảo.'
            : 'Tính theo nhãn mức, loại kiến thức và chủ đề của từng câu. Đây là kết quả sơ bộ để bạn và giáo viên tham khảo.'}
        </p>
      </div>

      <div className="space-y-2">
        <h3 className="font-semibold">Theo loại kiến thức</h3>
        <ul aria-label="Theo loại kiến thức" className="space-y-2">
          {diagnosis.knowledge.map((k) => (
            <li key={k.knowledge} className="space-y-1">
              <div className="flex items-baseline justify-between gap-2 text-sm">
                <span>{KNOWLEDGE_LABEL[k.knowledge]}</span>
                <span className="tabular-nums">
                  {formatPoints(k.earned)}/{formatPoints(k.max)} ({percent(k.earned, k.max)})
                </span>
              </div>
              <div className="h-1.5 overflow-hidden rounded-full bg-muted" aria-hidden="true">
                <div
                  className="h-full rounded-full bg-primary"
                  style={{ width: k.max > 0 ? `${(k.earned / k.max) * 100}%` : 0 }}
                />
              </div>
            </li>
          ))}
        </ul>
      </div>

      <div className="space-y-2">
        <h3 className="font-semibold">Chủ đề cần ôn</h3>
        {weakTopics.length === 0 ? (
          // Không viết cứng ngưỡng (số câu, tỷ lệ sai): ngưỡng đổi được qua cấu hình (review B3b F8)
          <p className="text-sm text-muted-foreground">
            Chưa thấy chủ đề yếu rõ rệt (chủ đề yếu là chủ đề có đủ số câu và tỷ lệ sai từ ngưỡng
            trung tâm đặt ra).
          </p>
        ) : (
          <ol aria-label="Chủ đề yếu" className="list-decimal space-y-1 pl-5 text-sm">
            {weakTopics.map((t) => (
              <li key={t.topicId}>
                {t.name} — sai {t.wrong}/{t.total}
              </li>
            ))}
          </ol>
        )}
      </div>

      <div role="group" aria-label="Từ vựng" className="space-y-2">
        <h3 className="font-semibold">Từ vựng</h3>
        <dl className="grid grid-cols-2 gap-3">
          <div className="rounded-lg bg-muted/50 p-3">
            <dt className="text-sm text-muted-foreground">Mức từ vựng ước lượng</dt>
            <dd className="font-serif text-xl font-semibold">
              {vocabLevel ? cefrLabel(vocabLevel) : 'Chưa đủ dữ liệu'}
            </dd>
          </div>
          <div className="rounded-lg bg-muted/50 p-3">
            <dt className="text-sm text-muted-foreground">Câu Từ vựng đúng</dt>
            {vocabCorrect ? (
              <dd className="text-xl font-semibold tabular-nums">
                {formatPoints(vocabCorrect.earned)}/{formatPoints(vocabCorrect.max)}
              </dd>
            ) : (
              <dd className="text-sm font-medium">Bài không có câu Từ vựng</dd>
            )}
          </div>
        </dl>
        <p className="text-xs text-muted-foreground">
          {staff
            ? 'Mức từ vựng ước lượng dựa trên những từ người làm đánh dấu chưa hiểu; nên xem cùng tỷ lệ đúng của câu Từ vựng.'
            : 'Mức từ vựng ước lượng dựa trên những từ bạn đánh dấu chưa hiểu; nên xem cùng tỷ lệ đúng của câu Từ vựng.'}
        </p>
      </div>

      <div role="group" aria-label="Từ đã đánh dấu" className="space-y-2">
        <h3 className="font-semibold">Từ đã đánh dấu</h3>
        {markedWords.length === 0 ? (
          <p className="text-sm text-muted-foreground">
            {staff
              ? 'Người làm chưa đánh dấu từ nào.'
              : 'Bạn chưa đánh dấu từ nào. Có thể chạm vào từ chưa hiểu trong phần bài làm bên dưới.'}
          </p>
        ) : (
          <div className="space-y-2">
            {orderedLevels.map((level) => {
              const name = level ? cefrLabel(level) : 'Đang xác định mức'
              return (
                <div key={level ?? 'unknown'} className="flex flex-wrap items-baseline gap-2">
                  <span className="w-28 shrink-0 text-sm font-medium">{name}</span>
                  <ul aria-label={name} className="flex flex-wrap gap-1.5">
                    {(groups.get(level) ?? []).map((word) => (
                      <li key={word} className="rounded-md bg-amber-100 px-2 py-0.5 text-sm">
                        {word}
                      </li>
                    ))}
                  </ul>
                </div>
              )
            })}
          </div>
        )}
      </div>
    </section>
  )
}
