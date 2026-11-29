import { Fragment, useMemo } from 'react'
import { cn } from '@/lib/utils'
import { tokenize } from './wordTokens'

// Đánh dấu từ chưa hiểu (FR-S30, S-US3.11, research R-21). Dùng chung cho trang làm bài và trang
// kết quả. Chỉ gửi từ lên server; không hiện mức của từ hay bất kỳ thông tin đúng/sai nào ở đây.

/**
 * Văn bản có thể đánh dấu từ. `active` thì mỗi từ là một nút bật/tắt (chuột, chạm, Enter, Space);
 * không `active` thì là chữ thường, từ đã đánh dấu vẫn được tô.
 */
export function WordMarkerText({
  text,
  marked,
  onToggle,
  active = false,
}: {
  text: string
  marked?: ReadonlySet<string>
  onToggle?: (word: string) => void
  active?: boolean
}) {
  const tokens = useMemo(() => tokenize(text), [text])
  return (
    <>
      {tokens.map((token, i) => {
        if (!token.word) return <Fragment key={i}>{token.text}</Fragment>
        const word = token.word
        const on = marked?.has(word) ?? false
        if (active && onToggle) {
          return (
            <button
              key={i}
              type="button"
              aria-pressed={on}
              onClick={(event) => {
                // Không để cú chạm lan lên khung lựa chọn (không chọn luôn đáp án)
                event.preventDefault()
                event.stopPropagation()
                onToggle(word)
              }}
              className={cn(
                'cursor-pointer rounded-sm underline decoration-muted-foreground/50 decoration-dotted underline-offset-4 hover:bg-amber-100 focus-visible:outline-2 focus-visible:outline-primary',
                on && 'bg-amber-200 decoration-transparent hover:bg-amber-200',
              )}
            >
              {token.text}
            </button>
          )
        }
        if (on) {
          return (
            <mark key={i} className="rounded-sm bg-amber-200 text-inherit">
              {token.text}
            </mark>
          )
        }
        return <Fragment key={i}>{token.text}</Fragment>
      })}
    </>
  )
}
