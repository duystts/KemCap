import { api } from './client'

export type KnowledgeCategory =
  'GENERAL' | 'BOOKING' | 'BILLING' | 'PLACEMENT' | 'LEARNING' | 'POLICY'

export interface AiStatus {
  provider: string
  chatModel: string
  embedModel: string
  ollamaReachable: boolean
  knowledgeDocCount: number
}

export interface RagSource {
  id: string
  title: string
  category: KnowledgeCategory
  score: number
}

export interface AiChatResponse {
  answer: string
  sources: RagSource[]
  model: string
  fallbackUsed: boolean
}

export interface VocabExample {
  en: string
  vi: string
}

export interface VocabQuiz {
  question: string
  options: string[]
  correctIndex: number
}

export interface VocabCard {
  word: string
  cefrLevel: string
  partOfSpeech: string
  ipa: string
  meaningVi: string
  definitionEn: string
  examples: VocabExample[]
  collocations: string[]
  studyTip: string
  miniQuiz: VocabQuiz | null
  model: string
  fallbackUsed: boolean
}

export interface PlanMilestone {
  title: string
  duration: string
  focusSkills: string[]
  activities: string[]
  vocabFocus: string[]
}

export interface RecommendedDiscountTier {
  months: number
  sessions: number
  validityDays: number
  listPriceVnd: number
  discountPercent: number
  finalPriceVnd: number
}

export interface RecommendedPackage {
  packageId: string
  courseName: string
  packageName: string
  sessions: number
  sessionMinutes: number
  validityDays: number
  priceVnd: number
  recommendedMonths: number
  recommendedSessions: number
  recommendedValidityDays: number
  listPriceVnd: number
  discountPercent: number
  finalPriceVnd: number
  matchScore: number
  fitBadge: string
  reason: string
  discountTiers: RecommendedDiscountTier[]
}

export interface AiLearningPlan {
  attemptId: string
  currentCefr: string
  targetCefr: string
  goalType: string | null
  targetLabel: string | null
  preliminary: boolean
  weeklyHours: number
  summary: string
  milestones: PlanMilestone[]
  studyTips: string[]
  recommendedPackages: RecommendedPackage[]
  model: string
  fallbackUsed: boolean
}

export interface KnowledgeDoc {
  id: string
  title: string
  category: KnowledgeCategory
  content: string
  active: boolean
  hasEmbedding: boolean
}

export function fetchAiStatus(): Promise<AiStatus> {
  return api<AiStatus>('/ai/status')
}

export function askAiChat(question: string): Promise<AiChatResponse> {
  return api<AiChatResponse>('/ai/chat', {
    method: 'POST',
    body: { question },
  })
}

export function explainVocab(data: {
  word: string
  contextSentence?: string
  targetCefr?: string
}): Promise<VocabCard> {
  return api<VocabCard>('/ai/vocab/explain', {
    method: 'POST',
    body: data,
  })
}

export function generateAiLearningPlan(data?: {
  studentId?: string
  attemptId?: string
  weeklyHours?: number
  goalNote?: string
  targetCefr?: string
  goalType?: string
}): Promise<AiLearningPlan> {
  return api<AiLearningPlan>('/ai/learning-plan', {
    method: 'POST',
    body: data ?? {},
  })
}

export function fetchKnowledgeDocs(): Promise<KnowledgeDoc[]> {
  return api<KnowledgeDoc[]>('/ai/knowledge')
}

export function createKnowledgeDoc(data: {
  title: string
  category: KnowledgeCategory
  content: string
  active?: boolean
}): Promise<KnowledgeDoc> {
  return api<KnowledgeDoc>('/ai/knowledge', {
    method: 'POST',
    body: data,
  })
}

export function updateKnowledgeDoc(
  id: string,
  data: {
    title: string
    category: KnowledgeCategory
    content: string
    active?: boolean
  },
): Promise<KnowledgeDoc> {
  return api<KnowledgeDoc>(`/ai/knowledge/${id}`, {
    method: 'PUT',
    body: data,
  })
}

export function deleteKnowledgeDoc(id: string): Promise<void> {
  return api<void>(`/ai/knowledge/${id}`, { method: 'DELETE' })
}

export function reindexKnowledgeDocs(): Promise<{ embeddedCount: number }> {
  return api<{ embeddedCount: number }>('/ai/knowledge/reindex', { method: 'POST' })
}
