import { useState } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { act, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { SortableList } from './SortableQuestionList'

// jsdom không tính layout: cho mỗi phần tử sắp xếp được một hộp theo thứ tự trong DOM để
// KeyboardSensor của dnd-kit tìm được vị trí kế tiếp.
const ROW = 60
beforeEach(() => {
  vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (
    this: HTMLElement,
  ) {
    const row = this.closest<HTMLElement>('[data-sortable-row]')
    const list = row?.parentElement
    const index = row && list ? Array.from(list.children).indexOf(row) : 0
    const top = index * ROW
    return {
      x: 0,
      y: top,
      top,
      left: 0,
      right: 400,
      bottom: top + ROW - 10,
      width: 400,
      height: ROW - 10,
      toJSON: () => ({}),
    } as DOMRect
  })
})
afterEach(() => vi.restoreAllMocks())

function Harness({ initial, noun }: { initial: string[]; noun: (i: number) => string }) {
  const [items, setItems] = useState(initial)
  return (
    <SortableList
      items={items}
      getKey={(item) => item}
      itemLabel={noun}
      onMove={(from, to) =>
        setItems((cur) => {
          const next = cur.slice()
          const [moved] = next.splice(from, 1)
          next.splice(to, 0, moved)
          return next
        })
      }
      renderItem={(item, _index, controls) => (
        <div>
          <span data-testid="item">{item}</span>
          {controls}
        </div>
      )}
    />
  )
}

const order = () => screen.getAllByTestId('item').map((el) => el.textContent)

describe('SortableList — sắp xếp chỉ bằng bàn phím (NFR-UX-05)', () => {
  it('nút lên/xuống của câu dùng được bằng Tab + Enter, nút ở đầu/cuối bị khóa', async () => {
    const user = userEvent.setup()
    render(<Harness initial={['C1', 'C2', 'C3']} noun={(i) => `câu ${i + 1}`} />)
    expect(screen.getByRole('button', { name: 'Đưa câu 1 lên' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Đưa câu 3 xuống' })).toBeDisabled()

    act(() => screen.getByRole('button', { name: 'Đưa câu 3 lên' }).focus())
    await user.keyboard('{Enter}')
    expect(order()).toEqual(['C1', 'C3', 'C2'])

    // Focus vẫn ở nút vừa bấm (nay là của câu 2) để bấm tiếp
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Đưa câu 2 lên' }))
    await user.keyboard('{Enter}')
    expect(order()).toEqual(['C3', 'C1', 'C2'])

    act(() => screen.getByRole('button', { name: 'Đưa câu 2 xuống' }).focus())
    await user.keyboard(' ')
    expect(order()).toEqual(['C3', 'C2', 'C1'])
  })

  it('nút lên/xuống của lựa chọn', async () => {
    const user = userEvent.setup()
    render(
      <Harness
        initial={['is', 'are', 'am']}
        noun={(i) => `lựa chọn ${String.fromCharCode(65 + i)}`}
      />,
    )
    act(() => screen.getByRole('button', { name: 'Đưa lựa chọn A xuống' }).focus())
    await user.keyboard('{Enter}')
    expect(order()).toEqual(['are', 'is', 'am'])
  })

  it('tay kéo dùng KeyboardSensor: Space nhấc, mũi tên xuống, Space thả', async () => {
    const user = userEvent.setup()
    render(<Harness initial={['C1', 'C2', 'C3']} noun={(i) => `câu ${i + 1}`} />)
    const handle = screen.getByRole('button', { name: 'Kéo để sắp xếp câu 1' })
    act(() => handle.focus())
    await user.keyboard(' ')
    await user.keyboard('{ArrowDown}')
    await user.keyboard(' ')
    expect(order()).toEqual(['C2', 'C1', 'C3'])
  })

  it('có hướng dẫn tiếng Việt cho trình đọc màn hình', () => {
    render(<Harness initial={['C1', 'C2']} noun={(i) => `câu ${i + 1}`} />)
    const handle = screen.getByRole('button', { name: 'Kéo để sắp xếp câu 1' })
    const describedBy = handle.getAttribute('aria-describedby')!
    expect(document.getElementById(describedBy)).toHaveTextContent('phím cách')
    expect(within(document.body).queryByText(/To pick up a draggable item/)).not.toBeInTheDocument()
  })
})
