import { createContext, useContext } from 'react'
import type { TestTopic } from '@/lib/api/types'

// Danh mục chủ đề (FR-S29) cho trình soạn: mọi chủ đề kể cả đã ngừng dùng, để câu cũ vẫn hiện
// đúng tên; ô chọn chỉ cho thêm chủ đề đang dùng.

export const TopicsContext = createContext<TestTopic[]>([])

export function useTopics(): TestTopic[] {
  return useContext(TopicsContext)
}
