import { createContext, useContext } from 'react'
import type { ValidationIssue } from '@/lib/api/types'

// Lỗi kiểm của bản nháp (`issues` từ PUT /draft hoặc 422 TEST_INVALID khi xuất bản).
// Quy ước `path` theo chỉ số mảng của bản nháp, ví dụ:
//   durationMinutes · cefrBands · groups · groups[2].audioAssetId · groups[2].passage
//   groups[0].questions[1].options · groups[0].questions[1].options[2].text · ...points · ...skill
// Mỗi ô của trình soạn mang `data-path` tương ứng để bấm lỗi thì nhảy tới.

export const IssuesContext = createContext<ValidationIssue[]>([])

/** Thông điệp lỗi của đúng ô `path` (nếu có), để gắn `aria-invalid` và hiện dưới ô. */
export function useFieldIssue(path: string): string | undefined {
  const issues = useContext(IssuesContext)
  return issues.find((issue) => issue.path === path)?.message
}

/** Path cha: `a.b[2].c` → `a.b[2]` → `a.b` → `a` → null. */
export function parentPath(path: string): string | null {
  const m = /^(.*)(\.[^.[\]]+|\[\d+\])$/.exec(path)
  return m && m[1] ? m[1] : null
}

const FOCUSABLE = 'input:not([type=hidden]), textarea, select, button, [tabindex]'

/**
 * Đưa focus tới ô gần nhất ứng với `path` (lùi dần lên cha nếu ô không tồn tại). Trả `true` khi
 * tìm thấy.
 */
export function focusPath(path: string, root: ParentNode = document): boolean {
  for (let p: string | null = path; p; p = parentPath(p)) {
    const el = root.querySelector<HTMLElement>(`[data-path="${p}"]`)
    if (!el) continue
    const target = el.matches('input, textarea, select, button')
      ? el
      : (el.querySelector<HTMLElement>(FOCUSABLE) ?? el)
    target.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
    target.focus()
    return true
  }
  return false
}
