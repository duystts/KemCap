import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { cleanup, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import { resetTestsTakingMock, testsTakingHandlers } from '@/mocks/handlers/tests-taking'
import { usersHandlers } from '@/mocks/handlers/users'
import UsersPage from './UsersPage'

// S-US3.8: giáo vụ cho học viên làm lại test thử sớm.
const server = setupServer(...usersHandlers, ...testsTakingHandlers)
let retakes: string[] = []

beforeAll(() => {
  server.listen({ onUnhandledFrame: 'error' })
  HTMLDialogElement.prototype.showModal = function () {
    this.setAttribute('open', '')
  }
  HTMLDialogElement.prototype.close = function () {
    this.removeAttribute('open')
  }
})
beforeEach(() => {
  resetTestsTakingMock()
  retakes = []
  server.use(
    http.post('*/api/v1/students/:id/placement-retake', ({ params }) => {
      retakes.push(String(params.id))
    }),
  )
})
afterEach(() => {
  cleanup()
  server.resetHandlers()
})
afterAll(() => server.close())

describe('UsersPage — cho làm lại test sớm (S-US3.8)', () => {
  it('chỉ hàng học viên đang hoạt động có nút; xác nhận thì gọi placement-retake', async () => {
    const user = userEvent.setup()
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <UsersPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )
    const row = (await screen.findByText('Lê Học Viên')).closest('tr') as HTMLElement
    expect(screen.getAllByRole('button', { name: 'Cho làm lại test sớm' })).toHaveLength(1)
    await user.click(within(row).getByRole('button', { name: 'Cho làm lại test sớm' }))
    const dialog = await screen.findByRole('dialog')
    expect(dialog).toHaveTextContent(/Lê Học Viên/)
    await user.click(within(dialog).getByRole('button', { name: 'Cho phép' }))
    await waitFor(() => expect(retakes).toEqual(['user-student-1']))
    await waitFor(() => expect(dialog).not.toHaveAttribute('open'))
  })
})
