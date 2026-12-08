import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { toast } from 'sonner'
import { saveUnknownWords } from '@/lib/api/tests'
import type { UnknownWordsResult } from '@/lib/api/types'
import type { TextContext } from './QuestionRenderer'
import { WordMarkerText } from './WordMarker'
import { MAX_WORDS_PER_QUESTION } from './wordTokens'

/**
 * Danh sách từ đã đánh dấu theo câu, lưu lên server theo từng câu (gửi cả danh sách, debounce),
 * request của cùng một câu đi tuần tự. Rời trang khi còn thay đổi chưa gửi thì gửi ngay.
 */
export function useUnknownWords(
  attemptId: string,
  initial: Record<string, string[]> | undefined,
  {
    debounceMs = 800,
    onSaved,
  }: {
    debounceMs?: number
    onSaved?: (questionId: string, result: UnknownWordsResult) => void
  } = {},
) {
  const [marked, setMarked] = useState<Record<string, string[]>>(() => initial ?? {})
  const latest = useRef(marked)
  const dirty = useRef(new Set<string>())
  const timers = useRef(new Map<string, ReturnType<typeof setTimeout>>())
  const chains = useRef(new Map<string, Promise<void>>())
  const onSavedRef = useRef(onSaved)
  const mounted = useRef(true)

  useEffect(() => {
    onSavedRef.current = onSaved
  })

  const send = useCallback(
    (questionId: string) => {
      timers.current.delete(questionId)
      const previous = chains.current.get(questionId) ?? Promise.resolve()
      const next = previous.then(async () => {
        if (!dirty.current.has(questionId)) return
        dirty.current.delete(questionId)
        const words = latest.current[questionId] ?? []
        try {
          const result = await saveUnknownWords(attemptId, questionId, words)
          if (mounted.current) onSavedRef.current?.(questionId, result)
        } catch {
          dirty.current.add(questionId)
          if (mounted.current) toast.error('Chưa lưu được từ đã đánh dấu. Hãy thử đánh dấu lại.')
        }
      })
      chains.current.set(questionId, next)
    },
    [attemptId],
  )

  const toggle = useCallback(
    (questionId: string, word: string) => {
      const current = latest.current[questionId] ?? []
      let nextList: string[]
      if (current.includes(word)) {
        nextList = current.filter((w) => w !== word)
      } else {
        if (current.length >= MAX_WORDS_PER_QUESTION) {
          toast.error(`Mỗi câu đánh dấu tối đa ${MAX_WORDS_PER_QUESTION} từ.`)
          return
        }
        nextList = [...current, word]
      }
      const next = { ...latest.current, [questionId]: nextList }
      latest.current = next
      setMarked(next)
      dirty.current.add(questionId)
      const pending = timers.current.get(questionId)
      if (pending) clearTimeout(pending)
      timers.current.set(
        questionId,
        setTimeout(() => send(questionId), debounceMs),
      )
    },
    [debounceMs, send],
  )

  useEffect(() => {
    mounted.current = true
    const pendingTimers = timers.current
    return () => {
      mounted.current = false
      for (const [questionId, timer] of pendingTimers) {
        clearTimeout(timer)
        send(questionId)
      }
      pendingTimers.clear()
    }
  }, [send])

  const sets = useMemo(
    () => Object.fromEntries(Object.entries(marked).map(([id, words]) => [id, new Set(words)])),
    [marked],
  )
  const markedSet = useCallback(
    (questionId: string): ReadonlySet<string> | undefined => sets[questionId],
    [sets],
  )

  return { marked, markedSet, toggle }
}

/** Nối `useUnknownWords` vào `QuestionRenderer.renderText`. */
export function markerRenderText(
  marker: Pick<ReturnType<typeof useUnknownWords>, 'markedSet' | 'toggle'>,
  active: boolean,
): (text: string, ctx: TextContext) => ReactNode {
  return function renderText(text, ctx) {
    return (
      <WordMarkerText
        text={text}
        marked={marker.markedSet(ctx.questionId)}
        onToggle={(word) => marker.toggle(ctx.questionId, word)}
        active={active}
      />
    )
  }
}
