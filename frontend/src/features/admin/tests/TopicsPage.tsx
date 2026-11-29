import { useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { createTestTopic, listTestTopics, updateTestTopic } from '@/lib/api/tests'
import type { TestTopic } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { EmptyState } from '@/components/EmptyState'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { cn } from '@/lib/utils'

type Filter = 'all' | 'active' | 'inactive'

const FILTERS: [Filter, string][] = [
  ['all', 'Tất cả'],
  ['active', 'Đang dùng'],
  ['inactive', 'Ngừng dùng'],
]

const MAX_NAME = 100

/**
 * Danh mục chủ đề câu hỏi (S-US2.16, FR-S29): giáo vụ thêm, đổi tên, ngừng dùng hoặc dùng lại.
 * Không có xóa: câu đã gắn chủ đề giữ nguyên nhãn, chủ đề ngừng dùng không hiện để chọn mới.
 */
export default function TopicsPage() {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const topics = useQuery({ queryKey: ['test-topics'], queryFn: () => listTestTopics() })
  const [filter, setFilter] = useState<Filter>('all')
  const [name, setName] = useState('')
  const [nameError, setNameError] = useState<string | null>(null)

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['test-topics'] })

  const create = useMutation({
    mutationFn: (value: string) => createTestTopic(value),
    onSuccess: async (topic) => {
      setName('')
      setNameError(null)
      toast.success(`Đã thêm chủ đề "${topic.name}"`)
      await refresh()
    },
    onError: (err) => setNameError(errorMessage(err)),
  })

  const onCreate = (e: FormEvent) => {
    e.preventDefault()
    const value = name.trim()
    if (!value) {
      setNameError('Chưa nhập tên chủ đề.')
      return
    }
    if (value.length > MAX_NAME) {
      setNameError(`Tên chủ đề tối đa ${MAX_NAME} ký tự.`)
      return
    }
    create.mutate(value)
  }

  if (topics.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(topics.error)}
      </p>
    )
  }
  if (!topics.data) return <p className="text-sm text-muted-foreground">Đang tải…</p>

  const shown = topics.data.filter(
    (t) => filter === 'all' || (filter === 'active' ? t.active : !t.active),
  )
  const activeCount = topics.data.filter((t) => t.active).length

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div className="space-y-1">
        <Link to="/admin/tests" className="text-sm text-muted-foreground hover:underline">
          Thư viện bài kiểm tra
        </Link>
        <h1 className="font-serif text-2xl font-semibold">Chủ đề câu hỏi</h1>
        <p className="text-sm text-muted-foreground">
          Người soạn gắn chủ đề cho từng câu để kết quả test chỉ ra học viên yếu ở đâu (ví dụ giới
          từ, quá khứ đơn). Chủ đề ngừng dùng vẫn giữ trên các câu cũ nhưng không chọn mới được.
        </p>
      </div>

      <form
        onSubmit={onCreate}
        className="space-y-2 rounded-xl border border-border bg-white p-5 shadow-sm"
        noValidate
      >
        <label htmlFor="topic-name" className="block text-sm font-medium">
          Thêm chủ đề
        </label>
        <div className="flex flex-wrap gap-2">
          <Input
            id="topic-name"
            className="h-9 min-w-56 flex-1"
            placeholder="Ví dụ: Hiện tại hoàn thành"
            maxLength={MAX_NAME + 20}
            value={name}
            aria-invalid={nameError ? true : undefined}
            aria-describedby={nameError ? 'topic-name-error' : undefined}
            onChange={(e) => {
              setName(e.target.value)
              setNameError(null)
            }}
          />
          <Button type="submit" disabled={create.isPending}>
            {create.isPending ? 'Đang thêm…' : 'Thêm'}
          </Button>
        </div>
        {nameError && (
          <p id="topic-name-error" className="text-xs text-destructive">
            {nameError}
          </p>
        )}
      </form>

      <section aria-labelledby="topic-list-title" className="space-y-3">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 id="topic-list-title" className="font-serif text-lg font-semibold">
            Danh mục ({activeCount} đang dùng / {topics.data.length})
          </h2>
          <div role="group" aria-label="Lọc chủ đề" className="flex gap-1">
            {FILTERS.map(([value, label]) => (
              <Button
                key={value}
                type="button"
                size="sm"
                variant={filter === value ? 'default' : 'outline'}
                aria-pressed={filter === value}
                onClick={() => setFilter(value)}
              >
                {label}
              </Button>
            ))}
          </div>
        </div>
        {shown.length === 0 ? (
          <EmptyState
            title="Chưa có chủ đề nào"
            description={
              filter === 'all'
                ? 'Thêm chủ đề đầu tiên ở ô phía trên.'
                : 'Không có chủ đề nào ở trạng thái này.'
            }
          />
        ) : (
          <ul className="divide-y divide-border rounded-xl border border-border bg-white shadow-sm">
            {shown.map((topic) => (
              <TopicRow key={topic.id} topic={topic} onSaved={refresh} onError={showError} />
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}

function TopicRow({
  topic,
  onSaved,
  onError,
}: {
  topic: TestTopic
  onSaved: () => Promise<unknown>
  onError: (err: unknown) => void
}) {
  const [editing, setEditing] = useState(false)
  const [draft, setDraft] = useState(topic.name)
  const [error, setError] = useState<string | null>(null)

  const update = useMutation({
    mutationFn: (patch: { name?: string; active?: boolean }) => updateTestTopic(topic.id, patch),
    onSuccess: async (updated, patch) => {
      setEditing(false)
      setError(null)
      if (patch.active === false) toast.success(`Đã ngừng dùng "${updated.name}"`)
      else if (patch.active === true) toast.success(`Đã dùng lại "${updated.name}"`)
      else toast.success(`Đã đổi tên thành "${updated.name}"`)
      await onSaved()
    },
    onError: (err, patch) => {
      if (patch.name !== undefined) setError(errorMessage(err))
      else onError(err)
    },
  })

  const onRename = (e: FormEvent) => {
    e.preventDefault()
    const value = draft.trim()
    if (!value) {
      setError('Chưa nhập tên chủ đề.')
      return
    }
    if (value.length > MAX_NAME) {
      setError(`Tên chủ đề tối đa ${MAX_NAME} ký tự.`)
      return
    }
    if (value === topic.name) {
      setEditing(false)
      return
    }
    update.mutate({ name: value })
  }

  return (
    <li className="flex flex-wrap items-center gap-3 px-4 py-3">
      {editing ? (
        <form onSubmit={onRename} className="flex flex-1 flex-wrap items-center gap-2" noValidate>
          <Input
            aria-label={`Tên mới cho chủ đề ${topic.name}`}
            className="h-8 min-w-48 flex-1"
            value={draft}
            autoFocus
            aria-invalid={error ? true : undefined}
            onChange={(e) => {
              setDraft(e.target.value)
              setError(null)
            }}
          />
          <Button type="submit" size="sm" disabled={update.isPending}>
            Lưu
          </Button>
          <Button
            type="button"
            size="sm"
            variant="ghost"
            onClick={() => {
              setEditing(false)
              setDraft(topic.name)
              setError(null)
            }}
          >
            Hủy
          </Button>
          {error && <p className="w-full text-xs text-destructive">{error}</p>}
        </form>
      ) : (
        <>
          <span className={cn('flex-1 text-sm', !topic.active && 'text-muted-foreground')}>
            {topic.name}
          </span>
          <span
            className={cn(
              'rounded-full px-2.5 py-0.5 text-xs font-medium',
              topic.active ? 'bg-emerald-100 text-emerald-800' : 'bg-slate-100 text-slate-700',
            )}
          >
            {topic.active ? 'Đang dùng' : 'Ngừng dùng'}
          </span>
          <Button
            type="button"
            size="sm"
            variant="ghost"
            aria-label={`Đổi tên chủ đề ${topic.name}`}
            onClick={() => {
              setDraft(topic.name)
              setEditing(true)
            }}
          >
            Đổi tên
          </Button>
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={update.isPending}
            aria-label={`${topic.active ? 'Ngừng dùng' : 'Dùng lại'} chủ đề ${topic.name}`}
            onClick={() => update.mutate({ active: !topic.active })}
          >
            {topic.active ? 'Ngừng dùng' : 'Dùng lại'}
          </Button>
        </>
      )}
    </li>
  )
}
