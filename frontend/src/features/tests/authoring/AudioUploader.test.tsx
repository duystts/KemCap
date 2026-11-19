import { useState } from 'react'
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { AudioUploader } from './AudioUploader'

const server = setupServer()
const uploads = vi.fn()

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => {
  uploads.mockReset()
  URL.createObjectURL = vi.fn(() => 'blob:nghe-thu')
  URL.revokeObjectURL = vi.fn()
  server.use(
    http.get('*/api/v1/test-media/:id', () =>
      HttpResponse.arrayBuffer(new Uint8Array([1, 2, 3]).buffer, {
        headers: { 'Content-Type': 'audio/mpeg' },
      }),
    ),
  )
})
afterEach(() => server.resetHandlers())
afterAll(() => server.close())

function Harness() {
  const [assetId, setAssetId] = useState<string | null>(null)
  return (
    <>
      <AudioUploader assetId={assetId} onChange={setAssetId} />
      <output data-testid="asset">{assetId ?? ''}</output>
    </>
  )
}

const mp3 = () => new File([new Uint8Array([1, 2, 3])], 'bai-nghe.mp3', { type: 'audio/mpeg' })

describe('AudioUploader (S-US2.5, FR-S13)', () => {
  it('chặn tệp .ogg phía client, không gửi lên server', async () => {
    server.use(http.post('*/api/v1/test-media', () => (uploads(), HttpResponse.json({}))))
    const user = userEvent.setup({ applyAccept: false })
    render(<Harness />)
    await user.upload(
      screen.getByLabelText('Chọn tệp âm thanh'),
      new File(['x'], 'bai-nghe.ogg', { type: 'audio/ogg' }),
    )
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Chỉ nhận tệp mp3, m4a, wav hoặc webm',
    )
    expect(uploads).not.toHaveBeenCalled()
  })

  it('chặn tệp lớn hơn 20 MB phía client', async () => {
    server.use(http.post('*/api/v1/test-media', () => (uploads(), HttpResponse.json({}))))
    const user = userEvent.setup()
    render(<Harness />)
    const big = mp3()
    Object.defineProperty(big, 'size', { value: 21 * 1024 * 1024 })
    await user.upload(screen.getByLabelText('Chọn tệp âm thanh'), big)
    expect(await screen.findByRole('alert')).toHaveTextContent('lớn hơn 20 MB')
    expect(uploads).not.toHaveBeenCalled()
  })

  it('tải thành công thì gán asset và hiện trình phát preload="metadata" từ object URL', async () => {
    server.use(
      http.post('*/api/v1/test-media', () =>
        HttpResponse.json({ assetId: 'asset-9', contentType: 'audio/mpeg', sizeBytes: 3 }),
      ),
    )
    const user = userEvent.setup()
    const { container } = render(<Harness />)
    await user.upload(screen.getByLabelText('Chọn tệp âm thanh'), mp3())
    expect(await screen.findByTestId('asset')).toHaveTextContent('asset-9')
    await screen.findByLabelText('Nghe thử')
    const audio = container.querySelector('audio')!
    expect(audio).toHaveAttribute('preload', 'metadata')
    expect(audio).toHaveAttribute('src', 'blob:nghe-thu')
  })

  it.each([
    [422, 'FILE_TYPE_NOT_ALLOWED', 'Định dạng tệp không được hỗ trợ'],
    [413, 'FILE_TOO_LARGE', 'vượt quá dung lượng cho phép (20 MB)'],
  ])('server trả %i %s thì hiện thông điệp tiếng Việt', async (status, code, message) => {
    server.use(
      http.post('*/api/v1/test-media', () =>
        HttpResponse.json({ status, code, detail: 'Unsupported' }, { status }),
      ),
    )
    const user = userEvent.setup()
    render(<Harness />)
    await user.upload(screen.getByLabelText('Chọn tệp âm thanh'), mp3())
    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(screen.getByTestId('asset')).toHaveTextContent('')
  })
})
