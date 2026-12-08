import { afterEach, describe, expect, it, vi } from 'vitest'
import { render, screen } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router'
import StudentsListPage from './StudentsListPage'

vi.mock('@/app/AuthProvider', () => ({
  useAuth: () => ({ me: { id: 'teacher-1', role: 'TEACHER' } }),
}))

const student = (id: string, fullName: string) => ({
  id,
  fullName,
  email: `${id}@example.com`,
  status: 'ACTIVE',
  selfReportedLevel: null,
  teacherIds: ['teacher-1'],
  needsConsulting: false,
})

afterEach(() => vi.restoreAllMocks())

describe('StudentsListPage: nhãn "Có lộ trình chờ duyệt" (003 FR-P17)', () => {
  it('chỉ học viên có bản nháp mang nhãn, link mở tab Lộ trình', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const path = new URL(String(input)).pathname
      const body = path.endsWith('/path-drafts')
        ? [{ studentId: 'stu-1', pathId: 'draft-1', generatedAt: '2026-11-28T03:05:00Z' }]
        : [student('stu-1', 'Nguyễn An'), student('stu-2', 'Trần Bình')]
      return new Response(JSON.stringify(body), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    })
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    render(
      <QueryClientProvider client={client}>
        <MemoryRouter>
          <StudentsListPage />
        </MemoryRouter>
      </QueryClientProvider>,
    )

    expect(await screen.findByText('Trần Bình')).toBeInTheDocument()
    const labels = await screen.findAllByRole('link', { name: 'Có lộ trình chờ duyệt' })
    expect(labels).toHaveLength(1)
    expect(labels[0]).toHaveAttribute('href', '/teacher/students/stu-1?tab=path')
  })
})
