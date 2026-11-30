import { useEffect, useRef, useState, type ReactNode } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { useAuth } from '@/app/AuthProvider'
import {
  approvePathDraft,
  discardPathDraft,
  fetchLearningPath,
  fetchPathDraft,
  regeneratePathDraft,
  updatePathDraft,
  type DraftDto,
  type DraftState,
} from '@/lib/api/learning'
import { Button } from '@/components/ui/button'
import { useApiErrorToast } from '@/components/useApiErrorToast'
import { useModalKeyboard } from '@/components/useModalKeyboard'
import { PathTreeEditor, type EditorPathSpec } from '../LearningPathEditor'
import { formatVnDate } from '../vnDate'
import DiagnosisSummary from './DiagnosisSummary'
import { DRAFT_CHANGED_MESSAGE, isDraftChanged, pathDraftKey } from './draftState'

type DialogKind = 'approve' | 'discard' | 'regenerate' | null

/**
 * Bản nháp lộ trình sinh từ test đầu vào (003 US2, US3) ở tab Lộ trình của hồ sơ học viên: tóm tắt
 * chẩn đoán cạnh trình sửa (lưu không hỏi lý do), Duyệt (hỏi lý do khi đã có lộ trình đang dùng),
 * Bỏ, Sinh lại. Chỉ giáo vụ và giáo viên phụ trách; học viên không render gì, kể cả dấu hiệu có nháp
 * (FR-P10). Người không phụ trách nhận 404 từ API nên panel cũng không hiện.
 */
