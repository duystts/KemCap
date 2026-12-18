import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { errorMessage, useApiErrorToast } from '@/components/useApiErrorToast'
import { getVideoSetting, updateVideoSetting, type VideoProviderMode } from '@/lib/api/scheduling'

const MODE_LABEL: Record<VideoProviderMode, string> = {
  LIVEKIT: 'Phòng học tích hợp (LiveKit)',
  EXTERNAL_LINK: 'Link phòng họp ngoài (Zoom / Google Meet)',
  FAKE: 'Giả lập nội bộ (Dev / Test)',
}

/**
 * Cài đặt nhà cung cấp phòng học video ở tầng ứng dụng: Admin bật/tắt giữa LiveKit và link phòng
 * họp ngoài trực tiếp trên giao diện thay vì phải sửa biến môi trường và khởi động lại server.
 */
export default function VideoSettingPage() {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()
  const setting = useQuery({
    queryKey: ['scheduling', 'video-setting'],
    queryFn: getVideoSetting,
  })
  const [choice, setChoice] = useState<VideoProviderMode | undefined>(undefined)

  const save = useMutation({
    mutationFn: (provider: VideoProviderMode | null) => updateVideoSetting(provider),
    onSuccess: (result, requested) => {
      queryClient.setQueryData(['scheduling', 'video-setting'], result)
      setChoice(undefined)
      toast.success(
        requested === null
          ? `Đã đưa về mặc định môi trường (${MODE_LABEL[result.provider]})`
          : `Đã chuyển phòng học sang: ${MODE_LABEL[result.provider]}`,
      )
    },
    onError: showError,
  })

  if (setting.isError) {
    return (
      <p role="alert" className="text-sm text-destructive">
        {errorMessage(setting.error)}
      </p>
    )
  }
  if (!setting.data) {
    return <p className="text-sm text-muted-foreground">Đang tải…</p>
  }

  const data = setting.data
  const current = data.provider
  const selected = choice ?? current

  const options: {
    mode: VideoProviderMode
    title: string
    description: string
    disabled?: boolean
    badge?: string
  }[] = [
    {
      mode: 'LIVEKIT',
      title: 'Phòng học tích hợp (LiveKit)',
      description:
        'Học viên và giáo viên học trực tiếp trong ứng dụng Web/Mobile bằng phòng WebRTC riêng theo từng buổi, cấp token đúng khung giờ.',
      disabled: !data.livekitConfigured,
      badge: data.livekitConfigured ? 'LiveKit sẵn sàng' : 'Thiếu cấu hình LIVEKIT_* trên server',
    },
    {
      mode: 'EXTERNAL_LINK',
      title: 'Link phòng họp ngoài (Zoom / Google Meet)',
      description:
        'Khi bấm Vào lớp, hệ thống mở link phòng họp cá nhân mà giáo viên đã khai báo trong hồ sơ (https://).',
      badge: 'Luôn sẵn sàng',
    },
  ]

  if (data.envDefault === 'FAKE' || current === 'FAKE') {
    options.push({
      mode: 'FAKE',
      title: 'Giả lập nội bộ (Dev / Test)',
      description: 'Trả phòng nhúng giả lập để phát triển và kiểm thử mà không cần LiveKit server.',
      badge: 'Chỉ dùng ở môi trường dev',
    })
  }

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="font-serif text-2xl font-semibold">Cài đặt phòng học video</h1>
        <p className="mt-1 text-sm text-muted-foreground">
          Chuyển đổi chế độ phòng học giữa LiveKit tích hợp và link bên thứ ba (Zoom, Google Meet…)
          ngay lập tức mà không cần sửa biến môi trường hay khởi động lại hệ thống.
        </p>
      </div>

      <section className="rounded-xl border border-border bg-white p-5 shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
          <p>
            Đang áp dụng: <strong>{MODE_LABEL[current]}</strong>
          </p>
          <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs text-slate-700">
            {data.configuredInDb
              ? 'Cấu hình trên giao diện'
              : `Mặc định env (${MODE_LABEL[data.envDefault]})`}
          </span>
        </div>
      </section>

      <fieldset className="space-y-3">
        <legend className="mb-2 text-sm font-medium">Chọn nhà cung cấp phòng học</legend>
        {options.map((opt) => (
          <label
            key={opt.mode}
            className={`flex items-start gap-3 rounded-lg border border-border bg-white px-4 py-3.5 text-sm ${
              opt.disabled
                ? 'cursor-not-allowed opacity-60'
                : 'cursor-pointer has-checked:border-primary has-checked:bg-indigo-50'
            }`}
          >
            <input
              type="radio"
              name="video-provider"
              className="mt-1 accent-primary"
              disabled={opt.disabled || save.isPending}
              checked={selected === opt.mode}
              onChange={() => setChoice(opt.mode)}
            />
            <span className="flex-1">
              <span className="flex flex-wrap items-center gap-2">
                <span className="font-medium">{opt.title}</span>
                {opt.badge && (
                  <span
                    className={`rounded-full px-2 py-0.5 text-xs ${
                      opt.disabled
                        ? 'bg-amber-100 text-amber-800'
                        : 'bg-emerald-50 text-emerald-700'
                    }`}
                  >
                    {opt.badge}
                  </span>
                )}
              </span>
              <span className="mt-1 block text-xs text-muted-foreground">{opt.description}</span>
            </span>
            {opt.mode === current && (
              <span className="text-xs font-medium text-primary">Đang dùng</span>
            )}
          </label>
        ))}
      </fieldset>

      <div className="flex flex-wrap justify-end gap-2">
        {data.configuredInDb && (
          <Button
            type="button"
            variant="outline"
            disabled={save.isPending}
            onClick={() => save.mutate(null)}
          >
            Về mặc định env
          </Button>
        )}
        <Button
          type="button"
          disabled={save.isPending || selected === current}
          onClick={() => save.mutate(selected)}
        >
          {save.isPending ? 'Đang lưu…' : 'Lưu cài đặt'}
        </Button>
      </div>
    </div>
  )
}
