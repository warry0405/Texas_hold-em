export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

let csrfToken: string | null = null
let csrfPromise: Promise<string> | null = null

export function resetCsrf() {
  csrfToken = null
  csrfPromise = null
}

export async function refreshCsrf(): Promise<string> {
  resetCsrf()
  return ensureCsrf()
}

async function ensureCsrf(): Promise<string> {
  if (csrfToken) return csrfToken
  if (!csrfPromise) {
    csrfPromise = (async () => {
      const response = await fetch('/api/v1/auth/csrf', { credentials: 'same-origin' })
      const body = await response.json()
      if (!response.ok || body?.code !== 'OK') {
        throw new ApiError(response.status, body?.code ?? 'CSRF_UNAVAILABLE', body?.message ?? '无法获取校验令牌')
      }
      csrfToken = body.data.token as string
      return csrfToken
    })()
  }
  return csrfPromise
}

interface RequestOptions {
  method?: string
  body?: unknown
  retry?: boolean
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET'
  const headers: Record<string, string> = {}
  if (options.body !== undefined) headers['Content-Type'] = 'application/json'
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    headers['X-CSRF-TOKEN'] = await ensureCsrf()
  }
  const response = await fetch('/api/v1' + path, {
    method,
    headers,
    credentials: 'same-origin',
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  })
  let body: { code?: string; message?: string; data?: T } | null = null
  try {
    body = await response.json()
  } catch {
    body = null
  }
  if (!response.ok || body?.code !== 'OK') {
    const code = body?.code ?? `HTTP_${response.status}`
    if (response.status === 403 && code === 'CSRF_INVALID' && options.retry !== false) {
      resetCsrf()
      return request<T>(path, { ...options, retry: false })
    }
    throw new ApiError(response.status, code, body?.message ?? '请求失败')
  }
  return body.data as T
}

export const api = {
  get: <T>(path: string) => request<T>(path),
  post: <T>(path: string, body?: unknown) => request<T>(path, { method: 'POST', body: body ?? {} }),
  patch: <T>(path: string, body: unknown) => request<T>(path, { method: 'PATCH', body }),
  delete: <T>(path: string) => request<T>(path, { method: 'DELETE' }),
}
