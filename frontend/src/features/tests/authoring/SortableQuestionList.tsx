import type { ReactNode } from 'react'
import {
  closestCenter,
  DndContext,
  KeyboardSensor,
  PointerSensor,
  useSensor,
  useSensors,
  type Announcements,
  type DragEndEvent,
  type UniqueIdentifier,
} from '@dnd-kit/core'
import {
  SortableContext,
  sortableKeyboardCoordinates,
  useSortable,
  verticalListSortingStrategy,
} from '@dnd-kit/sortable'
import { CSS } from '@dnd-kit/utilities'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

// Danh sách kéo thả cho câu, nhóm và lựa chọn (R-15). Mỗi dòng có tay kéo (chuột, cảm ứng,
// bàn phím qua KeyboardSensor) và nút Lên/Xuống thay thế (NFR-UX-05).

const SCREEN_READER_INSTRUCTIONS =
  'Nhấn phím cách hoặc Enter để nhấc mục lên. Dùng mũi tên lên, xuống để di chuyển, ' +
  'nhấn phím cách hoặc Enter lần nữa để thả, Esc để hủy. Có thể dùng nút Lên, Xuống thay cho kéo thả.'

export interface SortableListProps<T> {
  items: T[]
  getKey: (item: T) => string
  /** Tên mục theo vị trí, viết thường, vd. "câu 3", "lựa chọn B". */
  itemLabel: (index: number, item: T) => string
  onMove: (from: number, to: number) => void
  /** `controls` gồm tay kéo và nút Lên/Xuống; đặt ở chỗ phù hợp trong dòng. */
  renderItem: (item: T, index: number, controls: ReactNode) => ReactNode
  className?: string
  rowClassName?: string
}

export function SortableList<T>({
  items,
  getKey,
  itemLabel,
  onMove,
  renderItem,
  className,
  rowClassName,
}: SortableListProps<T>) {
  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 5 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  )
  const ids = items.map(getKey)
  const labelOf = (id: UniqueIdentifier | undefined) => {
    const index = ids.indexOf(String(id))
    return index >= 0 ? itemLabel(index, items[index]) : 'mục'
  }
  const positionOf = (id: UniqueIdentifier | undefined) => ids.indexOf(String(id)) + 1

  const announcements: Announcements = {
    onDragStart: ({ active }) => `Đã nhấc ${labelOf(active.id)}.`,
    onDragOver: ({ active, over }) =>
      over ? `${labelOf(active.id)} đang ở vị trí ${positionOf(over.id)}.` : undefined,
    onDragEnd: ({ active, over }) =>
      over ? `Đã thả ${labelOf(active.id)} vào vị trí ${positionOf(over.id)}.` : 'Đã thả.',
    onDragCancel: ({ active }) => `Đã hủy kéo ${labelOf(active.id)}.`,
  }

  const onDragEnd = ({ active, over }: DragEndEvent) => {
    if (!over || active.id === over.id) return
    const from = ids.indexOf(String(active.id))
    const to = ids.indexOf(String(over.id))
    if (from >= 0 && to >= 0) onMove(from, to)
  }

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={closestCenter}
      onDragEnd={onDragEnd}
      accessibility={{
        announcements,
        screenReaderInstructions: { draggable: SCREEN_READER_INSTRUCTIONS },
      }}
    >
      <SortableContext items={ids} strategy={verticalListSortingStrategy}>
        <div className={cn('space-y-3', className)}>
          {items.map((item, index) => (
            <SortableRow
              key={ids[index]}
              id={ids[index]}
              label={itemLabel(index, item)}
              first={index === 0}
              last={index === items.length - 1}
              onUp={() => onMove(index, index - 1)}
              onDown={() => onMove(index, index + 1)}
              className={rowClassName}
            >
              {(controls) => renderItem(item, index, controls)}
            </SortableRow>
          ))}
        </div>
      </SortableContext>
    </DndContext>
  )
}

function SortableRow({
  id,
  label,
  first,
  last,
  onUp,
  onDown,
  className,
  children,
}: {
  id: string
  label: string
  first: boolean
  last: boolean
  onUp: () => void
  onDown: () => void
  className?: string
  children: (controls: ReactNode) => ReactNode
}) {
  const {
    attributes,
    listeners,
    setNodeRef,
    setActivatorNodeRef,
    transform,
    transition,
    isDragging,
  } = useSortable({ id })

  const controls = (
    <div className="flex shrink-0 items-center gap-1">
      <button
        type="button"
        ref={setActivatorNodeRef}
        {...attributes}
        {...listeners}
        aria-label={`Kéo để sắp xếp ${label}`}
        className="h-8 cursor-grab touch-none rounded-[var(--radius)] border border-dashed border-border px-2 text-xs text-muted-foreground hover:bg-muted focus-visible:outline-2 focus-visible:outline-primary active:cursor-grabbing"
      >
        Kéo
      </button>
      <Button
        type="button"
        variant="ghost"
        size="sm"
        className="px-2 text-xs"
        disabled={first}
        aria-label={`Đưa ${label} lên`}
        onClick={onUp}
      >
        Lên
      </Button>
      <Button
        type="button"
        variant="ghost"
        size="sm"
        className="px-2 text-xs"
        disabled={last}
        aria-label={`Đưa ${label} xuống`}
        onClick={onDown}
      >
        Xuống
      </Button>
    </div>
  )

  return (
    <div
      ref={setNodeRef}
      data-sortable-row=""
      style={{ transform: CSS.Translate.toString(transform), transition }}
      className={cn(isDragging && 'relative z-10 opacity-80 shadow-lg', className)}
    >
      {children(controls)}
    </div>
  )
}
