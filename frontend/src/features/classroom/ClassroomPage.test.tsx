import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { DisconnectReason } from 'livekit-client'
import ClassroomPage from './ClassroomPage'

const auth = vi.hoisted(() => ({ role: 'TEACHER' }))

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'me-1', role: auth.role, fullName: 'Người dùng' } }),
}))

// Phòng thật cần LiveKit; kết nối thật được kiểm bằng hai trình duyệt
vi.mock('@livekit/components-react', () => ({
  LiveKitRoom: ({ onDisconnected }: { onDisconnected: (reason?: number) => void }) => (
    <div>
      <button onClick={() => onDisconnected(DisconnectReason.CLIENT_INITIATED)}>Tự rời</button>
      <button onClick={() => onDisconnected(DisconnectReason.SIGNAL_CLOSE)}>Mất mạng</button>
    </div>
  ),
}))
vi.mock('./ClassroomRoom', () => ({ default: () => null }))
vi.mock('@livekit/components-styles', () => ({}))

function LoginProbe() {
  const location = useLocation()
  return <p>Đăng nhập {location.pathname + location.search}</p>
}

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

const futureSession = { id: 'ses-1', startsAt: '2099-01-01T00:00:00Z', status: 'BOOKED' }

function renderPage(role: string, join: () => Response, session: object = futureSession) {
  auth.role = role
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
    const url = String(input)
    if (url.endsWith('/join')) return join()
    if (url.endsWith('/auth/refresh')) return json(401, { code: 'UNAUTHENTICATED' })
    return json(200, session)
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/sessions/ses-1/classroom']}>
        <Routes>
          <Route path="/sessions/:id/classroom" element={<ClassroomPage />} />
          <Route path="/student/schedule" element={<p>Lịch học viên</p>} />
          <Route path="/teacher/schedule" element={<p>Lịch giáo viên</p>} />
          <Route path="/login" element={<LoginProbe />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const joined = () => json(200, { kind: 'EMBEDDED', token: 't', serverUrl: 'ws://x', roomName: 'r' })
const externalLink = () =>
  json(200, { kind: 'EXTERNAL', url: 'https://meet.google.com/abc-defg-hij' })

describe('ClassroomPage', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('giáo viên tự rời phòng thì tới bước chốt kết quả', async () => {
    renderPage('TEACHER', joined)

    await userEvent.click(await screen.findByRole('button', { name: 'Tự rời' }))

    expect(await screen.findByText('Chốt kết quả buổi học')).toBeInTheDocument()
  })

  it('học viên tự rời phòng thì về lịch học', async () => {
    renderPage('STUDENT', joined)

    await userEvent.click(await screen.findByRole('button', { name: 'Tự rời' }))

    expect(await screen.findByText('Lịch học viên')).toBeInTheDocument()
  })

  it('mất mạng không phải rời phòng: không hỏi chốt kết quả, cho vào lại', async () => {
    renderPage('TEACHER', joined)

    await userEvent.click(await screen.findByRole('button', { name: 'Mất mạng' }))

    expect(await screen.findByText('Mất kết nối phòng học')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Vào lại phòng' })).toBeInTheDocument()
    expect(screen.queryByText('Chốt kết quả buổi học')).not.toBeInTheDocument()
  })

  it('CRS-002: buổi sắp tới chưa mở phòng thì hiện phòng chờ đếm ngược, không báo lỗi', async () => {
    renderPage('STUDENT', () => json(403, { code: 'ROOM_NOT_OPEN' }))

    expect(await screen.findByText('Phòng chờ')).toBeInTheDocument()
    expect(screen.getByText('Thời gian còn lại:')).toBeInTheDocument()
    expect(screen.getByText(/Phòng học sẽ mở trước giờ học 10 phút/)).toBeInTheDocument()
    expect(screen.queryByText('Không vào được phòng học')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Quay lại lịch học' }))
    expect(await screen.findByText('Lịch học viên')).toBeInTheDocument()
  })

  it('CRS-002: tới giờ mở phòng thì tự vào lại', async () => {
    const startsAt = new Date(Date.now() + 10 * 60 * 1000 + 1500).toISOString()
    let calls = 0
    renderPage('STUDENT', () => (++calls === 1 ? json(403, { code: 'ROOM_NOT_OPEN' }) : joined()), {
      id: 'ses-1',
      startsAt,
      status: 'BOOKED',
    })

    expect(await screen.findByText('Phòng chờ')).toBeInTheDocument()
    expect(
      await screen.findByRole('button', { name: 'Tự rời' }, { timeout: 5000 }),
    ).toBeInTheDocument()
  })

  it('PUB-004: phiên hết hạn (401) thì về đăng nhập kèm redirect về phòng học', async () => {
    renderPage('STUDENT', () => json(401, { code: 'UNAUTHENTICATED' }))

    expect(
      await screen.findByText('Đăng nhập /login?redirect=%2Fsessions%2Fses-1%2Fclassroom'),
    ).toBeInTheDocument()
  })

  it('phòng đã đóng (buổi đã qua): báo đúng lý do từ backend', async () => {
    renderPage('STUDENT', () => json(403, { code: 'ROOM_NOT_OPEN', message: 'x' }), {
      id: 'ses-1',
      startsAt: '2020-01-01T00:00:00Z',
      status: 'COMPLETED',
    })

    expect(await screen.findByText('Không vào được phòng học')).toBeInTheDocument()
    expect(screen.getByText(/Phòng học chỉ mở từ 10 phút trước giờ học/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Quay lại lịch học' }))
    expect(await screen.findByText('Lịch học viên')).toBeInTheDocument()
  })

  it('link phòng họp ngoài: nút mở thẻ mới với noopener,noreferrer, không dựng phòng LiveKit', async () => {
    const open = vi.spyOn(window, 'open').mockReturnValue(null)
    renderPage('STUDENT', externalLink)

    await userEvent.click(await screen.findByRole('button', { name: 'Mở phòng học' }))

    expect(open).toHaveBeenCalledWith(
      'https://meet.google.com/abc-defg-hij',
      '_blank',
      'noopener,noreferrer',
    )
    expect(screen.queryByRole('button', { name: 'Tự rời' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Quay lại lịch học' }))
    expect(await screen.findByText('Lịch học viên')).toBeInTheDocument()
  })

  it('link phòng họp ngoài: giáo viên chốt kết quả ngay trên trang', async () => {
    renderPage('TEACHER', externalLink)

    await userEvent.click(await screen.findByRole('button', { name: 'Chốt kết quả buổi học' }))

    expect(
      await screen.findByText('Chốt kết quả buổi học', { selector: 'h2, h3' }),
    ).toBeInTheDocument()
  })

  it('giáo viên chưa cài link: báo rõ lý do', async () => {
    renderPage('STUDENT', () => json(409, { code: 'MEETING_URL_MISSING' }))

    expect(await screen.findByText('Không vào được phòng học')).toBeInTheDocument()
    expect(screen.getByText(/Giáo viên chưa cài link phòng học/)).toBeInTheDocument()
  })
})