export default function PathDraftPanel({
  studentId,
  onDirtyChange,
}: {
  studentId: string
  /** Báo trang chứa khi có thay đổi chưa lưu (hỏi trước khi đổi tab, review-U4 F1). */
  onDirtyChange?: (dirty: boolean) => void
}) {
  const { me } = useAuth()
  const isStaff = me?.role === 'ADMIN' || me?.role === 'TEACHER'
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()

  const [changed, setChanged] = useState(false)
  const [dirty, setDirty] = useState(false)
  const [dialog, setDialog] = useState<DialogKind>(null)
  const [reason, setReason] = useState('')
  const [reloadSeq, setReloadSeq] = useState(0)

  // Rời trang khi còn thay đổi chưa lưu → trình duyệt hỏi lại (review-U4 F1)
  const onDirtyChangeRef = useRef(onDirtyChange)
  useEffect(() => {
    onDirtyChangeRef.current = onDirtyChange
  }, [onDirtyChange])
  useEffect(() => {
    onDirtyChangeRef.current?.(dirty)
    if (!dirty) return
    const onBeforeUnload = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener('beforeunload', onBeforeUnload)
    return () => window.removeEventListener('beforeunload', onBeforeUnload)
  }, [dirty])
  useEffect(() => () => onDirtyChangeRef.current?.(false), [])

  const key = pathDraftKey(studentId)
  const query = useQuery({
    queryKey: key,
    queryFn: () => fetchPathDraft(studentId),
    enabled: isStaff,
    retry: false,
  })
  // Lộ trình đang dùng (chung cache với LearningPathView) để biết đã duyệt từ lượt mới nhất chưa
  const activePath = useQuery({
    queryKey: ['learning-path', studentId],
    queryFn: () => fetchLearningPath(studentId),
    enabled: isStaff,
  }).data

  const setDraft = (draft: DraftDto | null) =>
    queryClient.setQueryData<DraftState>(key, (old) => (old ? { ...old, draft } : old))

  const handleError = (error: unknown) => {
    if (isDraftChanged(error)) {
      setChanged(true)
      setDialog(null)
    } else {
      showError(error)
    }
  }

  const refreshRelated = () => {
    void queryClient.invalidateQueries({ queryKey: key })
    void queryClient.invalidateQueries({ queryKey: ['path-drafts'] })
  }

  const reload = () => {
    setChanged(false)
    setDirty(false)
    setReloadSeq((n) => n + 1)
    void queryClient.invalidateQueries({ queryKey: key })
  }

  const draft = query.data?.draft ?? null

  const approve = useMutation({
    mutationFn: (args: { pathId: string; version: number; reason?: string }) =>
      approvePathDraft(args.pathId, args.version, args.reason),
    onSuccess: () => {
      setDialog(null)
      setDirty(false)
      refreshRelated()
      void queryClient.invalidateQueries({ queryKey: ['learning-path', studentId] })
      void queryClient.invalidateQueries({ queryKey: ['archived-paths', studentId] })
      void queryClient.invalidateQueries({ queryKey: ['learning-path-revisions'] })
      toast.success('Đã duyệt. Đây là lộ trình đang dùng của học viên và học viên đã được báo.')
    },
    onError: handleError,
  })

  const discard = useMutation({
    mutationFn: (args: { pathId: string; version: number }) =>
      discardPathDraft(args.pathId, args.version),
    onSuccess: () => {
      setDialog(null)
      setDirty(false)
      setDraft(null)
      refreshRelated()
      toast.success('Đã bỏ bản nháp. Lộ trình đang dùng (nếu có) không đổi.')
    },
    onError: handleError,
  })

  const regenerate = useMutation({
    mutationFn: (replace: boolean) => regeneratePathDraft(studentId, replace),
    onSuccess: (fresh) => {
      setDialog(null)
      setDirty(false)
      setDraft(fresh)
      refreshRelated()
      toast.success('Đã sinh bản nháp từ kết quả test đầu vào gần nhất.')
    },
    onError: handleError,
  })

  // Lỗi đọc nháp (kể cả 404 khi vừa mất quyền phụ trách) → ẩn, không giữ dữ liệu cũ (review-U4 F5)
  if (!isStaff || query.isError || !query.data) return null
  const { latestPlacement, hasActivePath } = query.data
  const busy = approve.isPending || discard.isPending || regenerate.isPending

  const changedAlert = changed && (
    <div
      role="alert"
      className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-destructive/40 bg-destructive/5 px-4 py-3 text-sm text-destructive"
    >
      <span>{DRAFT_CHANGED_MESSAGE}</span>
      <Button size="sm" variant="outline" onClick={reload}>
        Tải lại
      </Button>
    </div>
  )

  // Chưa có nháp: chỉ hiện khi sinh được (S-US3.2 AC1); không có kết quả thì không có gì để báo.
  if (!draft) {
    if (!latestPlacement) return changedAlert || null
    // Lộ trình đang dùng đã lập từ kết quả mới nhất → không mời sinh lại (review-U4 F3)
    const approvedFromLatest =
      activePath?.source === 'PLACEMENT' &&
      !!activePath.sourceSubmittedAt &&
      new Date(activePath.sourceSubmittedAt).getTime() >=
        new Date(latestPlacement.submittedAt).getTime()
    if (approvedFromLatest) return changedAlert || null
    return (
      <section
        aria-labelledby="path-draft-empty-title"
        className="space-y-3 rounded-xl border border-dashed border-border bg-white p-5"
      >
        {changedAlert}
        <h2 id="path-draft-empty-title" className="font-serif text-lg font-semibold">
          Lộ trình từ test đầu vào
        </h2>
        <p className="text-sm text-muted-foreground">
          Học viên có kết quả test đầu vào ngày {formatVnDate(latestPlacement.submittedAt)} nhưng
          chưa có bản nháp lộ trình.
        </p>
        <Button size="sm" onClick={() => regenerate.mutate(false)} disabled={busy || changed}>
          {regenerate.isPending ? 'Đang sinh…' : 'Sinh bản nháp từ test đầu vào'}
        </Button>
      </section>
    )
  }

  const save = async (spec: EditorPathSpec) => {
    const saved = await updatePathDraft(draft.id, spec, draft.version)
    setDraft(saved)
  }

  const isEmpty = draft.milestones.length === 0
  const approveBlocker = isEmpty
    ? 'Bản nháp chưa có chặng nào nên chưa duyệt được.'
    : dirty
      ? 'Lưu thay đổi trước khi duyệt.'
      : null

  const onApproveClick = () => {
    if (hasActivePath) {
      setReason('')
      setDialog('approve')
    } else {
      approve.mutate({ pathId: draft.id, version: draft.version })
    }
  }

  return (
    <section
      aria-labelledby="path-draft-title"
      className="space-y-5 rounded-xl border border-border bg-white p-5"
    >
      {changedAlert}

      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <span className="inline-block rounded-full bg-amber-100 px-2.5 py-0.5 text-xs font-semibold text-amber-800">
            Bản nháp — học viên chưa thấy
          </span>
          <h2 id="path-draft-title" className="font-serif text-xl font-semibold">
            Bản nháp lộ trình: {draft.title}
          </h2>
          <p className="text-xs text-muted-foreground">
            {draft.generatedBy ? 'Sinh lại thủ công' : 'Hệ thống tự sinh'} ngày{' '}
            {formatVnDate(draft.generatedAt)} từ kết quả test đầu vào. Sửa bản nháp không cần lý do;
            học viên chỉ thấy lộ trình sau khi duyệt.
          </p>
        </div>

        <div className="flex flex-col items-end gap-1">
          <div className="flex flex-wrap justify-end gap-2">
            <Button
              size="sm"
              variant="outline"
              onClick={() => setDialog('regenerate')}
              disabled={busy || changed || !latestPlacement}
            >
              Sinh lại
            </Button>
            <Button
              size="sm"
              variant="outline"
              onClick={() => setDialog('discard')}
              disabled={busy || changed}
              className="text-destructive"
            >
              Bỏ
            </Button>
            <Button
              size="sm"
              onClick={onApproveClick}
              disabled={busy || changed || approveBlocker !== null}
            >
              {approve.isPending ? 'Đang duyệt…' : 'Duyệt'}
            </Button>
          </div>
          {!latestPlacement && (
            <p className="text-xs text-muted-foreground">
              Chưa sinh lại được: học viên chưa có kết quả test đầu vào đã chấm xong.
            </p>
          )}
          {approveBlocker && <p className="text-xs text-muted-foreground">{approveBlocker}</p>}
        </div>
      </div>

      <div className="grid gap-6 lg:grid-cols-[20rem_minmax(0,1fr)]">
        <div className="lg:sticky lg:top-4 lg:self-start">
          <DiagnosisSummary diagnosis={draft.diagnosis} />
        </div>
        <PathTreeEditor
          key={`${draft.id}:${draft.version}:${reloadSeq}`}
          initialTitle={draft.title}
          initialMilestones={draft.milestones}
          askReason={false}
          onSave={save}
          onError={handleError}
          onSaved={() => {
            setDirty(false)
            void queryClient.invalidateQueries({ queryKey: ['path-drafts'] })
            toast.success('Đã lưu bản nháp.')
          }}
          onDirtyChange={setDirty}
        />
      </div>

      {dialog === 'approve' && (
        <ConfirmDialog
          title="Duyệt và thay lộ trình đang dùng"
          confirmLabel={approve.isPending ? 'Đang duyệt…' : 'Duyệt'}
          confirmDisabled={!reason.trim() || approve.isPending}
          onCancel={() => setDialog(null)}
          onConfirm={() =>
            approve.mutate({ pathId: draft.id, version: draft.version, reason: reason.trim() })
          }
        >
          <p>
            Học viên đang có lộ trình. Sau khi duyệt, lộ trình đó chuyển sang &quot;Đã lưu trữ&quot;
            (vẫn xem lại được) và lý do dưới đây được ghi vào lịch sử của lộ trình mới.
          </p>
          <label htmlFor="path-draft-approve-reason" className="block text-xs font-semibold">
            Lý do thay lộ trình
          </label>
          <textarea
            id="path-draft-approve-reason"
            rows={3}
            maxLength={2000}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            className="w-full rounded-lg border border-border bg-white px-3 py-2 text-sm"
            required
          />
        </ConfirmDialog>
      )}

      {dialog === 'discard' && (
        <ConfirmDialog
          title="Bỏ bản nháp lộ trình?"
          confirmLabel={discard.isPending ? 'Đang bỏ…' : 'Bỏ bản nháp'}
          confirmDisabled={discard.isPending}
          destructive
          onCancel={() => setDialog(null)}
          onConfirm={() => discard.mutate({ pathId: draft.id, version: draft.version })}
        >
          <p>
            Bản nháp và mọi chỉnh sửa trên đó sẽ bị xóa. Lộ trình đang dùng của học viên (nếu có)
            không đổi.
          </p>
        </ConfirmDialog>
      )}

      {dialog === 'regenerate' && (
        <ConfirmDialog
          title="Sinh lại bản nháp?"
          confirmLabel={regenerate.isPending ? 'Đang sinh…' : 'Sinh lại'}
          confirmDisabled={regenerate.isPending}
          destructive
          onCancel={() => setDialog(null)}
          onConfirm={() => regenerate.mutate(true)}
        >
          <p>
            Bản nháp mới được sinh từ kết quả test đầu vào gần nhất và thay bản nháp hiện tại. Mọi
            chỉnh sửa trên bản nháp hiện tại sẽ mất.
          </p>
        </ConfirmDialog>
      )}
    </section>
  )
}

