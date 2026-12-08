import { useState } from 'react'
import { Link } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { getPlacementSetting, listTests, updatePlacementSetting } from '@/lib/api/tests'
import { Button } from '@/components/ui/button'
import { EmptyState } from '@/components/EmptyState'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { PURPOSE_LABEL } from '@/features/tests/shared/labels'

/**
 * Chọn bài test đầu vào công khai (S-US2.14): bài đã xuất bản có mục đích Test đầu vào hoặc
 * Cả hai; hoặc bỏ chọn. Tại mọi thời điểm có tối đa một bài.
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
          Đang dùng:{' '}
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
        <fieldset className="space-y-2">
          <legend className="mb-2 text-sm font-medium">Chọn bài</legend>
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
      )}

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
    </div>
  )
}
