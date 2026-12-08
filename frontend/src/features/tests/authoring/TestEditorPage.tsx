import { useCallback, useEffect, useId, useMemo, useReducer, useRef, useState } from 'react'
import { Link, useBlocker, useNavigate, useParams } from 'react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { ApiError } from '@/lib/api/client'
import { getTest, getTestDraft, listTestTopics, publishTest, saveTestDraft } from '@/lib/api/tests'
import type { TestDetail, TestDraft, ValidationIssue } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ConfirmDialog'
import { Input } from '@/components/ui/input'
import { useApiErrorToast } from '@/components/useApiErrorToast'
import { useAuth } from '@/app/AuthProvider'
import { cn } from '@/lib/utils'
import { PURPOSE_LABEL, STATUS_CLASS, STATUS_LABEL } from '../shared/labels'
import { CefrBandsEditor } from './CefrBandsEditor'
import { focusPath, IssuesContext, useFieldIssue } from './editorIssues'
import {
  editorReducer,
  groupLabel,
  initialEditorState,
  levelCounts,
  skillTotals,
  topicCounts,
  toDraft,
  type AddKind,
  type EditorDraft,
  type MetaPatch,
} from './editorReducer'
import { GroupEditor, QuestionEditor } from './QuestionEditors'
import { PublishIssuesPanel } from './PublishIssuesPanel'
import { LabelTotalsBar, SkillTotalsBar } from './SkillTotalsBar'
import { SortableList } from './SortableQuestionList'
import { TopicsContext } from './topicsContext'
import { useAutosave, type AutosaveStatus } from './useAutosave'

const ADD_BUTTONS: [AddKind, string][] = [
  ['SINGLE_CHOICE', 'Một đáp án'],
  ['MULTI_CHOICE', 'Nhiều đáp án'],
  ['ESSAY', 'Tự luận'],
  ['LISTENING', 'Nhóm nghe'],
  ['READING', 'Nhóm đọc'],
]

/** Như `POST /tests` và `PUT /tests/{id}/draft` (T246). */
const TITLE_MAX = 200

const UNSAVED_MESSAGE = 'Chưa lưu được bản nháp. Kiểm tra kết nối mạng rồi thử lại.'

const SAVE_TEXT: Record<AutosaveStatus, string> = {
  idle: 'Đã lưu',
  pending: 'Chưa lưu',
  saving: 'Đang lưu…',
  saved: 'Đã lưu',
  error: 'Chưa lưu được, đang thử lại',
}

/** Trình soạn một trang (S-US2.1–S-US2.13): thông tin bài, thêm câu một thao tác, kéo thả, tự lưu. */
export default function TestEditorPage() {
  const { id = '' } = useParams()
  const { me } = useAuth()
  const base = me?.role === 'TEACHER' ? '/teacher' : '/admin'

  const testQuery = useQuery({ queryKey: ['tests', id], queryFn: () => getTest(id) })
  const draftQuery = useQuery({
    queryKey: ['tests', id, 'draft'],
    queryFn: () => getTestDraft(id),
    // Bản nháp chỉ nạp một lần; sau đó trình soạn là nguồn sự thật
    staleTime: Infinity,
    gcTime: 0,
    refetchOnWindowFocus: false,
  })

  if (testQuery.isError || draftQuery.isError) {
    return (
      <div className="space-y-3 p-4">
        <p className="text-sm text-destructive">Không mở được bài kiểm tra này.</p>
        <Link to={`${base}/tests`} className="text-sm text-primary underline">
          Về thư viện bài kiểm tra
        </Link>
      </div>
    )
  }
  if (!testQuery.data || !draftQuery.data) {
    return <p className="p-4 text-sm text-muted-foreground">Đang tải bài kiểm tra…</p>
  }
  return <Editor key={id} test={testQuery.data} initialDraft={draftQuery.data} base={base} />
}

