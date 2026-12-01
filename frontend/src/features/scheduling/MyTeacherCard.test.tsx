import { afterAll, afterEach, beforeAll, describe, expect, it } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import MyTeacherCard from './MyTeacherCard'

let requested = 0
const server = setupServer()

beforeAll(() => server.listen({ onUnhandledFrame: 'error' }))
afterEach(() => {
  cleanup()
  server.resetHandlers()
  requested = 0
})
afterAll(() => server.close())

function renderCard() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <MyTeacherCard />
    </QueryClientProvider>,
  )
}

describe('MyTeacherCard (STU-005)', () => {
  it('hiện tên, chuyên môn và giới thiệu của giáo viên phụ trách, chỉ chữ', async () => {
    server.use(
      http.get('*/api/v1/me/teacher', () =>
        HttpResponse.json({
          teacherId: 't-1',
          fullName: 'Trần Thu Hà',
          bio: '8 năm dạy IELTS',
          specialties: ['IELTS', 'Giao tiếp'],
        }),
      ),
    )
    const { container } = renderCard()

    expect(await screen.findByRole('heading', { name: 'Trần Thu Hà' })).toBeInTheDocument()
    expect(screen.getByText('Giáo viên phụ trách')).toBeInTheDocument()
    expect(screen.getByText(/IELTS, Giao tiếp/)).toBeInTheDocument()
    expect(screen.getByText('8 năm dạy IELTS')).toBeInTheDocument()
    expect(container.querySelector('img, svg')).toBeNull()
  })

  it('chưa có giáo viên (404): không hiện thẻ', async () => {
    server.use(
      http.get('*/api/v1/me/teacher', () => {
        requested++
        return HttpResponse.json({ status: 404, code: 'NOT_FOUND' }, { status: 404 })
      }),
    )
    const { container } = renderCard()

    await waitFor(() => expect(requested).toBe(1))
    expect(container).toBeEmptyDOMElement()
  })
})
