import type { AudioHTMLAttributes } from 'react'
import { useMediaObjectUrl } from './useMediaObjectUrl'

/** Trình phát âm thanh của bài kiểm tra (nghe thử trong trình soạn, xem trước). */
export function MediaAudio({
  assetId,
  label = 'Âm thanh',
  ...audioProps
}: { assetId: string; label?: string } & AudioHTMLAttributes<HTMLAudioElement>) {
  const { url, error, loading } = useMediaObjectUrl(assetId)
  if (loading) return <p className="text-sm text-muted-foreground">Đang tải âm thanh…</p>
  if (error || !url) {
    return (
      <p role="alert" className="text-sm text-destructive">
        Không tải được âm thanh. {error}
      </p>
    )
  }
  return (
    <audio
      controls
      preload="metadata"
      src={url}
      aria-label={label}
      className="w-full"
      {...audioProps}
    />
  )
}
