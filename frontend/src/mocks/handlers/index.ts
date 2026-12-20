import { aiHandlers } from './ai'
import { authHandlers } from './auth'
import { authSignupHandlers } from './auth-signup'
import { notificationHandlers } from './notifications'
import { schedulingHandlers } from './scheduling'
import { usersHandlers } from './users'
import { catalogHandlers } from './catalog'
import { learningHandlers } from './learning'
import { prospectHandlers } from './prospect'
import { testsAssignmentHandlers } from './tests-assignment'
import { testsAuthoringHandlers } from './tests-authoring'
import { testsTakingHandlers } from './tests-taking'

export const handlers = [
  // 002 U2 đứng trước auth của 001: login trả 403 cho email mẫu, email khác đi tiếp xuống dưới
  ...authSignupHandlers,
  ...authHandlers,
  ...notificationHandlers,
  ...schedulingHandlers,
  ...usersHandlers,
  ...catalogHandlers,
  ...learningHandlers,
  // 002 — mỗi unit chỉ sửa tệp của mình
  ...testsAuthoringHandlers,
  ...testsTakingHandlers,
  ...prospectHandlers,
  ...testsAssignmentHandlers,
  ...aiHandlers,
]
