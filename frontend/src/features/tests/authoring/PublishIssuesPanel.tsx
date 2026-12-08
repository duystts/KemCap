import type { ValidationIssue } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { describePath, type EditorDraft } from './editorReducer'

/**
 * Danh sách lỗi của bản nháp (S-US2.9). Bấm một lỗi để nhảy tới ô cần sửa theo `path`.
 * `blocking` = vừa bị chặn xuất bản (422 TEST_INVALID); ngược lại là lỗi kiểm sớm khi tự lưu.
 */
export function PublishIssuesPanel({
  issues,
  draft,
  blocking,
  onJump,
  onClose,
}: {
  issues: ValidationIssue[]
  draft: EditorDraft
  blocking: boolean
  onJump: (path: string) => void
  onClose?: () => void
}) {
  if (issues.length === 0) return null
  return (
    <section
      aria-labelledby="publish-issues-title"
      className={
        blocking
          ? 'space-y-3 rounded-xl border border-rose-300 bg-rose-50 p-4'
          : 'space-y-3 rounded-xl border border-amber-200 bg-amber-50 p-4'
      }
    >
      <div className="flex items-start justify-between gap-3">
        <div>
          <h2 id="publish-issues-title" className="font-serif text-base font-semibold">
            {blocking
              ? `Chưa xuất bản được: còn ${issues.length} lỗi`
              : `Cần sửa ${issues.length} chỗ trước khi xuất bản`}
          </h2>
          <p className="text-xs text-muted-foreground">Bấm vào từng lỗi để tới đúng chỗ cần sửa.</p>
        </div>
        {onClose && (
          <Button type="button" variant="ghost" size="sm" onClick={onClose}>
            Ẩn
          </Button>
        )}
      </div>
      <ol className="space-y-1">
        {issues.map((issue, i) => (
          <li key={`${issue.path}-${issue.code}-${i}`}>
            <button
              type="button"
              className="w-full rounded-[var(--radius)] px-2 py-1.5 text-left text-sm hover:bg-white focus-visible:outline-2 focus-visible:outline-primary"
              onClick={() => onJump(issue.path)}
            >
              <span className="font-semibold">{describePath(draft, issue.path)}:</span>{' '}
              {issue.message}
            </button>
          </li>
        ))}
      </ol>
    </section>
  )
}
