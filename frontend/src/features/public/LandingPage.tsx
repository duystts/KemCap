import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { BookOpen, Sparkles, Target } from 'lucide-react'
import { useAuth } from '@/app/AuthProvider'
import { HOME_BY_ROLE } from '@/app/RequireRole'
import { ThemeSelect } from '@/app/ThemeSelect'
import { Card } from '@/components/ui/card'
import { listPublicOfferings } from '@/lib/api/catalog'
import type { Offering } from '@/lib/api/types'

const formatVnd = (amount: number) => amount.toLocaleString('vi-VN') + ' đ'

function getOptionFor(o: Offering, months: number) {
  if (months > 1) {
    const tier = o.discountTiers?.find((t) => t.months === months)
    if (tier) {
      return {
        months: tier.months,
        sessions: tier.sessions,
        validityDays: tier.validityDays,
        listPriceVnd: tier.listPriceVnd,
        discountPercent: tier.discountPercent,
        finalPriceVnd: tier.finalPriceVnd,
      }
    }
  }
  return {
    months: 1,
    sessions: o.sessions,
    validityDays: o.validityDays,
    listPriceVnd: o.priceVnd,
    discountPercent: 0,
    finalPriceVnd: o.priceVnd,
  }
}

/** Trang giới thiệu công khai tại `/`: khóa học, gói mở bán, làm test thử & đăng ký. */
export default function LandingPage() {
  const { status, me } = useAuth()
  const [selectedMonths, setSelectedMonths] = useState<Record<string, number>>({})
  const { data, isLoading, isError } = useQuery({
    queryKey: ['public-offerings'],
    queryFn: listPublicOfferings,
    retry: false,
  })

  const isAuthenticated = status === 'authenticated' && !!me
  const primaryCtaTo = isAuthenticated
    ? me.role === 'STUDENT'
      ? '/student/placement'
      : HOME_BY_ROLE[me.role]
    : '/register'
  const primaryCtaLabel = isAuthenticated
    ? me.role === 'STUDENT'
      ? 'Làm test thử trình độ'
      : 'Vào bảng điều khiển'
    : 'Đăng ký & Làm test thử miễn phí'

  return (
    <div className="min-h-screen bg-background text-foreground flex flex-col">
      <header className="sticky top-0 z-20 border-b border-border bg-background/95 backdrop-blur-xs">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3 sm:px-6">
          <Link to="/" className="text-lg font-bold tracking-tight text-primary">
            English 1-1
          </Link>
          <nav className="hidden md:flex items-center gap-6 text-sm text-muted-foreground">
            <a href="#how-it-works" className="hover:text-foreground transition-colors">
              Lộ trình
            </a>
            <a href="#courses" className="hover:text-foreground transition-colors">
              Khóa học
            </a>
            <a href="#packages" className="hover:text-foreground transition-colors">
              Gói học
            </a>
          </nav>
          <div className="flex items-center gap-2">
            <ThemeSelect />
            {isAuthenticated ? (
              <Link
                to={HOME_BY_ROLE[me.role]}
                className="inline-flex h-9 items-center justify-center rounded-[var(--radius)] bg-primary px-4 text-sm font-medium text-primary-foreground hover:opacity-90"
              >
                Vào trang của tôi
              </Link>
            ) : (
              <>
                <Link
                  to="/login"
                  className="inline-flex h-9 items-center justify-center rounded-[var(--radius)] border border-input bg-white px-3 text-sm font-medium hover:bg-muted"
                >
                  Đăng nhập
                </Link>
                <Link
                  to="/register"
                  className="inline-flex h-9 items-center justify-center rounded-[var(--radius)] bg-primary px-3 text-sm font-medium text-primary-foreground hover:opacity-90"
                >
                  Đăng ký
                </Link>
              </>
            )}
          </div>
        </div>
      </header>

      <main className="flex-1">
        {/* Hero */}
        <section className="border-b border-border bg-gradient-to-br from-indigo-50/80 via-background to-background">
          <div className="mx-auto max-w-6xl px-4 py-16 sm:px-6 sm:py-24">
            <div className="max-w-3xl space-y-6">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-indigo-100 px-3 py-1 text-xs font-semibold text-indigo-800">
                <Sparkles className="h-3.5 w-3.5" aria-hidden="true" />
                Nền tảng tiếng Anh 1 kèm 1 cá nhân hóa
              </span>
              <h1 className="font-serif text-4xl font-bold tracking-tight text-slate-900 sm:text-5xl">
                Học tiếng Anh 1 kèm 1 theo đúng mục tiêu &amp; lịch rảnh của bạn
              </h1>
              <p className="text-base text-muted-foreground sm:text-lg leading-relaxed">
                Bắt đầu với bài test đầu vào chuẩn CEFR, nhận lộ trình cá nhân hóa và chủ động đặt
                lịch học với giáo viên phụ trách theo múi giờ của bạn.
              </p>
              <div className="flex flex-wrap items-center gap-3 pt-2">
                <Link
                  to={primaryCtaTo}
                  className="inline-flex h-11 items-center justify-center rounded-[var(--radius)] bg-primary px-6 text-sm font-semibold text-primary-foreground hover:opacity-90"
                >
                  {primaryCtaLabel}
                </Link>
                {!isAuthenticated && (
                  <Link
                    to="/login"
                    className="inline-flex h-11 items-center justify-center rounded-[var(--radius)] border border-input bg-white px-5 text-sm font-medium hover:bg-muted"
                  >
                    Đăng nhập
                  </Link>
                )}
                <a
                  href="#packages"
                  className="inline-flex h-11 items-center justify-center px-3 text-sm font-medium text-primary hover:underline"
                >
                  Xem gói học đang mở bán ↓
                </a>
              </div>
            </div>
          </div>
        </section>

        {/* How it works */}
        <section id="how-it-works" className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
          <div className="space-y-2 mb-8">
            <h2 className="font-serif text-2xl font-bold text-slate-900">
              Bắt đầu chỉ trong 3 bước
            </h2>
            <p className="text-sm text-muted-foreground">
              Từ đánh giá năng lực ban đầu đến các buổi học trực tuyến 1-1 hiệu quả.
            </p>
          </div>
          <div className="grid gap-4 md:grid-cols-3">
            <Card className="p-5 space-y-2">
              <Target className="h-5 w-5 text-indigo-600" aria-hidden="true" />
              <h3 className="font-semibold text-slate-900">1. Test đầu vào chuẩn CEFR</h3>
              <p className="text-sm text-muted-foreground">
                Xác định trình độ từng kỹ năng, chủ đề cần cải thiện và mục tiêu học tập rõ ràng.
              </p>
            </Card>
            <Card className="p-5 space-y-2">
              <Sparkles className="h-5 w-5 text-indigo-600" aria-hidden="true" />
              <h3 className="font-semibold text-slate-900">2. Lộ trình cá nhân hóa</h3>
              <p className="text-sm text-muted-foreground">
                Xây dựng chặng học bám sát đích đến (IELTS, TOEIC, Giao tiếp, Công sở) kèm gợi ý AI.
              </p>
            </Card>
            <Card className="p-5 space-y-2">
              <BookOpen className="h-5 w-5 text-indigo-600" aria-hidden="true" />
              <h3 className="font-semibold text-slate-900">3. Học 1-1 linh hoạt</h3>
              <p className="text-sm text-muted-foreground">
                Chủ động đặt lịch theo múi giờ cá nhân, nhận phiếu đánh giá và bài tập sau mỗi buổi.
              </p>
            </Card>
          </div>
        </section>

        {/* Courses */}
        <section id="courses" className="border-y border-border bg-muted/40">
          <div className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
            <div className="space-y-2 mb-8">
              <h2 className="font-serif text-2xl font-bold text-slate-900">Khóa học nổi bật</h2>
              <p className="text-sm text-muted-foreground">
                Chương trình thiết kế riêng theo năng lực từng học viên.
              </p>
            </div>
            {isLoading ? (
              <p className="text-sm text-muted-foreground">Đang tải danh sách khóa học…</p>
            ) : isError ? (
              <p className="text-sm text-muted-foreground">
                Hiện chưa tải được danh sách khóa học. Vui lòng thử lại sau.
              </p>
            ) : !data?.courses.length ? (
              <p className="text-sm text-muted-foreground">Chưa có khóa học nào được công bố.</p>
            ) : (
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {data.courses.map((course) => (
                  <Card key={course.id} className="p-5 space-y-2">
                    <h3 className="text-base font-semibold text-slate-900">{course.name}</h3>
                    <p className="text-sm text-muted-foreground">
                      {course.description || 'Chương trình học 1 kèm 1 cá nhân hóa cùng giáo viên.'}
                    </p>
                  </Card>
                ))}
              </div>
            )}
          </div>
        </section>

        {/* Public offerings */}
        <section id="packages" className="mx-auto max-w-6xl px-4 py-14 sm:px-6">
          <div className="space-y-2 mb-8">
            <h2 className="font-serif text-2xl font-bold text-slate-900">Gói học đang mở bán</h2>
            <p className="text-sm text-muted-foreground">
              Chọn kỳ hạn linh hoạt với ưu đãi khi đăng ký nhiều tháng.
            </p>
          </div>
          {isLoading ? (
            <p className="text-sm text-muted-foreground">Đang tải các gói học…</p>
          ) : isError ? (
            <p className="text-sm text-muted-foreground">
              Hiện chưa tải được danh sách gói mở bán. Vui lòng thử lại sau.
            </p>
          ) : !data?.offerings.length ? (
            <p className="text-sm text-muted-foreground">
              Hiện chưa có gói nào mở đăng ký công khai. Hãy đăng ký tài khoản để nhận tư vấn.
            </p>
          ) : (
            <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3" aria-label="Gói học mở bán">
              {data.offerings.map((o) => {
                const activeMonths = selectedMonths[o.packageId] ?? 1
                const option = getOptionFor(o, activeMonths)
                const hasTiers = (o.discountTiers?.length ?? 0) > 0
                const packageCtaTo =
                  isAuthenticated && me.role === 'STUDENT' ? '/student/offerings' : '/register'
                return (
                  <li key={o.packageId}>
                    <Card className="flex h-full flex-col gap-3 p-5">
                      <div className="space-y-1">
                        <p className="text-xs uppercase tracking-wide text-muted-foreground">
                          {o.courseName}
                        </p>
                        <h3 className="font-serif text-lg font-semibold text-slate-900">
                          {o.packageName}
                        </h3>
                      </div>

                      {hasTiers && (
                        <div className="flex flex-wrap gap-1.5">
                          <button
                            type="button"
                            onClick={() =>
                              setSelectedMonths((prev) => ({ ...prev, [o.packageId]: 1 }))
                            }
                            aria-pressed={activeMonths === 1}
                            className={`px-2.5 py-1 rounded-full text-xs font-medium border transition-colors ${
                              activeMonths === 1
                                ? 'border-primary bg-primary text-primary-foreground'
                                : 'border-border bg-background text-foreground hover:bg-muted'
                            }`}
                          >
                            1 tháng
                          </button>
                          {o.discountTiers!.map((tier) => (
                            <button
                              key={tier.months}
                              type="button"
                              onClick={() =>
                                setSelectedMonths((prev) => ({
                                  ...prev,
                                  [o.packageId]: tier.months,
                                }))
                              }
                              aria-pressed={activeMonths === tier.months}
                              className={`px-2.5 py-1 rounded-full text-xs font-medium border transition-colors ${
                                activeMonths === tier.months
                                  ? 'border-primary bg-primary text-primary-foreground'
                                  : 'border-border bg-background text-foreground hover:bg-muted'
                              }`}
                            >
                              {tier.months} tháng (-{tier.discountPercent}%)
                            </button>
                          ))}
                        </div>
                      )}

                      <dl className="grid grid-cols-2 gap-x-4 gap-y-1 text-sm">
                        <dt className="text-muted-foreground">Số buổi</dt>
                        <dd>{option.sessions} buổi</dd>
                        <dt className="text-muted-foreground">Mỗi buổi</dt>
                        <dd>{o.sessionMinutes} phút</dd>
                        <dt className="text-muted-foreground">Thời hạn</dt>
                        <dd>{option.validityDays} ngày</dd>
                        <dt className="text-muted-foreground">Học phí</dt>
                        <dd className="flex flex-wrap items-center gap-1.5">
                          {option.discountPercent > 0 && (
                            <>
                              <span className="text-xs line-through text-muted-foreground">
                                {formatVnd(option.listPriceVnd)}
                              </span>
                              <span className="rounded-full bg-emerald-100 px-1.5 py-0.5 text-[11px] font-semibold text-emerald-800">
                                -{option.discountPercent}%
                              </span>
                            </>
                          )}
                          <span className="font-semibold text-primary">
                            {formatVnd(option.finalPriceVnd)}
                          </span>
                        </dd>
                      </dl>

                      <div className="mt-auto pt-3">
                        <Link
                          to={packageCtaTo}
                          className="inline-flex h-10 w-full items-center justify-center rounded-[var(--radius)] bg-primary px-4 text-sm font-medium text-primary-foreground hover:opacity-90"
                        >
                          Đăng ký gói này
                        </Link>
                      </div>
                    </Card>
                  </li>
                )
              })}
            </ul>
          )}
        </section>
      </main>

      <footer className="border-t border-border bg-muted/30">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center justify-between gap-4 px-4 py-6 text-sm text-muted-foreground sm:px-6">
          <p>© {new Date().getFullYear()} English 1-1</p>
          <div className="flex items-center gap-5">
            <Link to="/policy" className="hover:text-foreground hover:underline">
              Chính sách &amp; Điều khoản
            </Link>
            <Link to="/login" className="hover:text-foreground hover:underline">
              Đăng nhập
            </Link>
            <Link to="/register" className="hover:text-foreground hover:underline">
              Đăng ký
            </Link>
          </div>
        </div>
      </footer>
    </div>
  )
}
