import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'
import {
  createKnowledgeDoc,
  deleteKnowledgeDoc,
  fetchAiStatus,
  fetchKnowledgeDocs,
  reindexKnowledgeDocs,
  updateKnowledgeDoc,
  type KnowledgeCategory,
  type KnowledgeDoc,
} from '@/lib/api/ai'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { useApiErrorToast } from '@/components/useApiErrorToast'

const CATEGORIES: { value: KnowledgeCategory; label: string }[] = [
  { value: 'GENERAL', label: 'Chung' },
  { value: 'BOOKING', label: 'Đặt lịch' },
  { value: 'BILLING', label: 'Gói học & Học phí' },
  { value: 'PLACEMENT', label: 'Test đầu vào' },
  { value: 'LEARNING', label: 'Lộ trình & Học tập' },
  { value: 'POLICY', label: 'Chính sách' },
]

export default function AdminAiKnowledgePage() {
  const queryClient = useQueryClient()
  const showError = useApiErrorToast()

  const [editing, setEditing] = useState<KnowledgeDoc | null>(null)
  const [title, setTitle] = useState('')
  const [category, setCategory] = useState<KnowledgeCategory>('GENERAL')
  const [content, setContent] = useState('')
  const [active, setActive] = useState(true)

  const statusQuery = useQuery({ queryKey: ['ai-status'], queryFn: fetchAiStatus })
  const docsQuery = useQuery({ queryKey: ['ai-knowledge'], queryFn: fetchKnowledgeDocs })

  const resetForm = () => {
    setEditing(null)
    setTitle('')
    setCategory('GENERAL')
    setContent('')
    setActive(true)
  }

  const saveMutation = useMutation({
    mutationFn: () =>
      editing
        ? updateKnowledgeDoc(editing.id, { title, category, content, active })
        : createKnowledgeDoc({ title, category, content, active }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['ai-knowledge'] })
      queryClient.invalidateQueries({ queryKey: ['ai-status'] })
      toast.success(editing ? 'Đã cập nhật tài liệu RAG' : 'Đã thêm tài liệu RAG mới')
      resetForm()
    },
    onError: (err) => showError(err),
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => deleteKnowledgeDoc(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['ai-knowledge'] })
      queryClient.invalidateQueries({ queryKey: ['ai-status'] })
      toast.success('Đã xóa tài liệu')
    },
    onError: (err) => showError(err),
  })

  const reindexMutation = useMutation({
    mutationFn: () => reindexKnowledgeDocs(),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['ai-knowledge'] })
      toast.success(`Đã tạo embedding cho ${res.embeddedCount} tài liệu`)
    },
    onError: (err) => showError(err),
  })

  return (
    <div className="mx-auto max-w-5xl space-y-6 p-4 sm:p-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Kho tri thức AI (RAG)</h1>
          <p className="text-sm text-slate-500 mt-1">
            Quản lý tài liệu hỏi đáp website cho trợ lý AI Ollama local.
          </p>
        </div>
        <div className="flex items-center gap-2">
          {statusQuery.data && (
            <span
              className={`rounded-full px-3 py-1 text-xs font-medium ${
                statusQuery.data.ollamaReachable
                  ? 'bg-emerald-100 text-emerald-800'
                  : 'bg-amber-100 text-amber-800'
              }`}
            >
              Ollama: {statusQuery.data.ollamaReachable ? 'Đang chạy' : 'Chưa kết nối'} (
              {statusQuery.data.chatModel})
            </span>
          )}
          <Button
            type="button"
            variant="outline"
            onClick={() => reindexMutation.mutate()}
            disabled={reindexMutation.isPending}
          >
            {reindexMutation.isPending ? 'Đang tạo embedding…' : 'Tạo lại embedding'}
          </Button>
        </div>
      </div>

      <Card className="p-5">
        <form
          onSubmit={(e) => {
            e.preventDefault()
            if (!title.trim() || !content.trim()) return
            saveMutation.mutate()
          }}
          className="space-y-4"
        >
          <h2 className="text-sm font-semibold text-slate-800">
            {editing ? 'Sửa tài liệu tri thức' : 'Thêm tài liệu tri thức mới'}
          </h2>
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="sm:col-span-2">
              <label className="block text-xs font-semibold text-slate-700 mb-1">Tiêu đề</label>
              <Input
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="Ví dụ: Quy định bảo lưu gói học"
                required
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-slate-700 mb-1">Danh mục</label>
              <select
                value={category}
                onChange={(e) => setCategory(e.target.value as KnowledgeCategory)}
                className="w-full px-3 py-2 text-sm border rounded-lg bg-white"
              >
                {CATEGORIES.map((c) => (
                  <option key={c.value} value={c.value}>
                    {c.label}
                  </option>
                ))}
              </select>
            </div>
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Nội dung</label>
            <textarea
              value={content}
              onChange={(e) => setContent(e.target.value)}
              rows={3}
              required
              placeholder="Nội dung chi tiết để AI trích xuất trả lời học viên…"
              className="w-full rounded-lg border px-3 py-2 text-sm focus:outline-hidden focus:ring-2 focus:ring-indigo-500"
            />
          </div>
          <div className="flex items-center justify-between">
            <label className="flex items-center gap-2 text-xs text-slate-700">
              <input
                type="checkbox"
                checked={active}
                onChange={(e) => setActive(e.target.checked)}
              />
              Đang bật cho RAG tìm kiếm
            </label>
            <div className="flex gap-2">
              {editing && (
                <Button type="button" variant="outline" onClick={resetForm}>
                  Hủy sửa
                </Button>
              )}
              <Button type="submit" disabled={saveMutation.isPending}>
                {saveMutation.isPending ? 'Đang lưu…' : editing ? 'Cập nhật' : 'Thêm tài liệu'}
              </Button>
            </div>
          </div>
        </form>
      </Card>

      <div className="space-y-3">
        {(docsQuery.data ?? []).map((doc) => (
          <Card
            key={doc.id}
            className="p-4 flex flex-col sm:flex-row sm:items-start justify-between gap-3"
          >
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <h3 className="font-semibold text-slate-900">{doc.title}</h3>
                <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[11px] text-slate-700">
                  {doc.category}
                </span>
                <span
                  className={`rounded-full px-2 py-0.5 text-[11px] ${
                    doc.hasEmbedding
                      ? 'bg-emerald-100 text-emerald-800'
                      : 'bg-slate-100 text-slate-500'
                  }`}
                >
                  {doc.hasEmbedding ? 'Có vector' : 'Tìm từ khóa'}
                </span>
                {!doc.active && (
                  <span className="rounded-full bg-red-100 px-2 py-0.5 text-[11px] text-red-700">
                    Đã tắt
                  </span>
                )}
              </div>
              <p className="text-sm text-slate-600">{doc.content}</p>
            </div>
            <div className="flex shrink-0 gap-2">
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => {
                  setEditing(doc)
                  setTitle(doc.title)
                  setCategory(doc.category)
                  setContent(doc.content)
                  setActive(doc.active)
                }}
              >
                Sửa
              </Button>
              <Button
                type="button"
                size="sm"
                variant="ghost"
                className="text-red-600 hover:bg-red-50"
                onClick={() => deleteMutation.mutate(doc.id)}
              >
                Xóa
              </Button>
            </div>
          </Card>
        ))}
      </div>
    </div>
  )
}
