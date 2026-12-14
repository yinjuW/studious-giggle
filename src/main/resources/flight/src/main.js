import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'

import App from './App.vue'
import router from './router'
import { isAdminFatalReauthError } from '@/utils/adminFatalError'
import { routerReplaceSafe } from '@/utils/safeRouter'
import './styles/index.css'

const app = createApp(App)

// 注册所有图标
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}
// 兼容旧模板里的 <Airplane /> 写法（Element Plus 当前版本无该同名图标）
if (!app.component('Airplane') && ElementPlusIconsVue.Promotion) {
  app.component('Airplane', ElementPlusIconsVue.Promotion)
}
// 兼容旧模板里的 <Chair /> 写法
if (!app.component('Chair') && ElementPlusIconsVue.Finished) {
  app.component('Chair', ElementPlusIconsVue.Finished)
}

app.use(createPinia())
app.use(router)
app.use(ElementPlus, { locale: zhCn })

// 默认只打日志；仅当错误被显式标记为「管理端不可恢复、需重新登录」时才清 session 并跳转（见 @/utils/adminFatalError）。
// 业务代码可在极少数场景 throw createAdminFatalReauthError('...')。
app.config.errorHandler = (err, instance, info) => {
  console.error('Vue runtime error:', err, info)
  const path = router.currentRoute.value?.path || ''
  if (!path.startsWith('/admin') || !isAdminFatalReauthError(err)) {
    return
  }
  localStorage.removeItem('token')
  localStorage.removeItem('role')
  localStorage.removeItem('adminRole')
  localStorage.removeItem('username')
  localStorage.removeItem('rememberLogin')
  localStorage.removeItem('loginExpireAt')
  void routerReplaceSafe(router, '/login')
}

app.mount('#app')
