import { describe, expect, it } from 'vitest'
import { initials, istToIso, rupees } from '@/lib/format'

describe('format helpers', () => {
  it('treats typed times as IST', () => {
    expect(istToIso('2026-12-20', '18:10')).toBe('2026-12-20T12:40:00.000Z')
  })
  it('formats rupees with Indian grouping', () => {
    expect(rupees(110000)).toBe('₹1,10,000')
  })
  it('builds initials', () => {
    expect(initials('Diya  Krishnan')).toBe('DK')
    expect(initials('Meera')).toBe('M')
  })
})
