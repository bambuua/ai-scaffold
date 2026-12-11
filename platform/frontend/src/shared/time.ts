const formatter = new Intl.DateTimeFormat('sv-SE', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hourCycle: 'h23',
})

/** 部分 API 返回无偏移的 UTC 日期，其余 API 返回带偏移的时间。 */
export function parseServerTime(value: string) {
  const normalized = value.replace(' ', 'T')
  return new Date(/(?:Z|[+-]\d{2}:\d{2})$/i.test(normalized) ? normalized : normalized + 'Z')
}

/** 所有页面以平台时区展示时间。 */
export function displayTime(value?: string | null) {
  if (!value) return '—'
  const instant = parseServerTime(value)
  return Number.isNaN(instant.getTime()) ? '时间不可用' : formatter.format(instant)
}

/** 把服务器时间回填到以平台时区编辑的日期时间控件。 */
export function timeInput(value?: string | null) {
  if (!value) return ''
  const instant = parseServerTime(value)
  return Number.isNaN(instant.getTime())
    ? ''
    : formatter.format(instant).replace(' ', 'T').replace(/:00$/, '')
}

/** 用户输入始终按平台时区解释。审计筛选接口接收带偏移时间。 */
export function platformTimeWithOffset(value: string) {
  return value + (value.length === 16 ? ':00' : '') + '+08:00'
}

/** 文件筛选和通知编辑接口接收无偏移的 UTC 时间。 */
export function utcLocalFromInput(value: string) {
  return new Date(platformTimeWithOffset(value)).toISOString().slice(0, -1)
}
