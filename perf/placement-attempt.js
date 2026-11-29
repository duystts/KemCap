// T207: kiểm NFR-PERF-01, 02, 04 của 002 trên bài test đầu vào 60 câu (perf/seed-placement.sql).
// - taking: 50 người dùng ảo (vào dần trong RAMP, mặc định 30 giây), mỗi người một học viên: bắt đầu
//   lượt, xem đề, lưu câu trả lời 1 lần/giây trong 5 phút (xoay vòng 60 câu, cứ 60 lần lưu thì xem lại đề
//   như khi tải lại trang)
// - submitting: 20 người dùng ảo, mỗi lượt một học viên mới: bắt đầu, xem đề, trả lời đủ 60 câu, nộp
// Cách chạy xem perf/README.md.
import http from 'k6/http'
import { check, sleep } from 'k6'
import exec from 'k6/execution'
import { textSummary } from 'https://jslib.k6.io/k6-summary/0.0.2/index.js'
import { Counter } from 'k6/metrics'

const API = (__ENV.BASE_URL || 'http://localhost:8080') + '/api/v1'
const PASSWORD = 'Perf@1234'
const TAKERS = Number(__ENV.TAKERS || 50)
const SUBMITTERS = Number(__ENV.SUBMITTERS || 20)
const SUBMITS_PER_VU = Number(__ENV.SUBMITS_PER_VU || 5)
const DURATION = __ENV.DURATION || '5m'
const RAMP = __ENV.RAMP || '30s'
const SUMMARY = __ENV.SUMMARY || '/perf/results/placement-summary.json'
const STUDENTS = 300

const unexpected = new Counter('unexpected_status')
const serverErrors = new Counter('server_errors_5xx')

export const options = {
  setupTimeout: '5m',
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max', 'count'],
  scenarios: {
    taking: {
      executor: 'ramping-vus',
      exec: 'taking',
      startVUs: 0,
      stages: [
        { duration: RAMP, target: TAKERS },
        { duration: DURATION, target: TAKERS },
      ],
      gracefulRampDown: '5s',
    },
    submitting: {
      executor: 'per-vu-iterations',
      exec: 'submitting',
      startTime: '30s',
      vus: SUBMITTERS,
      iterations: SUBMITS_PER_VU,
      maxDuration: DURATION,
    },
  },
  thresholds: {
    'http_req_duration{name:submit}': ['p(95)<500', 'p(99)<1000'],
    'http_req_duration{name:save}': ['p(95)<200'],
    'http_req_duration{name:view}': ['p(95)<500'],
    'http_req_duration{name:start}': ['p(95)<500'],
    server_errors_5xx: ['count==0'],
    unexpected_status: ['count==0'],
  },
}

function login(email) {
  const res = http.post(`${API}/auth/login`, JSON.stringify({ email, password: PASSWORD }), {
    headers: { 'Content-Type': 'application/json' },
    tags: { name: 'login' },
  })
  if (res.status !== 200) throw new Error(`Đăng nhập ${email} trả ${res.status}: ${res.body}`)
  return res.json('accessToken')
}

function auth(token, name) {
  return {
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    tags: { name },
  }
}

function expectStatus(res, name, ...allowed) {
  if (res.status >= 500) serverErrors.add(1, { name })
  if (!check(res, { [`${name} đúng mã`]: (r) => allowed.includes(r.status) })) {
    unexpected.add(1, { name, status: String(res.status) })
    console.error(`${name} ${res.request.method} ${res.url} trả ${res.status}: ${String(res.body).slice(0, 200)}`)
  }
  return res
}

/** Câu trả lời cho câu thứ i: trắc nghiệm chọn lựa chọn đầu (hoặc hai lựa chọn), tự luận gửi văn bản. */
function answerBody(q, i) {
  if (q.type === 'ESSAY') {
    return JSON.stringify({ textAnswer: `My family has four people. Draft number ${i}.` })
  }
  const ids = q.options.map((o) => o.id)
  const selected = q.type === 'MULTI_CHOICE' ? [ids[i % ids.length], ids[(i + 2) % ids.length]] : [ids[i % ids.length]]
  return JSON.stringify({ selectedOptionIds: selected })
}

function questionsOf(attempt) {
  const out = []
  for (const g of attempt.paper.groups) for (const q of g.questions) out.push(q)
  return out
}

/** Bắt đầu (201) hoặc lấy lại lượt đang mở (200), rồi xem đề như khi mở trang làm bài. */
function open(token) {
  const started = expectStatus(http.post(`${API}/placement/attempts`, null, auth(token, 'start')), 'start', 200, 201)
  if (started.status !== 200 && started.status !== 201) return null
  const id = started.json('id')
  const view = expectStatus(http.get(`${API}/attempts/${id}`, auth(token, 'view')), 'view', 200)
  if (view.status !== 200) return null
  return { id, questions: questionsOf(view.json()) }
}

/**
 * Token lấy trong setup (bcrypt không tính vào ngưỡng). k6 đánh số VU chung cho mọi kịch bản, nên
 * taking dùng học viên theo số VU (1…TAKERS+SUBMITTERS), submitting dùng học viên sau đó theo số lượt.
 */
const PER_VU = TAKERS + SUBMITTERS
export function setup() {
  const need = PER_VU + SUBMITTERS * SUBMITS_PER_VU
  if (need > STUDENTS) throw new Error(`Cần ${need} học viên, seed chỉ có ${STUDENTS}`)
  const tokens = []
  for (let i = 1; i <= need; i++) tokens.push(login(`perf-p${i}@test.local`))
  return { tokens }
}

const state = {}

export function taking(data) {
  if (!state.attempt) {
    state.token = data.tokens[exec.vu.idInTest - 1]
    state.attempt = open(state.token)
    state.saves = 0
    if (!state.attempt) {
      sleep(1)
      return
    }
  }
  const { id, questions } = state.attempt
  const q = questions[state.saves % questions.length]
  expectStatus(
    http.put(`${API}/attempts/${id}/answers/${q.id}`, answerBody(q, state.saves), auth(state.token, 'save')),
    'save',
    204,
    200,
  )
  state.saves++
  if (state.saves % questions.length === 0) {
    expectStatus(http.get(`${API}/attempts/${id}`, auth(state.token, 'view')), 'view', 200)
  }
  sleep(1)
}

export function submitting(data) {
  // mỗi lượt một học viên chưa làm test (test đầu vào chỉ làm lại sau 30 ngày)
  const token = data.tokens[PER_VU + exec.scenario.iterationInTest]
  const attempt = open(token)
  if (!attempt) return
  attempt.questions.forEach((q, i) => {
    expectStatus(
      http.put(`${API}/attempts/${attempt.id}/answers/${q.id}`, answerBody(q, i), auth(token, 'save')),
      'save',
      204,
      200,
    )
    sleep(0.1)
  })
  expectStatus(http.post(`${API}/attempts/${attempt.id}/submit`, null, auth(token, 'submit')), 'submit', 200)
  sleep(1)
}

/** Bỏ setup_data (chứa token) khỏi tệp kết quả để không đưa JWT vào Git. */
export function handleSummary(data) {
  delete data.setup_data
  return {
    stdout: textSummary(data, { indent: ' ', enableColors: false }),
    [SUMMARY]: JSON.stringify(data, null, 2),
  }
}
