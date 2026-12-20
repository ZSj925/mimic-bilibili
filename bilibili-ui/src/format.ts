import dayjs from 'dayjs'

export function numberLabel(n: number) {
  if (n < 10000) return String(n)
  const scale = n >= 1e8 ? 1e8 : 1e4
  return Number((n / scale).toFixed(1)) + (scale === 1e8 ? '亿' : '万')
}
export function duration(seconds: number) {
  const n = Math.max(0, Math.floor(seconds))
  const part = (v: number) => String(v).padStart(2, '0')
  return (n >= 3600 ? Math.floor(n / 3600) + ':' : '') + part(Math.floor(n / 60) % 60) + ':' + part(n % 60)
}
export function dateLabel(value: string) {
  const date = dayjs(value)
  return date.format(date.year() === dayjs().year() ? 'MM-DD' : 'YYYY-MM-DD')
}
