import type { ProblemDetail, TokenResponse } from './types'

const BASE_URL =
  (import.meta.env.VITE_API_URL as string | undefined) ?? 'http://localhost:8080/api/v1'

/** Gốc API cho chỗ không đi qua `api()` (tải tệp multipart, URL âm thanh). */
export const API_BASE_URL = BASE_URL

const STANDARD_FIELDS = new Set(['type', 'title', 'status', 'detail', 'instance', 'code', 'errors'])

function extraFields(body: ProblemDetail | undefined): Record<string, unknown> {
  if (!body) return {}
  return Object.fromEntries(Object.entries(body).filter(([key]) => !STANDARD_FIELDS.has(key)))
}

/** Lỗi API đã chuẩn hóa từ RFC 9457 Problem Details. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly errors: { field: string; message: string }[]
  /** Trường bổ sung ngoài chuẩn RFC 9457 mà backend gửi kèm, vd. `sessions` của EXCEPTION_OVERLAPS_SESSIONS. */
  readonly details: Record<string, unknown>

  constructor(
    status: number,
    code: string,
    message: string,
    errors: ApiError['errors'] = [],
    details: Record<string, unknown> = {},
  ) {
    super(message)
    this.status = status
    this.code = code
    this.errors = errors
    this.details = details
  }

  static async from(response: Response): Promise<ApiError> {
    let body: ProblemDetail | undefined
    try {
      body = (await response.json()) as ProblemDetail
    } catch {
      body = undefined
    }
    const details = extraFields(body)
    // 429 RATE_LIMITED: số giây chờ lấy từ header Retry-After nếu body không có (002 R-05)
    const retryAfter = Number(response.headers.get('Retry-After'))
    if (details.retryAfterSeconds === undefined && Number.isFinite(retryAfter) && retryAfter > 0) {
      details.retryAfterSeconds = retryAfter
    }
    return new ApiError(
      response.status,
      body?.code ?? (response.status >= 500 ? 'INTERNAL_ERROR' : 'UNKNOWN'),
      body?.detail ?? response.statusText,
      body?.errors ?? [],
      details,
    )
  }
}

// Access token chỉ giữ trong bộ nhớ (không localStorage); refresh token là cookie HttpOnly.
let accessToken: string | null = null
let refreshing: Promise<TokenResponse | null> | null = null

export const CONSENT_REQUIRED_EVENT = 'api:consent-required'
export const SESSION_EXPIRED_EVENT = 'api:session-expired'

/**
 * Dấu "trình duyệt này đang có phiên" (PUB-001). Refresh token là cookie HttpOnly nên JS không đọc
 * được; không có dấu này thì lúc tải trang bỏ qua gọi /auth/refresh, tránh lỗi 401 đỏ trên Console
 * với người chưa đăng nhập. Chỉ là gợi ý, không chứa token.
 */
const SESSION_HINT_KEY = 'ep.hasSession'

function writeSessionHint(present: boolean) {
  try {
    if (present) localStorage.setItem(SESSION_HINT_KEY, '1')
    else localStorage.removeItem(SESSION_HINT_KEY)
  } catch {
    // trình duyệt chặn localStorage: bỏ qua, lúc tải trang vẫn thử refresh như cũ
  }
}

/** Có nên thử khôi phục phiên bằng refresh cookie lúc tải trang không. */
export function hasSessionHint(): boolean {
  try {
    return localStorage.getItem(SESSION_HINT_KEY) === '1'
  } catch {
    return true
  }
}

export function setAccessToken(token: string | null) {
  accessToken = token
  writeSessionHint(token !== null)
}

export function getAccessToken() {
  return accessToken
}

/** Gọi /auth/refresh một lần cho mọi request đang chờ (single-flight). */
export function refreshSession(): Promise<TokenResponse | null> {
  if (!refreshing) {
    refreshing = fetch(`${BASE_URL}/auth/refresh`, { method: 'POST', credentials: 'include' })
      .then(async (res) => {
        if (!res.ok) {
          setAccessToken(null)
          return null
        }
        const data = (await res.json()) as TokenResponse
        setAccessToken(data.accessToken)
        return data
      })
      .catch(() => null)
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  /** false cho nhóm /auth/* */
  auth?: boolean
  signal?: AbortSignal
}

async function send(path: string, options: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = {}
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (options.auth !== false && accessToken) headers.Authorization = `Bearer ${accessToken}`
  return fetch(`${BASE_URL}${path}`, {
    method: options.method ?? 'GET',
    headers,
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
    credentials: 'include',
    signal: options.signal,
  })
}

/**
 * Gọi API JSON. Gặp 401 TOKEN_EXPIRED thì refresh rồi thử lại đúng một lần; 403 CONSENT_REQUIRED
 * phát sự kiện để app hiện màn đồng ý chính sách.
 */
export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  let response = await send(path, options)
  if (response.status === 401 && options.auth !== false) {
    const error = await ApiError.from(response.clone())
    if (error.code === 'TOKEN_EXPIRED' || error.code === 'UNAUTHENTICATED') {
      const refreshed = await refreshSession()
      if (refreshed) {
        response = await send(path, options)
      } else {
        window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
      }
    }
  }
  if (!response.ok) {
    const error = await ApiError.from(response)
    if (error.code === 'CONSENT_REQUIRED') window.dispatchEvent(new Event(CONSENT_REQUIRED_EVENT))
    throw error
  }
  if (response.status === 204 || response.headers.get('content-length') === '0') {
    return undefined as T
  }
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}
