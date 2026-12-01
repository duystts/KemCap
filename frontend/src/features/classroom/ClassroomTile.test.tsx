import { describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import type { ReactNode } from 'react'
import { Track } from 'livekit-client'
import ClassroomTile from './ClassroomTile'

const state = vi.hoisted(() => ({ inFocus: false, source: 'camera' }))

// Ô video thật cần LiveKit; ở đây chỉ kiểm phần nhãn do ứng dụng đặt (T153)
vi.mock('@livekit/components-react', () => ({
  AudioTrack: () => null,
  VideoTrack: () => null,
  ConnectionQualityIndicator: () => null,
  LockLockedIcon: () => null,
  ParticipantPlaceholder: () => null,
  ScreenShareIcon: () => null,
  TrackMutedIndicator: () => null,
  ParticipantName: ({ children }: { children?: ReactNode }) => <span>Lan{children}</span>,
  FocusToggle: (props: Record<string, unknown>) => (
    <button type="button" aria-label={props['aria-label'] as string} />
  ),
  isTrackReference: () => true,
  useEnsureTrackRef: () => ({ source: state.source, participant: {}, publication: undefined }),
  useMaybeLayoutContext: () => undefined,
  useFeatureContext: () => undefined,
  useIsEncrypted: () => false,
  useFocusToggle: () => ({ mergedProps: {}, inFocus: state.inFocus }),
}))

describe('ClassroomTile', () => {
  it('nút phóng to có tên tiếng Việt', () => {
    state.inFocus = false
    state.source = Track.Source.Camera
    render(<ClassroomTile />)
    expect(screen.getByRole('button', { name: 'Phóng to ô này' })).toBeInTheDocument()
  })

  it('ô đang phóng to thì nút đổi tên thành thu nhỏ', () => {
    state.inFocus = true
    state.source = Track.Source.Camera
    render(<ClassroomTile />)
    expect(screen.getByRole('button', { name: 'Thu nhỏ, trở lại lưới' })).toBeInTheDocument()
  })

  it('ô chia sẻ màn hình ghi chú thích tiếng Việt', () => {
    state.inFocus = false
    state.source = Track.Source.ScreenShare
    render(<ClassroomTile />)
    expect(screen.getByText('Lan (màn hình)')).toBeInTheDocument()
  })
})