function Editor({
  test,
  initialDraft,
  base,
}: {
  test: TestDetail
  initialDraft: TestDraft
  base: string
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const [state, dispatch] = useReducer(editorReducer, initialEditorState, (s) =>
    editorReducer(s, {
      type: 'LOAD',
      draft: { ...initialDraft, title: initialDraft.title ?? test.title },
    }),
  )
  const draft = state.draft as EditorDraft
  const [issues, setIssues] = useState<ValidationIssue[]>([])
  const [blocking, setBlocking] = useState(false)
  const [showIssues, setShowIssues] = useState(true)
  const [publishing, setPublishing] = useState(false)
  const [detail, setDetail] = useState(test)

  const save = useCallback(
    async (value: EditorDraft) => {
      const result = await saveTestDraft(test.id, toDraft(value))
      setIssues(result.issues ?? [])
      setBlocking(false)
      return result
    },
    [test.id],
  )
  const autosave = useAutosave({ value: draft, revision: state.revision, save })

  // Xóa xong hiện thông báo kèm nút Hoàn tác (undo stack trong bộ nhớ phiên)
  const undoCount = useRef(state.undo.length)
  useEffect(() => {
    if (state.undo.length > undoCount.current) {
      const entry = state.undo[state.undo.length - 1]
      toast(`Đã xóa ${entry.label.charAt(0).toLowerCase()}${entry.label.slice(1)}`, {
        action: { label: 'Hoàn tác', onClick: () => dispatch({ type: 'UNDO', id: entry.id }) },
      })
    }
    undoCount.current = state.undo.length
  }, [state.undo])

  const totals = useMemo(() => skillTotals(draft), [draft])
  const levels = useMemo(() => levelCounts(draft), [draft])
  const topicTotals = useMemo(() => topicCounts(draft), [draft])
  // Mọi chủ đề (kể cả ngừng dùng) để câu cũ hiện đúng tên; ô chọn chỉ cho thêm chủ đề đang dùng
  const topicsQuery = useQuery({ queryKey: ['test-topics'], queryFn: () => listTestTopics() })
  const topics = useMemo(() => topicsQuery.data ?? [], [topicsQuery.data])
  const questionCount = draft.groups.reduce((n, g) => n + g.questions.length, 0)
  const lastUndo = state.undo[state.undo.length - 1]
  // Bài Test đầu vào / Cả hai: bắt buộc thời gian; mức CEFR theo nhãn từng câu (Clarification
  // 2026-11-25) nên bảng ngưỡng chỉ dùng cho bài Dạy học (FR-S17, T247)
  const durationRequired = detail.purpose !== 'TEACHING'
  const usesCefrBands = detail.purpose === 'TEACHING'

  const onPreview = async () => {
    await autosave.flush()
    if (autosave.dirty()) {
      toast.error(UNSAVED_MESSAGE)
      return
    }
    navigate(`${base}/tests/${test.id}/preview`)
  }

  // Rời trang trong ứng dụng khi còn thay đổi chưa lưu: thử lưu ngay, không được thì hỏi lại
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      currentLocation.pathname !== nextLocation.pathname && autosave.dirty(),
  )
  const [leaveFailed, setLeaveFailed] = useState(false)
  useEffect(() => {
    if (blocker.state !== 'blocked') return
    let cancelled = false
    void autosave.flush().then(() => {
      if (cancelled) return
      if (autosave.dirty()) setLeaveFailed(true)
      else blocker.proceed()
    })
    return () => {
      cancelled = true
    }
    // Chỉ chạy lại khi trạng thái chặn đổi; flush/dirty ổn định qua các lần render
  }, [blocker.state]) // eslint-disable-line react-hooks/exhaustive-deps

  const onPublish = async () => {
    setPublishing(true)
    try {
      await autosave.flush()
      if (autosave.dirty()) {
        toast.error(UNSAVED_MESSAGE)
        return
      }
      const published = await publishTest(test.id)
      setDetail(published)
      setIssues([])
      setBlocking(false)
      await queryClient.invalidateQueries({ queryKey: ['tests'] })
      toast.success(`Đã xuất bản phiên bản ${published.currentVersionNumber ?? ''}`.trim())
      navigate(`${base}/tests`)
    } catch (err) {
      if (err instanceof ApiError && err.code === 'TEST_INVALID') {
        setIssues((err.details.issues as ValidationIssue[] | undefined) ?? [])
        setBlocking(true)
        setShowIssues(true)
      } else {
        showError(err)
      }
    } finally {
      setPublishing(false)
    }
  }

  // Bản nháp luôn là phiên bản kế tiếp bản đã xuất bản gần nhất (R-13)
  const draftVersion = (detail.currentVersionNumber ?? 0) + 1

  return (
    <IssuesContext.Provider value={issues}>
      <TopicsContext.Provider value={topics}>
        <div className="mx-auto max-w-5xl space-y-5 pb-24">
          <header className="flex flex-wrap items-start justify-between gap-3">
            <div className="space-y-1">
              <Link to={`${base}/tests`} className="text-sm text-muted-foreground hover:underline">
                Thư viện bài kiểm tra
              </Link>
              <h1 className="font-serif text-2xl font-semibold">{draft.title ?? detail.title}</h1>
              <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                <span
                  className={cn(
                    'rounded-full px-2.5 py-0.5 font-medium',
                    STATUS_CLASS[detail.status],
                  )}
                >
                  {STATUS_LABEL[detail.status]}
                </span>
                <span>{PURPOSE_LABEL[detail.purpose]}</span>
                {draftVersion && <span>Đang soạn phiên bản {draftVersion}</span>}
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <span
                role="status"
                aria-label="Trạng thái lưu"
                className={cn(
                  'text-sm',
                  autosave.status === 'error' ? 'text-destructive' : 'text-muted-foreground',
                )}
              >
                {SAVE_TEXT[autosave.status]}
              </span>
              {lastUndo && (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={() => dispatch({ type: 'UNDO' })}
                  title={`Hoàn tác xóa ${lastUndo.label}`}
                >
                  Hoàn tác
                </Button>
              )}
              <Button type="button" variant="outline" onClick={() => void onPreview()}>
                Xem trước
              </Button>
              <Button type="button" onClick={() => void onPublish()} disabled={publishing}>
                {publishing ? 'Đang xuất bản…' : 'Xuất bản'}
              </Button>
            </div>
          </header>

          <div className="sticky top-0 z-20 space-y-2 rounded-xl border border-border bg-slate-50/95 p-3 shadow-sm backdrop-blur">
            <SkillTotalsBar totals={totals} questionCount={questionCount} />
            <LabelTotalsBar levels={levels} topics={topicTotals} catalog={topics} />
            <div className="flex flex-wrap items-center gap-2" role="toolbar" aria-label="Thêm câu">
              <span className="text-sm font-medium">Thêm câu:</span>
              {ADD_BUTTONS.map(([kind, label]) => (
                <Button
                  key={kind}
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => dispatch({ type: 'ADD_ITEM', kind })}
                >
                  {label}
                </Button>
              ))}
            </div>
          </div>

          {showIssues && (
            <PublishIssuesPanel
              issues={issues}
              draft={draft}
              blocking={blocking}
              onJump={(path) => focusPath(path)}
              onClose={blocking ? undefined : () => setShowIssues(false)}
            />
          )}
          {!showIssues && issues.length > 0 && (
            <Button type="button" variant="link" size="sm" onClick={() => setShowIssues(true)}>
              Xem {issues.length} chỗ cần sửa
            </Button>
          )}

          <TestInfoCard
            draft={draft}
            durationRequired={durationRequired}
            usesCefrBands={usesCefrBands}
            onChange={(patch) => dispatch({ type: 'UPDATE_META', patch })}
          />

          {draft.groups.length === 0 ? (
            <div
              data-path="groups"
              tabIndex={-1}
              className="rounded-xl border border-dashed border-border p-10 text-center text-sm text-muted-foreground"
            >
              Bài chưa có câu nào. Bấm một nút ở thanh "Thêm câu" để bắt đầu.
            </div>
          ) : (
            <div data-path="groups" tabIndex={-1}>
              <SortableList
                items={draft.groups}
                getKey={(g) => g.key}
                itemLabel={(i) => groupLabel(draft, i).toLowerCase()}
                onMove={(from, to) => dispatch({ type: 'MOVE_GROUP', from, to })}
                className="space-y-4"
                renderItem={(group, gi, controls) => {
                  let first = 1
                  for (let i = 0; i < gi; i++) first += draft.groups[i].questions.length
                  return group.kind === 'SINGLE' ? (
                    <div data-path={`groups[${gi}]`}>
                      {group.questions.map((question, qi) => (
                        <QuestionEditor
                          key={question.key}
                          question={question}
                          path={`groups[${gi}].questions[${qi}]`}
                          number={first + qi}
                          dispatch={dispatch}
                          controls={controls}
                          autoFocus={state.focusKey === question.key}
                        />
                      ))}
                    </div>
                  ) : (
                    <GroupEditor
                      group={group}
                      groupIndex={gi}
                      label={groupLabel(draft, gi)}
                      firstNumber={first}
                      dispatch={dispatch}
                      controls={controls}
                      focusKey={state.focusKey}
                    />
                  )
                }}
              />
            </div>
          )}
        </div>
        <ConfirmDialog
          open={blocker.state === 'blocked' && leaveFailed}
          title="Còn thay đổi chưa lưu"
          description="Bản nháp chưa lưu được lên máy chủ. Nếu rời trang bây giờ, các thay đổi gần nhất có thể mất."
          confirmLabel="Rời trang"
          cancelLabel="Ở lại"
          destructive
          onConfirm={() => {
            setLeaveFailed(false)
            blocker.proceed?.()
          }}
          onCancel={() => {
            setLeaveFailed(false)
            blocker.reset?.()
          }}
        />
      </TopicsContext.Provider>
    </IssuesContext.Provider>
  )
}

