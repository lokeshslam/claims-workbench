import { describe, expect, it } from 'vitest'
import { formatDate, formatFileSize, formatMoney } from './format'

describe('formatFileSize', () => {
  it('uses the largest unit that keeps the number readable', () => {
    expect(formatFileSize(820)).toBe('820 B')
    expect(formatFileSize(34_816)).toBe('34 KB')
    expect(formatFileSize(2_516_582)).toBe('2.4 MB')
  })
})

describe('formatMoney', () => {
  it('groups rupees the Indian way', () => {
    expect(formatMoney({ amount: '120000.00', currency: 'INR' })).toBe('₹1,20,000')
    expect(formatMoney({ amount: '12500000.00', currency: 'INR' })).toBe('₹1,25,00,000')
  })

  it('shows paise only when there are some', () => {
    expect(formatMoney({ amount: '57499.50', currency: 'INR' })).toBe('₹57,499.50')
  })

  it('keeps the currency code for other currencies', () => {
    expect(formatMoney({ amount: '4200.00', currency: 'SGD' }).replace(/\s/g, ' ')).toBe('SGD 4,200')
  })
})

describe('formatDate', () => {
  it('shows a calendar date as day, short month and year', () => {
    expect(formatDate('2026-12-02')).toBe('02 Dec 2026')
  })
})
