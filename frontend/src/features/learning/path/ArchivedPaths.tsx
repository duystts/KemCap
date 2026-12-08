import { useQuery } from '@tanstack/react-query'
import { fetchArchivedPaths, type LearningPathDto } from '@/lib/api/learning'
import { formatVnDate } from './vnDate'

/**
 * Lộ trình đã lưu trữ (003 R-09, FR-P13): danh sách gập, chỉ đọc, mới lưu trữ trước. Học viên
 * xem được của mình; không có lộ trình nào thì không hiện gì.
 */
export default function ArchivedPaths({ studentId }: { studentId: string }) {
  const { data: paths = [] } = useQuery({
    queryKey: ['archived-paths', studentId],
    queryFn: () => fetchArchivedPaths(studentId),
    retry: false,
  })

  if (paths.length === 0) return null

  return (
    <details className="group rounded-xl border border-border bg-white p-5">
      <summary className="cursor-pointer font-serif text-base font-semibold">
        Lộ trình đã lưu trữ ({paths.length})
      </summary>
      <ul aria-label="Lộ trình đã lưu trữ" className="mt-4 space-y-3">
        {paths.map((p) => (
          <li key={p.id}>
            <ArchivedPath path={p} />
          </li>
        ))}
      </ul>
    </details>
  )
}

function ArchivedPath({ path }: { path: LearningPathDto }) {
  return (
    <details className="rounded-lg border border-border bg-muted/30 px-4 py-3">
      <summary className="cursor-pointer text-sm">
        <span className="font-semibold">{path.title}</span>
        {path.archivedAt && (
          <span className="ml-2 text-xs text-muted-foreground">
            Lưu trữ ngày {formatVnDate(path.archivedAt)}
          </span>
        )}
      </summary>
      <div className="mt-3 space-y-3 text-sm">
        {path.source === 'PLACEMENT' && path.sourceSubmittedAt && (
          <p className="text-xs text-muted-foreground">
            Lập từ kết quả test đầu vào ngày {formatVnDate(path.sourceSubmittedAt)}
          </p>
        )}
        {path.milestones.length === 0 ? (
          <p className="text-xs text-muted-foreground">Không có chặng nào.</p>
        ) : (
          <ol className="list-decimal space-y-2 pl-5">
            {path.milestones.map((m) => (
              <li key={m.id}>
                <span className="font-medium">{m.title}</span>
                {m.topics.length > 0 && (
                  <ul className="mt-1 list-disc space-y-0.5 pl-5 text-xs text-muted-foreground">
                    {m.topics.map((t) => (
                      <li key={t.id}>
                        {t.title}
                        {t.objective ? ` — ${t.objective}` : ''}
                        {t.status === 'DONE' ? ' (đã hoàn thành)' : ''}
                      </li>
                    ))}
                  </ul>
                )}
              </li>
            ))}
          </ol>
        )}
      </div>
    </details>
  )
}
