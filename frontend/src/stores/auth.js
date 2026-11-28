import { defineStore } from 'pinia'
import { authApi } from '@/api'
import { TOKEN_KEY, USER_KEY } from '@/api/client'

function readStoredUser() {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: readStoredUser(),
    initialized: false,
  }),
  getters: {
    isAuthenticated: (state) => Boolean(state.token && state.user),
    isAdmin: (state) => state.user?.role === 'ADMIN',
    userId: (state) => state.user?.id ?? null,
  },
  actions: {
    setSession(token, user) {
      this.token = token || ''
      this.user = user || null
      if (this.token) {
        localStorage.setItem(TOKEN_KEY, this.token)
      } else {
        localStorage.removeItem(TOKEN_KEY)
      }
      if (this.user) {
        localStorage.setItem(USER_KEY, JSON.stringify(this.user))
      } else {
        localStorage.removeItem(USER_KEY)
      }
    },
    clearSession() {
      this.setSession('', null)
    },
    async init() {
      if (this.initialized) return
      this.initialized = true
      if (!this.token) return
      try {
        const me = await authApi.me()
        if (me) {
          this.setSession(this.token, me)
        }
      } catch {
        this.clearSession()
      }
    },
    async login(credentials) {
      const data = await authApi.login(credentials)
      this.setSession(data.token, data.user)
      return data
    },
    async register(payload) {
      const data = await authApi.register(payload)
      if (data?.token && data?.user) {
        this.setSession(data.token, data.user)
      }
      return data
    },
    async logout() {
      try {
        if (this.token) {
          await authApi.logout()
        }
      } finally {
        this.clearSession()
      }
    },
  },
})
