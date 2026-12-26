export type CsvCell = string | number | boolean | null | undefined

const FORMULA_PREFIX = /^[=+\-@\t\r]/

function escapeCell(value: CsvCell): string {
  if (value === null || value === undefined) return ''
  let text = String(value)
  // Chặn chèn công thức CSV khi mở bằng Excel/Google Sheets (chỉ áp dụng cho chuỗi)
  if (typeof value === 'string' && FORMULA_PREFIX.test(text)) {
    text = `'${text}`
  }
  if (/[",\r\n]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`
  }
  return text
}

/** Chuyển mảng dòng/cột sang chuỗi CSV chuẩn RFC 4180. */
export function toCsv(rows: CsvCell[][]): string {
  return rows.map((row) => row.map(escapeCell).join(',')).join('\r\n')
}

/** Tải tệp CSV kèm UTF-8 BOM để Excel hiển thị tiếng Việt đúng dấu. */
export function downloadCsv(filename: string, rows: CsvCell[][]): void {
  const blob = new Blob(['\uFEFF' + toCsv(rows)], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