function TestInfoCard({
  draft,
  durationRequired,
  usesCefrBands,
  onChange,
}: {
  draft: EditorDraft
  durationRequired: boolean
  usesCefrBands: boolean
  onChange: (patch: MetaPatch) => void
}) {
  const titleId = useId()
  const descId = useId()
  const durationId = useId()
  const durationIssue = useFieldIssue('durationMinutes')
  const descriptionIssue = useFieldIssue('description')
  // Ô tên giữ chữ đang gõ; chỉ đưa vào bản nháp (và tự lưu) khi hợp lệ, để máy chủ không trả 400
  const [titleText, setTitleText] = useState(draft.title ?? '')
  const titleProblem = titleText.trim()
    ? titleText.trim().length > TITLE_MAX
      ? `Tên bài tối đa ${TITLE_MAX} ký tự`
      : null
    : 'Chưa nhập tên bài'

  return (
    <section className="space-y-4 rounded-xl border border-border bg-white p-5 shadow-sm">
      <h2 className="font-serif text-lg font-semibold">Thông tin bài</h2>
      <div className="space-y-1">
        <label htmlFor={titleId} className="text-sm font-medium">
          Tên bài
        </label>
        <Input
          id={titleId}
          data-path="title"
          maxLength={TITLE_MAX + 50}
          aria-invalid={titleProblem ? true : undefined}
          value={titleText}
          onChange={(e) => {
            const text = e.target.value
            setTitleText(text)
            const t = text.trim()
            if (t && t.length <= TITLE_MAX) onChange({ title: t })
          }}
        />
        {titleProblem && <p className="text-xs text-destructive">{titleProblem}</p>}
      </div>
      <div className="space-y-1">
        <label htmlFor={descId} className="text-sm font-medium">
          Mô tả và hướng dẫn cho người làm
        </label>
        <textarea
          id={descId}
          data-path="description"
          rows={2}
          aria-invalid={descriptionIssue ? true : undefined}
          className="w-full rounded-[var(--radius)] border border-border bg-white px-3 py-2 text-sm outline-none focus:border-primary focus:ring-2 focus:ring-primary/20"
          value={draft.description ?? ''}
          onChange={(e) => onChange({ description: e.target.value || null })}
        />
      </div>
      <div className="flex flex-wrap items-start gap-6">
        <div className="space-y-1">
          <label htmlFor={durationId} className="text-sm font-medium">
            Thời gian làm bài (phút)
          </label>
          <Input
            id={durationId}
            type="number"
            min={1}
            step={1}
            data-path="durationMinutes"
            className="w-32"
            placeholder={durationRequired ? 'Bắt buộc' : 'Không giới hạn'}
            aria-invalid={durationIssue ? true : undefined}
            value={draft.durationMinutes ?? ''}
            onChange={(e) => {
              const n = Number(e.target.value)
              onChange({ durationMinutes: e.target.value && n > 0 ? Math.round(n) : null })
            }}
          />
          {durationIssue && <p className="text-xs text-destructive">{durationIssue}</p>}
        </div>
        <label className="flex items-center gap-2 pt-7 text-sm" data-path="shuffleOptions">
          <input
            type="checkbox"
            className="accent-primary"
            checked={draft.shuffleOptions}
            onChange={(e) => onChange({ shuffleOptions: e.target.checked })}
          />
          Xáo trộn thứ tự lựa chọn khi làm bài
        </label>
      </div>
      {usesCefrBands ? (
        <CefrBandsEditor
          bands={draft.cefrBands}
          onChange={(cefrBands) => onChange({ cefrBands })}
        />
      ) : (
        <p className="text-sm text-muted-foreground">
          Mức CEFR của bài này tính theo mức đã gán cho từng câu, không dùng bảng ngưỡng quy đổi.
        </p>
      )}
    </section>
  )
}
