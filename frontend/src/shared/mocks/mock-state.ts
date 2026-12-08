const ATTRIBUTES = 'Path=/; HttpOnly; SameSite=Lax'
const MAX_AGE = 60 * 60 * 24 * 14

export function readMockState<T>(cookies: Record<string, string>, name: string, fallback: T): T {
  try {
    return cookies[name] ? (JSON.parse(decodeURIComponent(cookies[name])) as T) : fallback
  } catch {
    return fallback
  }
}

export function issueMockState(name: string, value: unknown): string {
  return `${name}=${encodeURIComponent(JSON.stringify(value))}; Max-Age=${MAX_AGE}; ${ATTRIBUTES}`
}

export function clearMockState(name: string): string {
  return `${name}=; Max-Age=0; ${ATTRIBUTES}`
}
