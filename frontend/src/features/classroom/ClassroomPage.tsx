import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import { toast } from 'sonner'
import { LiveKitRoom } from '@livekit/components-react'
import { DisconnectReason } from 'livekit-client'
import '@livekit/components-styles'
import { useAuth } from '@/app/AuthProvider'
import { joinClassroom, type JoinInfo } from '@/lib/api/scheduling'
import SessionOutcomeDialog from '@/features/scheduling/SessionOutcomeDialog'
import { Button } from '@/components/ui/button'
import { errorMessage } from '@/components/useApiErrorToast'
import ClassroomRoom from './ClassroomRoom'

export default function ClassroomPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const { me } = useAuth()
  const isTeacher = me?.role === 'TEACHER'
  const schedulePath = isTeacher ? '/teacher/schedule' : '/student/schedule'

  const [outcomeDialogOpen, setOutcomeDialogOpen] = useState(false)
  const [connectionLost, setConnectionLost] = useState(false)

  const {
    data: joinInfo,
    isLoading,
    error,
  } = useQuery<JoinInfo>({
    queryKey: ['join-room', id],
    queryFn: () => joinClassroom(id!),
    enabled: !!id,
    // Mỗi lần vào lại lấy token mới
    gcTime: 0,
    staleTime: 0,
  })

  // Tạo RTCPeerConnection lần đầu khởi động cả bộ WebRTC của trình duyệt (hơn 1 giây CPU trên điện thoại
  // tầm trung). Đợi trang vẽ xong khung phòng học rồi mới kết nối, để học viên không nhìn màn hình trống.
  const [readyToConnect, setReadyToConnect] = useState(false)
  useEffect(() => {
    if (!joinInfo || joinInfo.kind !== 'EMBEDDED') return
    let timer: ReturnType<typeof setTimeout> | undefined
    const frame = requestAnimationFrame(() => {
      timer = setTimeout(() => setReadyToConnect(true), 0)
    })
    return () => {
      cancelAnimationFrame(frame)
      clearTimeout(timer)
    }
  }, [joinInfo])

  const handleDisconnected = useCallback(
    (reason?: DisconnectReason) => {
      // Mất mạng hoặc bị ngắt từ máy chủ không phải là rời phòng: chưa được hỏi kết quả buổi học
      if (reason !== DisconnectReason.CLIENT_INITIATED) {
        setConnectionLost(true)
        return
      }
      if (isTeacher) {
        setOutcomeDialogOpen(true)
      } else {
        navigate(schedulePath)
      }
    },
    [isTeacher, navigate, schedulePath],
  )

  if (isLoading) {
    return (
      <div className="fixed-palette h-dvh w-screen bg-slate-950 text-white flex flex-col items-center justify-center p-4">
        <h2 className="text-lg">Đang chuẩn bị phòng học…</h2>
      </div>
    )
  }

  if (error || !joinInfo) {
    return (
      <div className="fixed-palette h-dvh w-screen bg-slate-950 text-white flex flex-col items-center justify-center p-4 text-center">
        <h2 className="text-xl">Không vào được phòng học</h2>
        <p className="text-sm text-slate-300 max-w-md mt-2 mb-6">{errorMessage(error)}</p>
        <Button onClick={() => navigate(schedulePath)}>Quay lại lịch học</Button>
      </div>
    )
  }

  const outcomeDialog = id && (
    <SessionOutcomeDialog
      sessionId={id}
      open={outcomeDialogOpen}
      onClose={() => {
        setOutcomeDialogOpen(false)
        navigate(schedulePath)
      }}
      onSuccess={() => navigate(schedulePath)}
    />
  )

  // Link phòng họp ngoài (R-23): mở ở thẻ mới, không cho trang họp truy cập lại cửa sổ này (NFR-SEC-15)
  if (joinInfo.kind === 'EXTERNAL') {
    return (
      <div className="fixed-palette h-dvh w-screen bg-slate-950 text-white flex flex-col items-center justify-center p-4 text-center">
        <h2 className="text-xl">Lớp học trực tuyến 1-1</h2>
        <p className="text-sm text-slate-300 max-w-md mt-2 mb-6">
          Buổi học diễn ra trên phòng họp của giáo viên. Bấm nút dưới đây để mở phòng ở thẻ mới.
        </p>
        <div className="flex flex-wrap justify-center gap-2">
          <Button
            disabled={!joinInfo.url.startsWith('https://')}
            onClick={() => {
              // phòng thủ thêm lớp: backend đã kiểm https:// khi lưu (NFR-SEC-15)
              if (joinInfo.url.startsWith('https://'))
                window.open(joinInfo.url, '_blank', 'noopener,noreferrer')
            }}
          >
            Mở phòng học
          </Button>
          {isTeacher && (
            <Button
              variant="outline"
              className="text-slate-900"
              onClick={() => setOutcomeDialogOpen(true)}
            >
              Chốt kết quả buổi học
            </Button>
          )}
          <Button
            variant="outline"
            className="text-slate-900"
            onClick={() => navigate(schedulePath)}
          >
            Quay lại lịch học
          </Button>
        </div>
        {outcomeDialog}
      </div>
    )
  }

  if (connectionLost) {
    return (
      <div className="fixed-palette h-dvh w-screen bg-slate-950 text-white flex flex-col items-center justify-center p-4 text-center">
        <h2 className="text-xl">Mất kết nối phòng học</h2>
        <p className="text-sm text-slate-300 max-w-md mt-2 mb-6">
          Kiểm tra mạng rồi vào lại. Buổi học chưa được ghi nhận kết quả.
        </p>
        <div className="flex gap-2">
          <Button
            variant="outline"
            className="text-slate-900"
            onClick={() => navigate(schedulePath)}
          >
            Quay lại lịch học
          </Button>
          <Button onClick={() => window.location.reload()}>Vào lại phòng</Button>
        </div>
      </div>
    )
  }

  return (
    <div className="fixed-palette h-dvh w-screen bg-slate-950 text-white flex flex-col overflow-hidden relative">
      <div className="h-12 border-b border-slate-800 bg-slate-900 px-4 flex items-center justify-between shrink-0 text-xs">
        <span className="font-semibold text-slate-200">Lớp học trực tuyến 1-1</span>
        <span className="text-slate-300 truncate ml-3">
          {me?.fullName || me?.email} ({isTeacher ? 'Giáo viên' : 'Học viên'})
        </span>
      </div>

      <div className="flex-1 relative overflow-hidden">
        <LiveKitRoom
          video
          audio
          token={joinInfo.token}
          serverUrl={joinInfo.serverUrl}
          connect={readyToConnect}
          onDisconnected={handleDisconnected}
          onMediaDeviceFailure={() =>
            toast.error('Không dùng được micro hoặc camera. Hãy kiểm tra quyền của trình duyệt.')
          }
          data-lk-theme="default"
          className="h-full w-full"
        >
          <ClassroomRoom />
        </LiveKitRoom>
      </div>

      {outcomeDialog}
    </div>
  )
}
