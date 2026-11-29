import { reactive } from 'vue'
import { api, resetCsrf } from '../api/client'
import type { Me } from '../formal/types'

export const session = reactive({
  me: null as Me | null,
  ready: false,
  busy: false,
  error: '',
})

export async function bootstrap(force = false) {
  if (session.ready && !force) return
  try {
    session.me = await api.get<Me>('/me')
  } catch {
    session.me = null
  } finally {
    session.ready = true
  }
}

export async function reloadMe() {
  session.me = await api.get<Me>('/me')
}

export async function login(username: string, password: string) {
  session.busy = true
  session.error = ''
  try {
    await api.post('/auth/login', { username, password })
    resetCsrf()
    await reloadMe()
  } finally {
    session.busy = false
  }
}

export async function register(payload: {
  username: string
  password: string
  nickname: string
  avatarId: string
}) {
  session.busy = true
  session.error = ''
  try {
    await api.post('/auth/register', payload)
    await login(payload.username, payload.password)
  } finally {
    session.busy = false
  }
}

export async function logout() {
  try {
    await api.post('/auth/logout', {})
  } finally {
    resetCsrf()
    session.me = null
  }
}
