import { useEffect, useState } from 'react'
import { fetchTestMedia } from '@/lib/api/tests'
import { errorMessage } from '@/components/useApiErrorToast'

type MediaState =
  { assetId: string; url: string; error: null } | { assetId: string; url: null; error: string }

/**
 * Object URL của tệp âm thanh tải qua `fetch` có Authorization (R-19). URL bị thu hồi khi đổi
 * tệp hoặc rời trang. Trả `null` khi đang tải.
 */
export function useMediaObjectUrl(assetId: string | null | undefined): {
  url: string | null
  error: string | null
  loading: boolean
} {
  const [state, setState] = useState<MediaState | null>(null)

  useEffect(() => {
    if (!assetId) return
    const controller = new AbortController()
    let url: string | null = null
    fetchTestMedia(assetId, controller.signal)
      .then((blob) => {
        url = URL.createObjectURL(blob)
        setState({ assetId, url, error: null })
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        setState({ assetId, url: null, error: errorMessage(error) })
      })
    return () => {
      controller.abort()
      if (url) URL.revokeObjectURL(url)
    }
  }, [assetId])

  if (!assetId) return { url: null, error: null, loading: false }
  const current = state?.assetId === assetId ? state : null
  return { url: current?.url ?? null, error: current?.error ?? null, loading: !current }
}
