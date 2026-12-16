/** Money as the API sends it: an exact decimal string plus an ISO currency code. */
export interface MoneyValue {
  amount: string
  currency: string
}

/** Indian digit grouping for every currency (ADR 0004): ₹1,20,000. Paise appear only when non-zero. */
export function formatMoney({ amount, currency }: MoneyValue): string {
  const value = Number(amount)
  const whole = Number.isInteger(value)
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency,
    minimumFractionDigits: whole ? 0 : 2,
    maximumFractionDigits: 2,
  }).format(value)
}

const calendarDate = new Intl.DateTimeFormat('en-IN', {
  day: '2-digit',
  month: 'short',
  year: 'numeric',
  timeZone: 'UTC',
})

/** A calendar date such as 2026-12-02, shown as 02 Dec 2026. Read as UTC so the day never shifts. */
export function formatDate(isoDate: string): string {
  return calendarDate.format(new Date(`${isoDate}T00:00:00Z`))
}

const moment = new Intl.DateTimeFormat('en-IN', {
  day: '2-digit',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

/** A point in time such as 2026-12-09T09:00:00Z, shown in the viewer's time zone. */
export function formatDateTime(isoInstant: string): string {
  return moment.format(new Date(isoInstant))
}

/** A file size for people: 820 B, 34 KB, 2.4 MB. */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}
