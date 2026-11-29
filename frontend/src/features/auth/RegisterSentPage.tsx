import { useState } from 'react'
import { Link, useLocation } from 'react-router'
import { Button } from '@/components/ui/button'
import { authApi } from '@/lib/api/auth'
import { AuthCard } from './AuthCard'
import { signupErrorMessage } from './signupErrors'

/** Sau khi gửi form đăng ký (002 NFR-UX-02): nhắc kiểm tra email, có nút gửi lại. */
export default function RegisterSentPage() {
  const location = useLocation()
  const email = (location.state as { email?: string } | null)?.email
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [sending, setSending] = useState(false)

  const resend = async () => {
    if (!email) return
    setSending(true)
    setMessage(null)
    setError(null)
    try {
      await authApi.resendVerification(email)
      setMessage('Đã gửi lại email xác thực. Link cũ không còn dùng được.')
    } catch (e) {
      setError(signupErrorMessage(e))
    } finally {
      setSending(false)
    }
  }

  return (
    <AuthCard title="Kiểm tra email của bạn" subtitle="Còn một bước để hoàn tất đăng ký">
      <div className="space-y-3 text-sm">
        <p>
          Chúng tôi đã gửi link xác thực tới{' '}
          {email ? <strong>{email}</strong> : 'email bạn đã nhập'}. Bấm vào link trong email để kích
          hoạt tài khoản. Link có hiệu lực trong 24 giờ.
        </p>
        <p className="text-muted-foreground">
          Không thấy email? Hãy kiểm tra thư mục Thư rác (Spam) hoặc chờ vài phút rồi gửi lại.
        </p>
      </div>
      {message && (
        <p role="status" className="text-sm">
          {message}
        </p>
      )}
      {error && (
        <p role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
      {email ? (
        <Button
          type="button"
          variant="outline"
          className="w-full"
          disabled={sending}
          onClick={resend}
        >
          Gửi lại email xác thực
        </Button>
      ) : (
        <p className="text-center text-sm">
          <Link to="/resend-verification" className="text-primary hover:underline">
            Gửi lại email xác thực
          </Link>
        </p>
      )}
      <p className="text-center text-sm text-muted-foreground">
        Email này đã có tài khoản? Đăng nhập hoặc đặt lại mật khẩu.
      </p>
      <p className="flex justify-center gap-4 text-sm">
        <Link to="/login" className="text-primary hover:underline">
          Quay lại đăng nhập
        </Link>
        <Link to="/forgot-password" className="text-primary hover:underline">
          Quên mật khẩu?
        </Link>
      </p>
    </AuthCard>
  )
}
