import { useState } from 'react'
import { Input } from '@/components/ui/input'
import { CEFR_BAND_LEVELS, cefrBandsProblem, DEFAULT_CEFR_BANDS } from './editorReducer'
import { useFieldIssue } from './editorIssues'
import { Button } from '@/components/ui/button'

/** Bảng ngưỡng CEFR: 5 cận dưới (%) của A2…C2, cảnh báo khi không tăng dần (S-US2.13). */
export function CefrBandsEditor({
  bands,
  onChange,
}: {
  bands: number[]
  onChange: (bands: number[]) => void
}) {
  // Giữ chữ đang gõ để ô trống tạm thời không bị ép về 0
  const [texts, setTexts] = useState(() => bands.map(String))
  const serverIssue = useFieldIssue('cefrBands')
  const values = texts.map((t) => (t.trim() === '' ? Number.NaN : Number(t)))
  const problem = cefrBandsProblem(values)

  const update = (index: number, text: string) => {
    const next = texts.slice()
    next[index] = text
    setTexts(next)
    const nextValues = next.map((t) => (t.trim() === '' ? Number.NaN : Number(t)))
    // Chỉ đưa vào bản nháp khi hợp lệ; đang gõ dở thì giữ bảng hợp lệ gần nhất
    if (!cefrBandsProblem(nextValues)) onChange(nextValues)
  }

  const ranges = ['A1', ...CEFR_BAND_LEVELS].map((level, i) => {
    const from = i === 0 ? 0 : values[i - 1]
    const to = i < 5 ? values[i] : null
    return {
      level,
      text: to === null ? `từ ${from}%` : i === 0 ? `dưới ${to}%` : `${from}–${to - 1}%`,
    }
  })

  return (
    <fieldset className="space-y-2" data-path="cefrBands">
      <legend className="text-sm font-medium">Ngưỡng quy đổi CEFR (% điểm của kỹ năng)</legend>
      <div className="flex flex-wrap items-end gap-3">
        {CEFR_BAND_LEVELS.map((level, i) => (
          <label key={level} className="flex flex-col gap-1 text-xs text-muted-foreground">
            {level} từ
            <Input
              type="number"
              min={1}
              max={100}
              step={1}
              className="h-9 w-20"
              value={texts[i] ?? ''}
              aria-label={`Ngưỡng ${level} (%)`}
              aria-invalid={problem ? true : undefined}
              onChange={(e) => update(i, e.target.value)}
            />
          </label>
        ))}
        <Button
          type="button"
          variant="ghost"
          size="sm"
          onClick={() => {
            setTexts(DEFAULT_CEFR_BANDS.map(String))
            onChange(DEFAULT_CEFR_BANDS)
          }}
        >
          Dùng mặc định
        </Button>
      </div>
      {problem || serverIssue ? (
        <p role="alert" className="text-sm text-destructive">
          {problem ?? serverIssue}
        </p>
      ) : (
        <p className="text-xs text-muted-foreground">
          {ranges.map((r) => `${r.level} ${r.text}`).join(' · ')}
        </p>
      )}
    </fieldset>
  )
}
