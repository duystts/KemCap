import { useEffect, useId, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { useAuth } from '@/app/AuthProvider'
import { createTest, deleteTest, duplicateTest, listTests, unpublishTest } from '@/lib/api/tests'
import type { TestPurpose, TestScope, TestStatus, TestSummary } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { EmptyState } from '@/components/EmptyState'
import { DateTimeText } from '@/components/DateTimeText'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { cn } from '@/lib/utils'
import { PURPOSE_LABEL, SCOPE_LABEL, STATUS_CLASS, STATUS_LABEL } from '../shared/labels'

const selectClass = 'h-10 rounded-[var(--radius)] border border-border bg-white px-3 text-sm'

const linkButton =
  'inline-flex h-8 items-center rounded-[var(--radius)] px-3 text-sm font-medium hover:bg-muted'

type Confirm = { kind: 'delete' | 'unpublish'; test: TestSummary } | null

/** Thư viện bài kiểm tra cho giáo vụ (/admin/tests) và giáo viên (/teacher/tests) — S-US2.1, S-US5.1. */
export default function TestLibraryPage() {
  const { me } = useAuth()
  const isTeacher = me?.role === 'TEACHER'
  const base = isTeacher ? '/teacher' : '/admin'
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()

  const [purpose, setPurpose] = useState<TestPurpose | ''>('')
  const [status, setStatus] = useState<TestStatus | ''>('')
  const [scope, setScope] = useState<TestScope | ''>('')
  const [search, setSearch] = useState('')
  const [q, setQ] = useState('')
  const [creating, setCreating] = useState(false)
  const [confirm, setConfirm] = useState<Confirm>(null)

  useEffect(() => {
    const t = setTimeout(() => setQ(search.trim()), 300)
    return () => clearTimeout(t)
  }, [search])

  const params = {
    purpose: purpose || undefined,
    status: status || undefined,
    scope: scope || undefined,
    q: q || undefined,
  }
  const {
    data: tests = [],
    isLoading,
    isError,
    error,
  } = useQuery({
    queryKey: ['tests', 'list', params],
    queryFn: () => listTests(params),
  })

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['tests'] })

  const duplicate = useMutation({
    mutationFn: (test: TestSummary) => duplicateTest(test.id),
    onSuccess: (copy) => {
      void refresh()
      toast.success(`Đã tạo bản sao "${copy.title}"`)
      navigate(`${base}/tests/${copy.id}/edit`)
    },
    onError: showError,
  })

  const act = useMutation({
    mutationFn: ({ kind, test }: NonNullable<Confirm>) =>
      kind === 'delete' ? deleteTest(test.id) : unpublishTest(test.id).then(() => undefined),
    onSuccess: (_, { kind, test }) => {
      void refresh()
      toast.success(kind === 'delete' ? `Đã xóa "${test.title}"` : `Đã gỡ xuất bản "${test.title}"`)
      setConfirm(null)
    },
    onError: (err) => {
      showError(err)
      setConfirm(null)
    },
  })

  const canEdit = (t: TestSummary) => !isTeacher || t.ownerId === me?.id

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <h1 className="font-serif text-2xl font-semibold">Bài kiểm tra</h1>
          <p className="mt-1 text-sm text-muted-foreground">
            {isTeacher
              ? 'Bài riêng của bạn và các bài đã xuất bản trong thư viện chung. Nhân bản bài thư viện để chỉnh theo lớp.'
              : 'Thư viện chung và bài riêng của giáo viên. Soạn, xuất bản và quản lý phiên bản bài kiểm tra.'}
          </p>
        </div>
        <Button onClick={() => setCreating((v) => !v)} aria-expanded={creating}>
          Tạo bài
        </Button>
      </div>

      {creating && (
        <CreateTestForm
          isTeacher={isTeacher}
          onCancel={() => setCreating(false)}
          onCreated={(id) => {
            void refresh()
            navigate(`${base}/tests/${id}/edit`)
          }}
        />
      )}

      <div className="flex flex-wrap items-end gap-3" role="search">
        <Input
          type="search"
          aria-label="Tìm theo tên bài"
          placeholder="Tìm theo tên bài"
          className="w-64"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        <select
          aria-label="Lọc theo mục đích"
          className={selectClass}
          value={purpose}
          onChange={(e) => setPurpose(e.target.value as TestPurpose | '')}
        >
          <option value="">Mọi mục đích</option>
          {(Object.keys(PURPOSE_LABEL) as TestPurpose[]).map((p) => (
            <option key={p} value={p}>
              {PURPOSE_LABEL[p]}
            </option>
          ))}
        </select>
        <select
          aria-label="Lọc theo trạng thái"
          className={selectClass}
          value={status}
          onChange={(e) => setStatus(e.target.value as TestStatus | '')}
        >
          <option value="">Mọi trạng thái</option>
          {(Object.keys(STATUS_LABEL) as TestStatus[]).map((s) => (
            <option key={s} value={s}>
              {STATUS_LABEL[s]}
            </option>
          ))}
        </select>
        <select
          aria-label="Lọc theo phạm vi"
          className={selectClass}
          value={scope}
          onChange={(e) => setScope(e.target.value as TestScope | '')}
        >
          <option value="">Mọi phạm vi</option>
          {(Object.keys(SCOPE_LABEL) as TestScope[]).map((s) => (
            <option key={s} value={s}>
              {SCOPE_LABEL[s]}
            </option>
          ))}
        </select>
      </div>

      {isLoading ? (
        <p className="text-sm text-muted-foreground">Đang tải…</p>
      ) : isError ? (
        <p role="alert" className="text-sm text-destructive">
          {errorMessage(error)}
        </p>
      ) : tests.length === 0 ? (
        <EmptyState
          title="Chưa có bài kiểm tra phù hợp"
          description="Bấm Tạo bài để soạn bài đầu tiên, hoặc đổi bộ lọc."
        />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-white">
          <table className="w-full text-left text-sm">
            <thead className="bg-muted text-xs text-muted-foreground">
              <tr>
                <th className="px-4 py-3 font-medium">Tên bài</th>
                <th className="px-4 py-3 font-medium">Mục đích</th>
                <th className="px-4 py-3 font-medium">Phạm vi</th>
                <th className="px-4 py-3 font-medium">Trạng thái</th>
                <th className="px-4 py-3 font-medium">Phiên bản</th>
                <th className="px-4 py-3 font-medium">Cập nhật</th>
                <th className="px-4 py-3 font-medium">
                  <span className="sr-only">Thao tác</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {tests.map((t) => (
                <tr key={t.id} className="border-t border-border align-top">
                  <td className="px-4 py-3">
                    {canEdit(t) ? (
                      <Link
                        to={`${base}/tests/${t.id}/edit`}
                        className="font-medium text-slate-900 hover:text-primary hover:underline"
                      >
                        {t.title}
                      </Link>
                    ) : (
                      <span className="font-medium">{t.title}</span>
                    )}
                    {t.ownerName && (
                      <div className="text-xs text-muted-foreground">{t.ownerName}</div>
                    )}
                  </td>
                  <td className="px-4 py-3">{PURPOSE_LABEL[t.purpose]}</td>
                  <td className="px-4 py-3">{SCOPE_LABEL[t.scope]}</td>
                  <td className="px-4 py-3">
                    <span
                      className={cn(
                        'inline-flex whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium',
                        STATUS_CLASS[t.status],
                      )}
                    >
                      {STATUS_LABEL[t.status]}
                    </span>
                    {t.hasDraft && t.status !== 'DRAFT' && (
                      <div className="mt-1 text-xs text-muted-foreground">Có bản nháp đang sửa</div>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    {t.currentVersionNumber ? `Phiên bản ${t.currentVersionNumber}` : 'Chưa có'}
                  </td>
                  <td className="whitespace-nowrap px-4 py-3 text-muted-foreground">
                    <DateTimeText value={t.updatedAt} />
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex flex-wrap justify-end gap-1">
                      {canEdit(t) && (
                        <>
                          <Link
                            to={`${base}/tests/${t.id}/edit`}
                            className={linkButton}
                            aria-label={`Soạn ${t.title}`}
                          >
                            Soạn
                          </Link>
                          <Link
                            to={`${base}/tests/${t.id}/preview`}
                            className={linkButton}
                            aria-label={`Xem trước ${t.title}`}
                          >
                            Xem trước
                          </Link>
                        </>
                      )}
                      <Button
                        variant="ghost"
                        size="sm"
                        disabled={duplicate.isPending}
                        onClick={() => duplicate.mutate(t)}
                        aria-label={`Nhân bản ${t.title}`}
                      >
                        Nhân bản
                      </Button>
                      {canEdit(t) && t.status === 'PUBLISHED' && (
                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => setConfirm({ kind: 'unpublish', test: t })}
                          aria-label={`Gỡ xuất bản ${t.title}`}
                        >
                          Gỡ xuất bản
                        </Button>
                      )}
                      {canEdit(t) && t.currentVersionNumber === null && (
                        <Button
                          variant="ghost"
                          size="sm"
                          className="text-destructive"
                          onClick={() => setConfirm({ kind: 'delete', test: t })}
                          aria-label={`Xóa ${t.title}`}
                        >
                          Xóa
                        </Button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <ConfirmDialog
        open={confirm !== null}
        title={confirm?.kind === 'delete' ? 'Xóa bài kiểm tra?' : 'Gỡ xuất bản bài kiểm tra?'}
        description={
          confirm?.kind === 'delete'
            ? `Bài "${confirm.test.title}" chưa từng xuất bản sẽ bị xóa hẳn.`
            : `Bài "${confirm?.test.title ?? ''}" sẽ không giao mới được nữa. Các lần giao và lượt làm đã có vẫn giữ nguyên.`
        }
        confirmLabel={confirm?.kind === 'delete' ? 'Xóa' : 'Gỡ xuất bản'}
        destructive={confirm?.kind === 'delete'}
        busy={act.isPending}
        onConfirm={() => confirm && act.mutate(confirm)}
        onCancel={() => setConfirm(null)}
      />
    </div>
  )
}

function CreateTestForm({
  isTeacher,
  onCancel,
  onCreated,
}: {
  isTeacher: boolean
  onCancel: () => void
  onCreated: (id: string) => void
}) {
  const titleId = useId()
  const purposeId = useId()
  const [title, setTitle] = useState('')
  const [purpose, setPurpose] = useState<TestPurpose>(isTeacher ? 'TEACHING' : 'PLACEMENT')
  const [error, setError] = useState<string | null>(null)
  const create = useMutation({
    mutationFn: () => createTest({ title: title.trim(), purpose }),
    onSuccess: (test) => onCreated(test.id),
    onError: (err) => setError(errorMessage(err)),
  })
  // Giáo viên không tạo được bài Test đầu vào (contract POST /tests)
  const purposes = (Object.keys(PURPOSE_LABEL) as TestPurpose[]).filter(
    (p) => !(isTeacher && p === 'PLACEMENT'),
  )

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!title.trim()) return setError('Hãy nhập tên bài.')
    setError(null)
    create.mutate()
  }

  return (
    <form
      onSubmit={submit}
      className="flex flex-wrap items-end gap-4 rounded-xl border border-border bg-white p-5 shadow-sm"
      aria-label="Tạo bài kiểm tra"
    >
      <div className="min-w-64 flex-1 space-y-1">
        <label htmlFor={titleId} className="text-sm font-medium">
          Tên bài
        </label>
        <Input
          id={titleId}
          autoFocus
          maxLength={200}
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Ví dụ: Kiểm tra giữa khóa A2"
        />
      </div>
      <div className="space-y-1">
        <label htmlFor={purposeId} className="text-sm font-medium">
          Mục đích
        </label>
        <select
          id={purposeId}
          className={cn(selectClass, 'block')}
          value={purpose}
          onChange={(e) => setPurpose(e.target.value as TestPurpose)}
        >
          {purposes.map((p) => (
            <option key={p} value={p}>
              {PURPOSE_LABEL[p]}
            </option>
          ))}
        </select>
      </div>
      <div className="flex gap-2">
        <Button type="button" variant="outline" onClick={onCancel}>
          Hủy bỏ
        </Button>
        <Button type="submit" disabled={create.isPending}>
          {create.isPending ? 'Đang tạo…' : 'Tạo và soạn'}
        </Button>
      </div>
      {error && (
        <p role="alert" className="w-full text-sm text-destructive">
          {error}
        </p>
      )}
    </form>
  )
}
