import { http, HttpResponse } from 'msw'
import type {
  AiChatResponse,
  AiLearningPlan,
  AiStatus,
  KnowledgeCategory,
  KnowledgeDoc,
  VocabCard,
} from '@/lib/api/ai'

const mockDocs: KnowledgeDoc[] = [
  {
    id: 'doc-1',
    title: 'Chính sách hủy và đổi buổi học',
    category: 'POLICY',
    content: 'Học viên có thể hủy hoặc đổi lịch trước 12 giờ để được hoàn lại 1 buổi vào gói học.',
    active: true,
    hasEmbedding: true,
  },
  {
    id: 'doc-2',
    title: 'Gói học và ưu đãi nhiều tháng',
    category: 'BILLING',
    content:
      'Gói có cấu hình chiết khấu nhiều tháng sẽ tự nhân số buổi, hạn dùng và giảm theo % tương ứng.',
    active: true,
    hasEmbedding: true,
  },
]

export const aiHandlers = [
  http.get('*/api/v1/ai/status', () =>
    HttpResponse.json<AiStatus>({
      provider: 'ollama',
      chatModel: 'qwen2.5:3b',
      embedModel: 'granite-embedding:278m',
      ollamaReachable: true,
      knowledgeDocCount: mockDocs.filter((d) => d.active).length,
    }),
  ),

  http.post('*/api/v1/ai/chat', async ({ request }) => {
    const { question } = (await request.json()) as { question?: string }
    const q = (question ?? '').toLowerCase()
    const matched =
      mockDocs.find((d) => q.includes('hủy') && d.category === 'POLICY') ?? mockDocs[0]
    return HttpResponse.json<AiChatResponse>({
      answer: `${matched.title}: ${matched.content}`,
      sources: [
        {
          id: matched.id,
          title: matched.title,
          category: matched.category,
          score: 0.91,
        },
      ],
      model: 'qwen2.5:3b',
      fallbackUsed: false,
    })
  }),

  http.post('*/api/v1/ai/vocab/explain', async ({ request }) => {
    const { word } = (await request.json()) as { word?: string }
    const clean = word?.trim() || 'resilient'
    return HttpResponse.json<VocabCard>({
      word: clean,
      cefrLevel: 'B2',
      partOfSpeech: 'adjective',
      ipa: '/rɪˈzɪl.jənt/',
      meaningVi: 'kiên cường, nhanh chóng phục hồi sau khó khăn',
      definitionEn: 'able to recover quickly after difficult situations',
      examples: [
        {
          en: `Learners who stay ${clean} improve faster.`,
          vi: 'Người học kiên trì sẽ tiến bộ nhanh hơn.',
        },
      ],
      collocations: ['resilient mindset', 'economically resilient'],
      studyTip: 'Liên tưởng đến việc bật dậy nhanh sau thử thách.',
      miniQuiz: {
        question: `Từ "${clean}" gần nghĩa nhất với ý nào?`,
        options: ['Dễ bỏ cuộc', 'Kiên cường, mau hồi phục', 'Chậm chạp', 'Lười biếng'],
        correctIndex: 1,
      },
      model: 'qwen2.5:3b',
      fallbackUsed: false,
    })
  }),

  http.post('*/api/v1/ai/learning-plan', async ({ request }) => {
    const body = (await request.json().catch(() => ({}))) as {
      attemptId?: string
      weeklyHours?: number
      goalNote?: string
      targetCefr?: string
      goalType?: string
    }
    const hours = body.weeklyHours ?? 4
    const targetCefr = body.targetCefr || 'B1'
    const goalType = body.goalType || 'COMMUNICATION'
    return HttpResponse.json<AiLearningPlan>({
      attemptId: body.attemptId || 'attempt-demo-1',
      currentCefr: 'A2',
      targetCefr,
      goalType,
      targetLabel: body.goalNote || null,
      preliminary: false,
      weeklyHours: hours,
      summary: `Kế hoạch ${hours} giờ/tuần giúp bạn từ A2 lên ${targetCefr} trong 8 tuần${body.goalNote ? ` (${body.goalNote})` : ''}.`,
      milestones: [
        {
          title: 'Chặng 1: Vá lỗ hổng ngữ pháp cơ bản',
          duration: 'Tuần 1-2',
          focusSkills: ['Ngữ pháp & Từ vựng'],
          activities: ['Ôn lại thì hiện tại hoàn thành và giới từ'],
          vocabFocus: ['schedule', 'resilient'],
        },
        {
          title: 'Chặng 2: Luyện phản xạ Nghe - Nói 1-1',
          duration: 'Tuần 3-6',
          focusSkills: ['Nghe', 'Nói'],
          activities: ['Thực hành hội thoại 1 kèm 1 theo chủ đề công việc'],
          vocabFocus: ['collaborate', 'deadline'],
        },
      ],
      studyTips: ['Học đều 30 phút mỗi ngày thay vì dồn cuối tuần.'],
      recommendedPackages: [
        {
          packageId: 'pkg-ielts-24',
          courseName: 'IELTS',
          packageName: 'IELTS 24 buổi × 60 phút, 90 ngày',
          sessions: 24,
          sessionMinutes: 60,
          validityDays: 90,
          priceVnd: 7_200_000,
          recommendedMonths: 3,
          recommendedSessions: 72,
          recommendedValidityDays: 270,
          listPriceVnd: 21_600_000,
          discountPercent: 10,
          finalPriceVnd: 19_440_000,
          matchScore: 94,
          fitBadge: goalType === 'IELTS' ? 'Khớp mục tiêu IELTS' : 'Đề xuất hàng đầu',
          reason: `Đề xuất đăng ký 3 tháng (72 buổi × 60 phút, hạn 270 ngày) — giảm 10% cho lộ trình từ A2 lên ${targetCefr}.`,
          discountTiers: [
            {
              months: 3,
              sessions: 72,
              validityDays: 270,
              listPriceVnd: 21_600_000,
              discountPercent: 10,
              finalPriceVnd: 19_440_000,
            },
          ],
        },
        {
          packageId: 'pkg-talk-12',
          courseName: 'Giao tiếp',
          packageName: 'Giao tiếp 12 buổi × 45 phút, 90 ngày',
          sessions: 12,
          sessionMinutes: 45,
          validityDays: 90,
          priceVnd: 3_000_000,
          recommendedMonths: 1,
          recommendedSessions: 12,
          recommendedValidityDays: 90,
          listPriceVnd: 3_000_000,
          discountPercent: 0,
          finalPriceVnd: 3_000_000,
          matchScore: 86,
          fitBadge: goalType === 'COMMUNICATION' ? 'Khớp mục tiêu Giao tiếp' : 'Phù hợp để bắt đầu',
          reason: `Gói chuẩn 12 buổi × 45 phút cho lộ trình từ A2 lên ${targetCefr}.`,
          discountTiers: [],
        },
      ],
      model: 'qwen2.5:3b',
      fallbackUsed: false,
    })
  }),

  http.get('*/api/v1/ai/knowledge', () => HttpResponse.json(mockDocs)),

  http.post('*/api/v1/ai/knowledge', async ({ request }) => {
    const body = (await request.json()) as {
      title: string
      category: KnowledgeCategory
      content: string
      active?: boolean
    }
    const created: KnowledgeDoc = {
      id: `doc-${Date.now()}`,
      title: body.title,
      category: body.category,
      content: body.content,
      active: body.active ?? true,
      hasEmbedding: true,
    }
    mockDocs.push(created)
    return HttpResponse.json(created, { status: 201 })
  }),

  http.put('*/api/v1/ai/knowledge/:id', async ({ params, request }) => {
    const body = (await request.json()) as {
      title: string
      category: KnowledgeCategory
      content: string
      active?: boolean
    }
    const doc = mockDocs.find((d) => d.id === params.id)
    if (!doc) return new HttpResponse(null, { status: 404 })
    doc.title = body.title
    doc.category = body.category
    doc.content = body.content
    if (body.active !== undefined) doc.active = body.active
    return HttpResponse.json(doc)
  }),

  http.delete('*/api/v1/ai/knowledge/:id', ({ params }) => {
    const idx = mockDocs.findIndex((d) => d.id === params.id)
    if (idx >= 0) mockDocs.splice(idx, 1)
    return new HttpResponse(null, { status: 204 })
  }),

  http.post('*/api/v1/ai/knowledge/reindex', () =>
    HttpResponse.json({ embeddedCount: mockDocs.length }),
  ),
]
