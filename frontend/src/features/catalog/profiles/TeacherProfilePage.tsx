import { useState, useEffect } from 'react'
import { useParams } from 'react-router'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { X } from 'lucide-react'
import { toast } from 'sonner'
import { useAuth } from '@/app/AuthProvider'
import {
  fetchTeacherProfile,
  updateTeacherMeetingUrl,
  updateTeacherProfile,
} from '@/lib/api/catalog'
import { fetchUser } from '@/lib/api/users'
import { StatusBadge } from '@/components/StatusBadge'
import AvailabilityEditor from '@/features/scheduling/AvailabilityEditor'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Card, CardHeader, CardTitle, CardContent } from '@/components/ui/card'
import { useApiErrorToast } from '@/components/useApiErrorToast'

const MEETING_URL_MAX = 500

/** Cùng quy tắc với backend (NFR-SEC-15): rỗng để xóa; ngược lại https://, có host, ≤ 500 ký tự. */
function meetingUrlError(value: string): string | null {
  const url = value.trim()
  if (!url) return null
  if (url.length > MEETING_URL_MAX) return 'Link tối đa 500 ký tự'
  if (!url.startsWith('https://')) return 'Link phải bắt đầu bằng https://'
  try {
    if (!new URL(url).hostname || /\s/.test(url)) return 'Link không hợp lệ'
  } catch {
    return 'Link không hợp lệ'
  }
  return null
}

