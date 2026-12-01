import { useCallback } from 'react'
import {
  AudioTrack,
  ConnectionQualityIndicator,
  FocusToggle,
  isTrackReference,
  LockLockedIcon,
  ParticipantName,
  ParticipantPlaceholder,
  ScreenShareIcon,
  TrackMutedIndicator,
  useEnsureTrackRef,
  useFeatureContext,
  useFocusToggle,
  useIsEncrypted,
  useMaybeLayoutContext,
  VideoTrack,
} from '@livekit/components-react'
import { Track } from 'livekit-client'

/**
 * Nội dung một ô video, ghép lại theo đúng cấu trúc mặc định của `ParticipantTile` (LiveKit 2.9):
 * bản mặc định để nút phóng to không có tên cho trình đọc màn hình và ghi "'s screen" tiếng Anh
 * (T153, FR-012). Dùng làm `children` của `ParticipantTile`.
 */
export default function ClassroomTile() {
  const trackRef = useEnsureTrackRef()
  const layout = useMaybeLayoutContext()
  const autoSubscription = useFeatureContext()?.autoSubscription
  const isEncrypted = useIsEncrypted(trackRef.participant)
  const { inFocus } = useFocusToggle({ trackRef, props: {} })

  // như bản mặc định: ô đang phóng to mà thôi nhận hình thì trở lại lưới
  const pinDispatch = layout?.pin.dispatch
  const onSubscriptionStatusChanged = useCallback(
    (subscribed: boolean) => {
      if (trackRef.source && !subscribed && inFocus) pinDispatch?.({ msg: 'clear_pin' })
    },
    [trackRef.source, inFocus, pinDispatch],
  )

  const isVideo =
    trackRef.publication?.kind === 'video' ||
    trackRef.source === Track.Source.Camera ||
    trackRef.source === Track.Source.ScreenShare
  const focusLabel = inFocus ? 'Thu nhỏ, trở lại lưới' : 'Phóng to ô này'

  return (
    <>
      {isTrackReference(trackRef) &&
        (isVideo ? (
          <VideoTrack
            trackRef={trackRef}
            onSubscriptionStatusChanged={onSubscriptionStatusChanged}
            manageSubscription={autoSubscription}
          />
        ) : (
          <AudioTrack
            trackRef={trackRef}
            onSubscriptionStatusChanged={onSubscriptionStatusChanged}
          />
        ))}
      <div className="lk-participant-placeholder">
        <ParticipantPlaceholder />
      </div>
      <div className="lk-participant-metadata">
        <div className="lk-participant-metadata-item">
          {trackRef.source === Track.Source.Camera ? (
            <>
              {isEncrypted && <LockLockedIcon style={{ marginRight: '0.25rem' }} />}
              <TrackMutedIndicator
                trackRef={{ participant: trackRef.participant, source: Track.Source.Microphone }}
                show="muted"
              />
              <ParticipantName />
            </>
          ) : (
            <>
              <ScreenShareIcon style={{ marginRight: '0.25rem' }} />
              <ParticipantName> (màn hình)</ParticipantName>
            </>
          )}
        </div>
        <ConnectionQualityIndicator className="lk-participant-metadata-item" />
      </div>
      <FocusToggle trackRef={trackRef} aria-label={focusLabel} title={focusLabel} />
    </>
  )
}