function ConfirmDialog({
  title,
  children,
  confirmLabel,
  confirmDisabled,
  destructive = false,
  onCancel,
  onConfirm,
}: {
  title: string
  children: ReactNode
  confirmLabel: string
  confirmDisabled: boolean
  destructive?: boolean
  onCancel: () => void
  onConfirm: () => void
}) {
  // Focus vào hộp thoại (ô lý do trước), Esc đóng, Tab vòng trong, trả focus về nút mở (review-U4 F2)
  const ref = useRef<HTMLDivElement>(null)
  useModalKeyboard(ref, onCancel)
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <div
        ref={ref}
        role="dialog"
        aria-modal="true"
        aria-labelledby="path-draft-dialog-title"
        className="w-full max-w-md space-y-4 rounded-2xl bg-white p-6 shadow-xl"
      >
        <h3 id="path-draft-dialog-title" className="font-serif text-lg font-semibold">
          {title}
        </h3>
        <div className="space-y-3 text-sm text-muted-foreground">{children}</div>
        <div className="flex justify-end gap-2 border-t border-border pt-4">
          <Button type="button" variant="outline" onClick={onCancel}>
            Hủy
          </Button>
          <Button
            type="button"
            variant={destructive ? 'destructive' : 'default'}
            onClick={onConfirm}
            disabled={confirmDisabled}
          >
            {confirmLabel}
          </Button>
        </div>
      </div>
    </div>
  )
}