export default function TeacherProfilePage() {
  const { id: paramId } = useParams<{ id: string }>()
  const { me } = useAuth()
  const teacherId = paramId || me?.id || ''

  const isAdmin = me?.role === 'ADMIN'
  const isSelf = me?.id === teacherId
  const canEdit = isAdmin || isSelf

  const queryClient = useQueryClient()
  const showError = useApiErrorToast()

  const [activeTab, setActiveTab] = useState<'profile' | 'availability'>('profile')
  const [editDialogOpen, setEditDialogOpen] = useState(false)

  // Form states
  const [bio, setBio] = useState('')
  const [specialtiesText, setSpecialtiesText] = useState('')
  const [certificates, setCertificates] = useState('')
  const [meetingUrl, setMeetingUrl] = useState('')
  const [meetingUrlInvalid, setMeetingUrlInvalid] = useState<string | null>(null)

  // Giáo viên không đọc được /users/{id}: hồ sơ của chính mình lấy từ /me
  const { data: fetchedUser } = useQuery({
    queryKey: ['user', teacherId],
    queryFn: () => fetchUser(teacherId),
    enabled: !!teacherId && !isSelf,
  })
  const user = isSelf ? me : fetchedUser

  const { data: profile, isLoading } = useQuery({
    queryKey: ['teacher-profile', teacherId],
    queryFn: () => fetchTeacherProfile(teacherId),
    enabled: !!teacherId,
  })

  useEffect(() => {
    if (profile) {
      setBio(profile.bio || '')
      setSpecialtiesText(profile.specialties?.join(', ') || '')
      setCertificates(profile.certificates || '')
      setMeetingUrl(profile.meetingUrl || '')
    }
  }, [profile])

  const updateMutation = useMutation({
    mutationFn: () => {
      const specialties = specialtiesText
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean)
      return updateTeacherProfile(teacherId, {
        bio: bio.trim() || undefined,
        specialties,
        certificates: certificates.trim() || undefined,
      })
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['teacher-profile', teacherId] })
      toast.success('Đã cập nhật hồ sơ giáo viên thành công!')
      setEditDialogOpen(false)
    },
    onError: (err) => showError(err),
  })

  const meetingUrlMutation = useMutation({
    mutationFn: (url: string | null) => updateTeacherMeetingUrl(teacherId, url),
    onSuccess: (saved) => {
      queryClient.setQueryData(['teacher-profile', teacherId], saved)
      toast.success(saved.meetingUrl ? 'Đã lưu link phòng học.' : 'Đã xóa link phòng học.')
    },
    onError: (err) => showError(err),
  })

  const saveMeetingUrl = () => {
    const invalid = meetingUrlError(meetingUrl)
    setMeetingUrlInvalid(invalid)
    if (invalid) return
    meetingUrlMutation.mutate(meetingUrl.trim() || null)
  }

  if (isLoading) {
    return <div className="p-12 text-center text-sm text-slate-400">Đang tải hồ sơ giáo viên…</div>
  }

  return (
    <div className="space-y-6 max-w-7xl mx-auto p-4 sm:p-6">
      {/* Header Banner */}
      <div className="bg-white rounded-2xl border border-slate-200 p-6 shadow-2xs">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div className="flex items-start gap-4">
            <div>
              <div className="flex items-center gap-2 mb-1">
                <h1 className="text-2xl font-bold text-slate-900">
                  {user?.fullName || 'Hồ sơ giáo viên'}
                </h1>
                {user && <StatusBadge status={user.status} />}
              </div>
              <div className="flex flex-wrap items-center gap-3 text-xs text-slate-500">
                <span className="flex items-center gap-1">{user?.email}</span>
                {user?.phone && <span>• {user.phone}</span>}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {canEdit && (
              <Button variant="outline" size="sm" onClick={() => setEditDialogOpen(true)}>
                Cập nhật thông tin
              </Button>
            )}
          </div>
        </div>

        {/* Tab Navigation */}
        <div className="flex border-b border-slate-200 mt-6 -mb-6 gap-6 text-sm font-semibold">
          <button
            type="button"
            onClick={() => setActiveTab('profile')}
            className={`pb-3 border-b-2 transition-colors flex items-center gap-2 ${
              activeTab === 'profile'
                ? 'border-indigo-600 text-indigo-600'
                : 'border-transparent text-slate-500 hover:text-slate-800'
            }`}
          >
            Thông tin chuyên môn
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('availability')}
            className={`pb-3 border-b-2 transition-colors flex items-center gap-2 ${
              activeTab === 'availability'
                ? 'border-indigo-600 text-indigo-600'
                : 'border-transparent text-slate-500 hover:text-slate-800'
            }`}
          >
            Lịch rảnh & Ngày nghỉ
          </button>
        </div>
      </div>

      {/* Tab 1: Profile Details */}
      {activeTab === 'profile' && (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <Card>
            <CardHeader className="pb-3">
              <CardTitle className="text-base font-bold text-slate-800 flex items-center gap-2">
                Chuyên môn & Lĩnh vực giảng dạy
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4">
              <div>
                <span className="text-xs font-semibold text-slate-500 uppercase tracking-wider block mb-2">
                  Lĩnh vực thế mạnh
                </span>
                {profile?.specialties && profile.specialties.length > 0 ? (
                  <div className="flex flex-wrap gap-2">
                    {profile.specialties.map((spec: string, idx: number) => (
                      <span
                        key={idx}
                        className="inline-flex items-center px-3 py-1 rounded-lg text-xs font-semibold bg-indigo-50 text-indigo-700 border border-indigo-200"
                      >
                        {spec}
                      </span>
                    ))}
                  </div>
                ) : (
                  <p className="text-xs text-slate-400 italic">Chưa cập nhật chuyên môn.</p>
                )}
              </div>

              <div className="pt-3 border-t">
                <span className="text-xs font-semibold text-slate-500 uppercase tracking-wider block mb-1">
                  Chứng chỉ sư phạm & Ngoại ngữ
                </span>
                <p className="text-sm font-medium text-slate-800">
                  {profile?.certificates || (
                    <span className="text-slate-400 italic font-normal text-xs">
                      Chưa cập nhật chứng chỉ.
                    </span>
                  )}
                </p>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-3">
              <CardTitle className="text-base font-bold text-slate-800">
                Giới thiệu bản thân (Bio)
              </CardTitle>
            </CardHeader>
            <CardContent>
              {profile?.bio ? (
                <p className="text-sm text-slate-700 whitespace-pre-wrap bg-slate-50 p-4 rounded-xl border leading-relaxed">
                  {profile.bio}
                </p>
              ) : (
                <p className="text-xs text-slate-400 italic">Chưa có bài viết giới thiệu.</p>
              )}
            </CardContent>
          </Card>
        </div>
      )}

      {activeTab === 'profile' && (
        <Card>
          <CardHeader className="pb-3">
            <CardTitle className="text-base font-bold text-slate-800">Link phòng học</CardTitle>
          </CardHeader>
          <CardContent className="space-y-3">
            <p className="text-xs text-slate-500">
              Link Google Meet, Zoom… dùng cho mọi buổi học. Học viên chỉ thấy link trong khung giờ
              mở phòng của buổi học.
            </p>
            {profile?.meetingUrl?.startsWith('https://') ? (
              <a
                href={profile.meetingUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="text-sm text-indigo-700 underline break-all"
              >
                {profile.meetingUrl}
              </a>
            ) : (
              <p className="text-xs text-slate-400 italic">Chưa cài link phòng học.</p>
            )}
            {canEdit && (
              <form
                onSubmit={(e) => {
                  e.preventDefault()
                  saveMeetingUrl()
                }}
                className="space-y-2 pt-3 border-t"
                noValidate
              >
                <label htmlFor="meeting-url" className="block text-xs font-semibold text-slate-700">
                  Link phòng học
                </label>
                <div className="flex flex-col sm:flex-row gap-2">
                  <Input
                    id="meeting-url"
                    type="url"
                    inputMode="url"
                    maxLength={MEETING_URL_MAX}
                    placeholder="https://meet.google.com/abc-defg-hij"
                    value={meetingUrl}
                    aria-invalid={!!meetingUrlInvalid}
                    aria-describedby={meetingUrlInvalid ? 'meeting-url-error' : undefined}
                    onChange={(e) => {
                      setMeetingUrl(e.target.value)
                      setMeetingUrlInvalid(null)
                    }}
                  />
                  <Button type="submit" disabled={meetingUrlMutation.isPending}>
                    {meetingUrlMutation.isPending ? 'Đang lưu…' : 'Lưu link'}
                  </Button>
                </div>
                {meetingUrlInvalid ? (
                  <p id="meeting-url-error" className="text-xs text-red-600">
                    {meetingUrlInvalid}
                  </p>
                ) : (
                  <p className="text-xs text-slate-400">Để trống rồi lưu để xóa link.</p>
                )}
              </form>
            )}
          </CardContent>
        </Card>
      )}

      {/* Tab 2: Availability Editor */}
      {activeTab === 'availability' && <AvailabilityEditor teacherIdOverride={teacherId} />}

      {/* Dialog Chỉnh sửa hồ sơ giáo viên */}
      {editDialogOpen && (
        <div className="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl shadow-xl max-w-md w-full p-6 space-y-4 animate-in fade-in zoom-in-95 duration-200">
            <div className="flex items-center justify-between pb-2 border-b">
              <h3 className="text-base font-bold text-slate-800">Cập nhật hồ sơ giáo viên</h3>
              <button
                type="button"
                aria-label="Đóng"
                onClick={() => setEditDialogOpen(false)}
                className="p-1 rounded-lg text-slate-400 hover:text-slate-700 hover:bg-slate-100"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>

            <form
              onSubmit={(e) => {
                e.preventDefault()
                updateMutation.mutate()
              }}
              className="space-y-4"
            >
              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">
                  Chuyên môn (phân cách bằng dấu phẩy)
                </label>
                <Input
                  placeholder="IELTS Speaking, Giao tiếp thương mại, Phát âm…"
                  value={specialtiesText}
                  onChange={(e) => setSpecialtiesText(e.target.value)}
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">
                  Chứng chỉ sư phạm / Ngoại ngữ
                </label>
                <Input
                  placeholder="IELTS 8.5, CELTA Grade A, TESOL…"
                  value={certificates}
                  onChange={(e) => setCertificates(e.target.value)}
                />
              </div>

              <div>
                <label className="block text-xs font-semibold text-slate-700 mb-1">
                  Giới thiệu bản thân (Bio)
                </label>
                <textarea
                  rows={4}
                  placeholder="Kinh nghiệm giảng dạy, triết lý sư phạm, phong cách giảng dạy…"
                  value={bio}
                  onChange={(e) => setBio(e.target.value)}
                  className="w-full px-3 py-2 text-sm border rounded-lg bg-white"
                />
              </div>

              <div className="flex justify-end gap-2 pt-2 border-t">
                <Button type="button" variant="outline" onClick={() => setEditDialogOpen(false)}>
                  Hủy
                </Button>
                <Button type="submit" disabled={updateMutation.isPending}>
                  {updateMutation.isPending ? 'Đang lưu…' : 'Lưu hồ sơ'}
                </Button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  )
}
