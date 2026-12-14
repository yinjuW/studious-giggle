import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { routerPushSafe } from '@/utils/safeRouter'

let lastErrorMsg = ''
let lastErrorAt = 0
let redirectingToLogin = false

function showErrorDedup(msg) {
  const now = Date.now()
  // 1.2s 内相同文案只提示一次，避免批量请求失败时刷屏
  if (msg === lastErrorMsg && now - lastErrorAt < 1200) {
    return
  }
  lastErrorMsg = msg
  lastErrorAt = now
  ElMessage.error(msg)
}

function extractBackendMessage(data) {
  if (!data) return ''
  if (typeof data === 'string') return data
  return data.msg || data.message || data.error || ''
}

function isAuthPageRequest(config) {
  const path = router.currentRoute.value?.path || ''
  if (path !== '/login' && path !== '/register' && path !== '/reset-password') {
    return false
  }
  const url = String(config?.url || '')
  return url.includes('/api/auth/login')
    || url.includes('/api/auth/register')
    || url.includes('/api/auth/forgot-password/code')
    || url.includes('/api/auth/forgot-password/reset')
}

// 创建 axios 实例
const http = axios.create({
  // 开发环境走 Vite 代理（/api -> localhost:8080），避免浏览器跨域拦截
  // 生产环境也支持同源反向代理部署
  baseURL: '/',
  timeout: 10000,
  headers: {
    'Content-Type': 'application/json;charset=utf-8'
  }
})

// 请求拦截器
http.interceptors.request.use(
  config => {
    // 实例默认 Content-Type 为 JSON，会盖掉 axios 对 URLSearchParams 的自动处理，
    // 导致 Spring 无法从 application/x-www-form-urlencoded 绑定 @RequestParam
    if (typeof URLSearchParams !== 'undefined' && config.data instanceof URLSearchParams) {
      config.headers['Content-Type'] = 'application/x-www-form-urlencoded;charset=UTF-8'
    }
    // 从 localStorage 读取 token，添加到请求头
    const token = localStorage.getItem('token')
    if (token) {
      config.headers['Token'] = token
    }
    return config
  },
  error => {
    return Promise.reject(error)
  }
)

// 响应拦截器
http.interceptors.response.use(
  response => {
    if (response.config?.responseType === 'blob' || response.config?.responseType === 'arraybuffer') {
      return response.data
    }
    const res = response.data
    // 统一处理 code 非 0 的情况
    if (res.code === 401) {
      showErrorDedup('请先登录')
      localStorage.removeItem('token')
      localStorage.removeItem('role')
      localStorage.removeItem('username')
      if (!redirectingToLogin) {
        redirectingToLogin = true
        routerPushSafe(router, '/login').finally(() => {
          setTimeout(() => {
            redirectingToLogin = false
          }, 300)
        })
      }
      return Promise.reject(new Error('未登录'))
    }
    if (res.code !== 0 && res.code !== 200) {
      const msg = res.msg || res.message || `请求失败(code=${res.code})`
      if (!isAuthPageRequest(response.config)) {
        showErrorDedup(msg)
      }
      const err = new Error(msg)
      err._displayed = !isAuthPageRequest(response.config)
      return Promise.reject(err)
    }
    return res
  },
  error => {
    console.error('请求错误:', error)
    const isAuthReq = isAuthPageRequest(error.config)
    const status = error.response?.status
    const backendMsg = extractBackendMessage(error.response?.data)
    let msg = backendMsg || error.message || '服务异常，请稍后重试'

    if (!error.response) {
      msg = '无法连接后端服务，请确认后端已启动：http://localhost:8080'
    } else if (!backendMsg) {
      if (status === 401) msg = '未登录或登录已过期'
      else if (status === 403) msg = '没有权限访问该接口'
      else if (status === 404) msg = '接口不存在，请检查前后端路由配置'
      else if (status >= 500) msg = `服务异常(HTTP ${status})，请查看后端日志`
    }

    if (!isAuthReq) {
      showErrorDedup(msg)
    }
    const err = new Error(msg)
    err._displayed = !isAuthReq
    return Promise.reject(err)
  }
)

export default http
