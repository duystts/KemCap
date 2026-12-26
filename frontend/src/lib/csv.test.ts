import { describe, expect, it } from 'vitest'
import { toCsv } from './csv'

describe('csv', () => {
  it('xuất tiếng Việt, escape dấu phẩy, ngoặc kép và xuống dòng', () => {
    const csv = toCsv([
      ['Họ tên', 'Ghi chú', 'Số tiền'],
      ['Nguyễn Văn An', 'Chuyển khoản, đợt "1"\nGhi chú', 5000000],
      ['Bình Lê', null, undefined],
    ])
    expect(csv).toBe(
      [
        'Họ tên,Ghi chú,Số tiền',
        'Nguyễn Văn An,"Chuyển khoản, đợt ""1""\nGhi chú",5000000',
        'Bình Lê,,',
      ].join('\r\n'),
    )
  })

  it('chặn công thức CSV đối với chuỗi nhưng giữ nguyên số âm', () => {
    const csv = toCsv([['=SUM(A1:A2)', '+123', '-45', '@cmd', -100000]])
    expect(csv).toBe("'=SUM(A1:A2),'+123,'-45,'@cmd,-100000")
  })
})
