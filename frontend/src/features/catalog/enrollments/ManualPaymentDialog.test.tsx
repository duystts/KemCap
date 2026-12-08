import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import ManualPaymentDialog from './ManualPaymentDialog'

beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function () {
    this.removeAttribute('open')
  }
})

function renderDialog(debtVnd: number) {
  const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
    new Response(JSON.stringify({ id: 'pay-1' }), {
      status: 201,
      headers: { 'Content-Type': 'application/json' },
    }),
  )
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(
    <QueryClientProvider client={client}>
      <ManualPaymentDialog enrollmentId="enr-1" debtVnd={debtVnd} open onClose={() => {}} />
    </QueryClientProvider>,
  )
  const amount = screen.getByRole('spinbutton')
  return { fetchMock, amount }
}

function paymentCalls(fetchMock: { mock: { calls: unknown[][] } }) {
  return fetchMock.mock.calls.filter(([url]) => String(url).includes('/payments'))
}

describe('ManualPaymentDialog — thu vượt công nợ (ADM-008)', () => {
  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('số tiền vượt công nợ: hỏi lại, bấm Sửa số tiền thì không ghi', async () => {
    const user = userEvent.setup()
    const { fetchMock, amount } = renderDialog(1_000_000)
    await user.clear(amount)
    await user.type(amount, '999999000')
    await user.click(screen.getByRole('button', { name: 'Xác nhận thu học phí' }))

    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent('Số tiền vượt công nợ còn lại')
    await user.click(within(dialog).getByRole('button', { name: 'Sửa số tiền' }))

    await waitFor(() => expect(dialog).not.toHaveAttribute('open'))
    expect(paymentCalls(fetchMock)).toHaveLength(0)
  })

  it('số tiền vượt công nợ: bấm Vẫn ghi nhận thì mới gửi', async () => {
    const user = userEvent.setup()
    const { fetchMock, amount } = renderDialog(1_000_000)
    await user.clear(amount)
    await user.type(amount, '1500000')
    await user.click(screen.getByRole('button', { name: 'Xác nhận thu học phí' }))

    const dialog = await screen.findByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Vẫn ghi nhận' }))

    await waitFor(() => expect(paymentCalls(fetchMock)).toHaveLength(1))
  })

  it('đúng bằng công nợ: ghi ngay, không hỏi', async () => {
    const user = userEvent.setup()
    const { fetchMock } = renderDialog(1_000_000)
    await user.click(screen.getByRole('button', { name: 'Xác nhận thu học phí' }))

    await waitFor(() => expect(paymentCalls(fetchMock)).toHaveLength(1))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})
