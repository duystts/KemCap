import { useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Send, Sparkles, X } from 'lucide-react'
import { askAiChat, type RagSource } from '@/lib/api/ai'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

interface ChatMessage {
  role: 'user' | 'assistant'
  text: string
  sources?: RagSource[]
  fallbackUsed?: boolean
}

const SUGGESTIONS = [
  'Chính sách hủy buổi học như thế nào?',
  'Cách đặt lịch học 1 kèm 1?',
  'Đăng ký nhiều tháng có ưu đãi gì?',
  'Bài test đầu vào đánh giá những gì?',
]

export function AiChatWidget() {
  const [open, setOpen] = useState(false)
  const [input, setInput] = useState('')
  const [messages, setMessages] = useState<ChatMessage[]>([
    {
      role: 'assistant',
      text: 'Xin chào! Mình là trợ lý AI của English 1-1. Bạn muốn hỏi gì về cách đặt lịch, gói học, thanh toán hay test đầu vào?',
    },
  ])

  const chatMutation = useMutation({
    mutationFn: (question: string) => askAiChat(question),
    onSuccess: (res) => {
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          text: res.answer,
          sources: res.sources,
          fallbackUsed: res.fallbackUsed,
        },
      ])
    },
    onError: () => {
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          text: 'Hiện chưa kết nối được trợ lý AI. Bạn vui lòng thử lại sau nhé.',
          fallbackUsed: true,
        },
      ])
    },
  })

  const sendQuestion = (raw: string) => {
    const q = raw.trim()
    if (!q || chatMutation.isPending) return
    setMessages((prev) => [...prev, { role: 'user', text: q }])
    setInput('')
    chatMutation.mutate(q)
  }

  return (
    <div className="fixed bottom-4 right-4 z-40 print:hidden">
      {open ? (
        <section
          aria-label="Trợ lý AI hỏi đáp website"
          className="flex h-[460px] w-[340px] sm:w-[380px] flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl"
        >
          <div className="flex items-center justify-between border-b bg-indigo-600 px-4 py-3 text-white">
            <div className="flex items-center gap-2">
              <Sparkles className="h-4 w-4" />
              <div>
                <p className="text-sm font-semibold">Trợ lý AI English 1-1</p>
                <p className="text-[11px] text-indigo-100">Hỏi đáp nhanh theo tài liệu website</p>
              </div>
            </div>
            <button
              type="button"
              onClick={() => setOpen(false)}
              aria-label="Đóng trợ lý AI"
              className="rounded-lg p-1 text-indigo-100 hover:bg-indigo-500 hover:text-white"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="flex-1 space-y-3 overflow-y-auto p-3 text-sm bg-slate-50">
            {messages.map((m, idx) => (
              <div
                key={idx}
                className={`flex flex-col ${m.role === 'user' ? 'items-end' : 'items-start'}`}
              >
                <div
                  className={`max-w-[85%] rounded-2xl px-3.5 py-2 whitespace-pre-line ${
                    m.role === 'user'
                      ? 'bg-indigo-600 text-white'
                      : 'border border-slate-200 bg-white text-slate-800'
                  }`}
                >
                  {m.text}
                </div>
                {m.sources && m.sources.length > 0 && (
                  <div className="mt-1 flex flex-wrap gap-1 max-w-[85%]">
                    {m.sources.map((s) => (
                      <span
                        key={s.id}
                        className="rounded-full bg-indigo-50 px-2 py-0.5 text-[10px] font-medium text-indigo-700"
                      >
                        Nguồn: {s.title}
                      </span>
                    ))}
                  </div>
                )}
              </div>
            ))}
            {chatMutation.isPending && (
              <p className="text-xs text-slate-500">Đang tìm tài liệu và trả lời…</p>
            )}
          </div>

          <div className="border-t bg-white px-3 pt-2 pb-1">
            <div className="flex gap-1.5 overflow-x-auto pb-2">
              {SUGGESTIONS.map((s) => (
                <button
                  key={s}
                  type="button"
                  onClick={() => sendQuestion(s)}
                  disabled={chatMutation.isPending}
                  className="shrink-0 rounded-full border border-slate-200 bg-slate-50 px-2.5 py-1 text-[11px] text-slate-700 hover:bg-indigo-50 hover:text-indigo-700"
                >
                  {s}
                </button>
              ))}
            </div>
            <form
              onSubmit={(e) => {
                e.preventDefault()
                sendQuestion(input)
              }}
              className="flex items-center gap-2 pb-2"
            >
              <Input
                value={input}
                onChange={(e) => setInput(e.target.value)}
                placeholder="Hỏi về lịch học, gói học, test…"
                className="h-9 text-xs"
              />
              <Button
                type="submit"
                size="sm"
                disabled={chatMutation.isPending || !input.trim()}
                aria-label="Gửi câu hỏi"
                className="h-9 px-3"
              >
                <Send className="h-3.5 w-3.5" />
              </Button>
            </form>
          </div>
        </section>
      ) : (
        <Button
          type="button"
          onClick={() => setOpen(true)}
          aria-label="Mở trợ lý AI"
          className="h-11 rounded-full px-4 shadow-lg flex items-center gap-2"
        >
          <Sparkles className="h-4 w-4" />
          <span>Trợ lý AI</span>
        </Button>
      )}
    </div>
  )
}
