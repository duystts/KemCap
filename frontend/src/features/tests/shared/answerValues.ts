import type { AttemptAnswerResult } from '@/lib/api/types'
import type { AnswerValue } from './QuestionRenderer'

/** Câu trả lời đã lưu của kết quả, theo dạng `value` của `QuestionRenderer`. */
export function answerValues(answers: AttemptAnswerResult[]): Record<string, AnswerValue> {
  return Object.fromEntries(
    answers.map((a) => [
      a.questionId,
      {
        selectedOptionIds: a.yourAnswer.selectedOptionIds ?? undefined,
        textAnswer: a.yourAnswer.textAnswer ?? undefined,
      },
    ]),
  )
}
