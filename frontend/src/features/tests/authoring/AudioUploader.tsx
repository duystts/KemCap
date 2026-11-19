import { useId, useRef, useState } from 'react'
import { ApiError } from '@/lib/api/client'
import { uploadTestMedia } from '@/lib/api/tests'
import { ERROR_MESSAGES, errorMessage } from '@/components/useApiErrorToast'
import { Button } from '@/components/ui/button'
import { MediaAudio } from '../shared/MediaAudio'

const ALLOWED_EXTENSIONS = ['mp3', 'm4a', 'wav', 'webm']
const MAX_BYTES = 20 * 1024 * 1024

function checkFile(file: File): string | null {
  const ext = file.name.split('.').pop()?.toLowerCase() ?? ''
  if (!ALLOWED_EXTENSIONS.includes(ext)) {
    return 'Chỉ nhận tệp mp3, m4a, wav hoặc webm.'
  }
  if (file.size > MAX_BYTES) {
    const mb = (file.size / 1024 / 1024).toLocaleString('vi-VN', { maximumFractionDigits: 1 })
    return `Tệp lớn hơn 20 MB (tệp này ${mb} MB). Hãy nén hoặc cắt ngắn rồi tải lại.`
  }
  return null
}

function uploadError(error: unknown): string {
  if (error instanceof ApiError && ERROR_MESSAGES[error.code]) return ERROR_MESSAGES[error.code]
  return errorMessage(error)
}

/** Tải và nghe thử âm thanh của nhóm nghe (S-US2.5). Kiểm đuôi và dung lượng trước khi gửi. */
export function AudioUploader({
  assetId,
  onChange,
  dataPath,
}: {
  assetId: string | null
  onChange: (assetId: string | null) => void
  /** `data-path` để danh sách lỗi xuất bản nhảy tới (vd. `groups[2].audioAssetId`). */
  dataPath?: string
}) {
  const inputId = useId()
  const inputRef = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string | null>(null)
  const [uploading, setUploading] = useState<string | null>(null)

  const onFile = async (file: File | undefined) => {
    if (!file) return
    setError(null)
    const problem = checkFile(file)
    if (problem) {
      setError(problem)
    } else {
      setUploading(file.name)
      try {
        const result = await uploadTestMedia(file)
        onChange(result.assetId)
      } catch (err) {
        setError(uploadError(err))
      } finally {
        setUploading(null)
      }
    }
    if (inputRef.current) inputRef.current.value = ''
  }

  return (
    <div className="space-y-2" data-path={dataPath} tabIndex={-1}>
      <div className="flex flex-wrap items-center gap-2">
        <label htmlFor={inputId} className="text-sm font-medium">
          Tệp âm thanh
        </label>
        <input
          ref={inputRef}
          id={inputId}
          type="file"
          accept=".mp3,.m4a,.wav,.webm,audio/mpeg,audio/mp4,audio/x-m4a,audio/wav,audio/webm"
          aria-label="Chọn tệp âm thanh"
          className="max-w-full text-sm file:mr-3 file:rounded-[var(--radius)] file:border file:border-border file:bg-white file:px-3 file:py-1.5 file:text-sm hover:file:bg-muted"
          disabled={uploading !== null}
          onChange={(e) => void onFile(e.target.files?.[0])}
        />
        {assetId && (
          <Button type="button" variant="ghost" size="sm" onClick={() => onChange(null)}>
            Gỡ tệp
          </Button>
        )}
      </div>
      <p className="text-xs text-muted-foreground">mp3, m4a, wav hoặc webm, tối đa 20 MB.</p>
      {uploading && (
        <p className="text-sm text-muted-foreground" aria-live="polite">
          Đang tải lên {uploading}…
        </p>
      )}
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
      {assetId && <MediaAudio assetId={assetId} label="Nghe thử" />}
    </div>
  )
}
