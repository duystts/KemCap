import { afterEach, describe, it, expect, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import SlotPicker from './SlotPicker'
import * as schedulingApi from '@/lib/api/scheduling'

const mockSlots: schedulingApi.Slot[] = [
  {
    startsAt: '2026-11-01T09:00:00Z',
    endsAt: '2026-11-01T10:00:00Z',
  },
  {
    startsAt: '2026-11-01T14:00:00Z',
    endsAt: '2026-11-01T15:00:00Z',
  },
]

function renderPicker(props: Partial<Parameters<typeof SlotPicker>[0]> = {}) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  const onSelectSlot = vi.fn()
  render(
    <QueryClientProvider client={queryClient}>
      <SlotPicker enrollmentId="enr-1" selectedSlot={null} onSelectSlot={onSelectSlot} {...props} />
    </QueryClientProvider>,
  )
  return onSelectSlot
}

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.restoreAllMocks()
})

describe('SlotPicker component', () => {
  it('renders date strip and fetches slots', async () => {
    vi.spyOn(schedulingApi, 'fetchSlots').mockResolvedValue(mockSlots)
    const onSelectSlot = renderPicker()

    // Verify header exists
    expect(screen.getByText(/Bước 1: Chọn ngày học/i)).toBeInTheDocument()

    // Wait for slots to finish loading and select the first slot
    const slotBtns = await screen.findAllByTestId('slot-item')
    expect(slotBtns.length).toBeGreaterThan(0)
    await userEvent.click(slotBtns[0])
    expect(onSelectSlot).toHaveBeenCalledWith(mockSlots[0])
  })

  it('chia ngày theo giờ Việt Nam, không theo UTC: 06:30 sáng VN vẫn là hôm nay theo VN', async () => {
    // 2026-11-30T23:30Z = 06:30 ngày 01/12 giờ VN; theo UTC vẫn là 30/11
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-11-30T23:30:00Z') })
    const early: schedulingApi.Slot = {
      startsAt: '2026-12-01T00:00:00Z',
      endsAt: '2026-12-01T00:45:00Z',
    }
    const fetchSlots = vi.spyOn(schedulingApi, 'fetchSlots').mockResolvedValue([early])
    renderPicker({ timeZone: 'Asia/Ho_Chi_Minh' })

    const today = screen.getByRole('button', { name: /Hôm nay/ })
    // ICU của Node có thể in 01-12 thay vì 01/12
    expect(today).toHaveTextContent(/01[/-]12/)
    // khoảng của ngày 01/12 giờ VN: 17:00Z ngày 30/11 → 17:00Z ngày 01/12
    expect(fetchSlots).toHaveBeenCalledWith(
      'enr-1',
      '2026-11-30T17:00:00.000Z',
      '2026-12-01T17:00:00.000Z',
    )
    // khung 07:00 giờ VN hiện đúng giờ VN
    expect(await screen.findByText(/07:00/)).toBeInTheDocument()
  })

  it('không truyền múi giờ thì mặc định giờ Việt Nam', () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-11-30T23:30:00Z') })
    const fetchSlots = vi.spyOn(schedulingApi, 'fetchSlots').mockResolvedValue([])
    renderPicker()
    expect(fetchSlots).toHaveBeenCalledWith(
      'enr-1',
      '2026-11-30T17:00:00.000Z',
      '2026-12-01T17:00:00.000Z',
    )
  })
})
