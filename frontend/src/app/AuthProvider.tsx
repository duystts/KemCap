import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { authApi } from '@/lib/api/auth'
import { getStudentStatus } from '@/lib/api/catalog'
import {
  CONSENT_REQUIRED_EVENT,
  SESSION_EXPIRED_EVENT,
  hasSessionHint,
  refreshSession,
  setAccessToken,
} from '@/lib/api/client'
import type { Me } from '@/lib/api/types'
import { queryClient } from './queryClient'

type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

interface AuthContextValue {
  status: AuthStatus
  me: Me | null
  login: (email: string, password: string) => Promise<Me>
  logout: () => Promise<void>
  reloadMe: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

/**
 * Học viên: RequireRole chờ `student-status` rồi mới tải trang. Vai trò có sẵn trong phản hồi
 * refresh/login nên gọi luôn, song song với `/me`, thay vì đợi `/me` xong (T143, LCP mobile).
 */
function prefetchStudentStatus(role: string | undefined) {
  if (role !== 'STUDENT') return
  void queryClient.prefetchQuery({
    queryKey: ['student-status'],
    queryFn: getStudentStatus,
    retry: false,
  })
}

/** Khôi phục phiên bằng refresh cookie khi tải trang; giữ thông tin /me. */
export function AuthProvider({ children }: { children: ReactNode }) {
  // PUB-001: chưa từng đăng nhập trên trình duyệt này thì khỏi gọi /auth/refresh (chắc chắn 401)
  const [status, setStatus] = useState<AuthStatus>(() =>
    hasSessionHint() ? 'loading' : 'anonymous',
  )
  const [me, setMe] = useState<Me | null>(null)

  const loadMe = useCallback(async () => {
    const current = await authApi.me()
    setMe(current)
    setStatus('authenticated')
    return current
  }, [])

  useEffect(() => {
    if (!hasSessionHint()) return
    let cancelled = false
    refreshSession()
      .then((session) => {
        if (!session || cancelled) return null
        prefetchStudentStatus(session.user?.role)
        return loadMe()
      })
      .then((loaded) => {
        if (!loaded && !cancelled) setStatus('anonymous')
      })
      .catch(() => !cancelled && setStatus('anonymous'))
    return () => {
      cancelled = true
    }
  }, [loadMe])

  useEffect(() => {
    const onExpired = () => {
      setAccessToken(null)
      setMe(null)
      setStatus('anonymous')
    }
    const onConsent = () => setMe((m) => (m ? { ...m, consentRequired: true } : m))
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired)
    window.addEventListener(CONSENT_REQUIRED_EVENT, onConsent)
    return () => {
      window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired)
      window.removeEventListener(CONSENT_REQUIRED_EVENT, onConsent)
    }
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      me,
      login: async (email, password) => {
        const session = await authApi.login(email, password)
        prefetchStudentStatus(session?.user?.role)
        return loadMe()
      },
      logout: async () => {
        await authApi.logout()
        queryClient.clear()
        setMe(null)
        setStatus('anonymous')
      },
      reloadMe: async () => {
        await loadMe()
      },
    }),
    [status, me, loadMe],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth phải dùng bên trong AuthProvider')
  return ctx
}
