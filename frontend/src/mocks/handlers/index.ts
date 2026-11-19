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
  ...authHandlers,
  ...notificationHandlers,
  ...schedulingHandlers,
  ...usersHandlers,
  ...catalogHandlers,
  ...learningHandlers,
  // 002 — mỗi unit chỉ sửa tệp của mình
  ...authSignupHandlers,
  ...testsAuthoringHandlers,
  ...testsTakingHandlers,
  ...prospectHandlers,
  ...testsAssignmentHandlers,
]
