import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { resetTestsAuthoringMock, testsAuthoringHandlers } from '@/mocks/handlers/tests-authoring'
import TopicsPage from './TopicsPage'

// Danh mục chủ đề của giáo vụ (S-US2.16) chạy trên MSW tests-authoring.ts.
const server = setupServer(...testsAuthoringHandlers)

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
beforeEach(() => resetTestsAuthoringMock())
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <TopicsPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

const names = (list: HTMLElement) =>
  within(list)
    .getAllByRole('listitem')
    .map((li) => li.querySelector('span')?.textContent)

describe('TopicsPage (S-US2.16)', () => {
  it('liệt kê chủ đề kèm trạng thái, lọc theo đang dùng / ngừng dùng', async () => {
    const user = userEvent.setup()
    renderPage()
    expect(
      await screen.findByRole('heading', { name: 'Danh mục (11 đang dùng / 12)' }),
    ).toBeInTheDocument()
    const list = screen.getByRole('list')
    expect(names(list)).toContain('Giới từ')
    expect(names(list)).toContain('Thì tương lai gần')

    await user.click(screen.getByRole('button', { name: 'Ngừng dùng', pressed: false }))
    expect(names(screen.getByRole('list'))).toEqual(['Thì tương lai gần'])
    await user.click(screen.getByRole('button', { name: 'Đang dùng', pressed: false }))
    expect(names(screen.getByRole('list'))).not.toContain('Thì tương lai gần')
  })

  it('thêm chủ đề mới; trùng tên (khác hoa thường) thì báo lỗi ngay tại ô', async () => {
    const user = userEvent.setup()
    renderPage()
    const input = await screen.findByLabelText('Thêm chủ đề')

    await user.type(input, 'Câu bị động')
    await user.click(screen.getByRole('button', { name: 'Thêm' }))
    expect(await screen.findByText('Câu bị động')).toBeInTheDocument()
    expect(input).toHaveValue('')

    await user.type(input, '  giới TỪ ')
    await user.click(screen.getByRole('button', { name: 'Thêm' }))
    expect(await screen.findByText(/Đã có chủ đề cùng tên/)).toBeInTheDocument()
    expect(input).toHaveAttribute('aria-invalid', 'true')

    await user.clear(input)
    await user.click(screen.getByRole('button', { name: 'Thêm' }))
    expect(screen.getByText('Chưa nhập tên chủ đề.')).toBeInTheDocument()
  })

  it('đổi tên, ngừng dùng rồi dùng lại; không có nút xóa', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Đổi tên chủ đề Mạo từ' }))
    const rename = screen.getByRole('textbox', { name: 'Tên mới cho chủ đề Mạo từ' })
    await user.clear(rename)
    await user.type(rename, 'Mạo từ a/an/the')
    await user.click(screen.getByRole('button', { name: 'Lưu' }))
    expect(await screen.findByText('Mạo từ a/an/the')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Ngừng dùng chủ đề Mạo từ a/an/the' }))
    expect(
      await screen.findByRole('button', { name: 'Dùng lại chủ đề Mạo từ a/an/the' }),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('heading', { name: 'Danh mục (10 đang dùng / 12)' }),
    ).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Dùng lại chủ đề Mạo từ a/an/the' }))
    expect(
      await screen.findByRole('button', { name: 'Ngừng dùng chủ đề Mạo từ a/an/the' }),
    ).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Xóa/ })).toBeNull()
  })

  it('đổi tên trùng chủ đề khác thì báo lỗi tại dòng đó', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Đổi tên chủ đề Mạo từ' }))
    const rename = screen.getByRole('textbox', { name: 'Tên mới cho chủ đề Mạo từ' })
    await user.clear(rename)
    await user.type(rename, 'so sánh')
    await user.click(screen.getByRole('button', { name: 'Lưu' }))
    expect(await screen.findByText(/Đã có chủ đề cùng tên/)).toBeInTheDocument()
    expect(screen.getByRole('textbox', { name: 'Tên mới cho chủ đề Mạo từ' })).toBeInTheDocument()
  })
})
