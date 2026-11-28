import axios from 'axios'
import { ElMessage } from 'element-plus'

export const TOKEN_KEY = 'citypick_token'
export const USER_KEY = 'citypick_user'

let lastUnauthorizedAt = 0

const apiClient = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

apiClient.interceptors.request.use(
  (config) => {
    const token = localStorage.getItem(TOKEN_KEY)
    if (token) {
      config.headers = config.headers || {}
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

apiClient.interceptors.response.use(
  (response) => {
    const payload = response.data
    if (payload && typeof payload === 'object' && 'code' in payload) {
      if (payload.code === 0 || payload.code === 200) {
        return payload.data
      }
      const msg = payload.message || '请求处理失败'
      if (!response.config?.silentError) {
        ElMessage.error(msg)
      }
      const err = new Error(msg)
      err.code = payload.code
      err.response = response
      return Promise.reject(err)
    }
    return payload
  },
  (error) => {
    const status = error.response?.status
    const payload = error.response?.data
    const msg = payload?.message || error.message || '网络异常，请稍后重试'

    if (status === 401) {
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
      window.dispatchEvent(new CustomEvent('citypick:unauthorized'))
      const now = Date.now()
      if (!error.config?.silentError && now - lastUnauthorizedAt > 1500) {
        lastUnauthorizedAt = now
        ElMessage.warning('登录状态已失效，请重新登录')
      }
    } else if (!error.config?.silentError) {
      ElMessage.error(msg)
    }

    const wrapped = new Error(msg)
    wrapped.status = status
    wrapped.code = payload?.code
    wrapped.response = error.response
    return Promise.reject(wrapped)
  }
)

export default apiClient
