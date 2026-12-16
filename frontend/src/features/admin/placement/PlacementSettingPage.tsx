import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import {
  getPlacementSetting,
  listTests,
  updatePlacementAimSetting,
  updatePlacementSetting,
} from '@/lib/api/tests'
import type { PlacementGoalType } from '@/lib/api/types'
import { Button } from '@/components/ui/button'
import { EmptyState } from '@/components/EmptyState'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { GOAL_TYPE_OPTIONS } from '@/features/tests/shared/aimOptions'
import { PURPOSE_LABEL } from '@/features/tests/shared/labels'

/**
 * Chọn bài test đầu vào công khai (S-US2.14): bài mặc định và tùy chọn gán bài riêng cho từng
 * nhóm mục tiêu (Aim). Học viên chọn Aim khớp sẽ nhận bài tương ứng; chưa gán thì dùng bài mặc
 * định kết hợp lọc câu tự động.
 */
export default function PlacementSettingPage() {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const setting = useQuery({ queryKey: ['placement', 'setting'], queryFn: getPlacementSetting })
  const tests = useQuery({
    queryKey: ['tests', 'list', { status: 'PUBLISHED' }],
    queryFn: () => listTests({ status: 'PUBLISHED' }),
  })
  const [choice, setChoice] = useState<string | null | undefined>(undefined)

  const save = useMutation({
    mutationFn: (testId: string | null) => updatePlacementSetting(testId),
    onSuccess: (result) => {
      queryClient.setQueryData(['placement', 'setting'], result)
      setChoice(undefined)
      toast.success(
        result.testId
          ? `Đã đặt "${result.testTitle}" làm test đầu vào công khai`
          : 'Đã bỏ chọn test đầu vào công khai',
      )
    },
    onError: showError,
  })

  const saveAim = useMutation({
    mutationFn: ({ goalType, testId }: { goalType: PlacementGoalType; testId: string | null }) =>
      updatePlacementAimSetting(goalType, testId),
    onSuccess: (result, vars) => {
      queryClient.setQueryData(['placement', 'setting'], result)
      const label = GOAL_TYPE_OPTIONS.find((g) => g.value === vars.goalType)?.label ?? vars.goalType
      toast.success(
        vars.testId
          ? `Đã gán bài test riêng cho mục tiêu "${label}"`
          : `Đã chuyển mục tiêu "${label}" về dùng bài mặc định`,
      )
    },
    onError: showError,
  })

  if (setting.isError || tests.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(setting.error ?? tests.error)}
      </p>
    )
  }
  if (!setting.data || !tests.data)
    return <p className="text-sm text-muted-foreground">Đang tải…</p>

  const current = setting.data.testId
  const selected = choice === undefined ? current : choice
  const candidates = tests.data.filter((t) => t.purpose === 'PLACEMENT' || t.purpose === 'BOTH')
  const aimMap = new Map((setting.data.aimTests ?? []).map((a) => [a.goalType, a.testId]))

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="font-serif text-2xl font-semibold">Test đầu vào công khai</h1>
        <p className="mt-1 text-sm text-muted-foreground">
          Người tự đăng ký sẽ làm bài được chọn ở đây. Đổi bài không ảnh hưởng lượt đang làm dở: họ
          hoàn thành theo bài cũ.
        </p>
      </div>

      <section className="rounded-xl border border-border bg-white p-5 shadow-sm">
        <p className="text-sm">
          Đang dùng mặc định:{' '}
          {setting.data.testTitle ? (
            <strong>{setting.data.testTitle}</strong>
          ) : (
            <span className="text-muted-foreground">
              chưa chọn bài nào (học viên sẽ thấy "chưa có bài")
            </span>
          )}
        </p>
      </section>

      {candidates.length === 0 ? (
        <EmptyState
          title="Chưa có bài phù hợp"
          description="Cần một bài đã xuất bản có mục đích Test đầu vào hoặc Cả hai."
          action={
            <Link to="/admin/tests" className="text-sm text-primary underline">
              Tới thư viện bài kiểm tra
            </Link>
          }
        />
      ) : (
        <>
          <fieldset className="space-y-2">
            <legend className="mb-2 text-sm font-medium">Chọn bài mặc định</legend>
            {candidates.map((t) => (
              <label
                key={t.id}
                className="flex cursor-pointer items-center gap-3 rounded-lg border border-border bg-white px-4 py-3 text-sm has-checked:border-primary has-checked:bg-indigo-50"
              >
                <input
                  type="radio"
                  name="placement-test"
                  className="accent-primary"
                  checked={selected === t.id}
                  onChange={() => setChoice(t.id)}
                />
                <span className="flex-1">
                  <span className="font-medium">{t.title}</span>
                  <span className="block text-xs text-muted-foreground">
                    {PURPOSE_LABEL[t.purpose]} · Phiên bản {t.currentVersionNumber}
                  </span>
                </span>
                {t.id === current && <span className="text-xs text-primary">Đang dùng</span>}
              </label>
            ))}
          </fieldset>

          <div className="flex flex-wrap justify-end gap-2">
            {current && (
              <Button
                type="button"
                variant="outline"
                disabled={save.isPending}
                onClick={() => save.mutate(null)}
              >
                Bỏ chọn
              </Button>
            )}
            <Button
              type="button"
              disabled={save.isPending || !selected || selected === current}
              onClick={() => selected && save.mutate(selected)}
            >
              {save.isPending ? 'Đang lưu…' : 'Lưu lựa chọn'}
            </Button>
          </div>

          <section
            aria-labelledby="aim-placement-heading"
            className="space-y-3 rounded-xl border border-border bg-white p-5 shadow-sm"
          >
            <div>
              <h2 id="aim-placement-heading" className="font-serif text-lg font-semibold">
                Bài test riêng theo mục tiêu (Aim)
              </h2>
              <p className="text-xs text-muted-foreground mt-0.5">
                Tùy chọn: gán đề chuyên biệt cho từng nhóm mục tiêu. Nếu để &quot;Dùng bài mặc
                định&quot;, hệ thống vẫn tự động lọc câu theo trình độ tự đánh giá của học viên.
              </p>
            </div>
            <div className="divide-y">
              {GOAL_TYPE_OPTIONS.map((g) => {
                const mappedId = aimMap.get(g.value) ?? ''
                return (
                  <div
                    key={g.value}
                    className="flex flex-col gap-2 py-3 sm:flex-row sm:items-center sm:justify-between"
                  >
                    <div>
                      <p className="text-sm font-medium text-slate-900">{g.label}</p>
                      <p className="text-xs text-muted-foreground">{g.description}</p>
                    </div>
                    <select
                      aria-label={`Bài test cho ${g.label}`}
                      value={mappedId}
                      disabled={saveAim.isPending}
                      onChange={(e) =>
                        saveAim.mutate({
                          goalType: g.value,
                          testId: e.target.value ? e.target.value : null,
                        })
                      }
                      className="h-9 min-w-[230px] rounded-[var(--radius)] border border-input bg-white px-2.5 text-sm"
                    >
                      <option value="">Dùng bài mặc định</option>
                      {candidates.map((t) => (
                        <option key={t.id} value={t.id}>
                          {t.title}
                        </option>
                      ))}
                    </select>
                  </div>
                )
              })}
            </div>
          </section>
        </>
      )}
    </div>
  )
}
