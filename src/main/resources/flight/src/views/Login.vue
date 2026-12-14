<template>
  <div class="login-page">
    <header class="brand-bar">
      <div class="brand-left">
        <div class="brand-icon">
          <el-icon :size="28"><Promotion /></el-icon>
        </div>
        <div class="brand-text">
          <h1>机票预订系统</h1>
          <p>Flight Reservation System</p>
        </div>
      </div>
    </header>

    <main class="login-main">
      <section class="login-card">
        <div class="login-mode-title">
          <h2>账号密码登录</h2>
          <span class="title-line" />
        </div>

        <form class="form-area" @submit.prevent="handleLogin">
          <div class="field-wrap">
            <div class="input-shell" :class="{ focused: focusField === 'username', invalid: !!errors.username }">
              <el-icon class="leading-icon"><User /></el-icon>
              <input
                v-model.trim="form.username"
                class="native-input"
                type="text"
                placeholder="请输入用户名 / 手机号 / 邮箱"
                autocomplete="username"
                aria-label="用户名/手机号/邮箱"
                tabindex="1"
                @focus="focusField = 'username'"
                @blur="focusField = ''"
                @input="errors.username = ''"
              />
            </div>
            <p v-if="errors.username" class="field-error">{{ errors.username }}</p>
          </div>

          <div class="field-wrap">
            <div class="input-shell" :class="{ focused: focusField === 'password', invalid: !!errors.password }">
              <el-icon class="leading-icon"><Lock /></el-icon>
              <input
                v-model="form.password"
                class="native-input"
                :type="passwordVisible ? 'text' : 'password'"
                placeholder="请输入密码"
                autocomplete="current-password"
                aria-label="登录密码"
                tabindex="2"
                @focus="focusField = 'password'"
                @blur="focusField = ''"
                @input="errors.password = ''"
              />
              <button
                type="button"
                class="visibility-btn"
                aria-label="切换密码显示状态"
                tabindex="3"
                @click="togglePassword"
              >
                <el-icon>
                  <View v-if="passwordVisible" />
                  <Hide v-else />
                </el-icon>
              </button>
            </div>
            <p v-if="errors.password" class="field-error">{{ errors.password }}</p>
          </div>

          <div class="options-row">
            <label class="remember-check">
              <input v-model="rememberLogin" type="checkbox" tabindex="4" />
              <span class="check-mark" />
              <span class="check-text">保持登录状态</span>
            </label>
            <button type="button" class="forgot-link" tabindex="7" @click="jumpToResetPassword">忘记密码？</button>
          </div>

          <p v-if="submitError" class="submit-error">{{ submitError }}</p>

          <button
            type="submit"
            class="submit-btn"
            :disabled="!canSubmit || loading"
            tabindex="5"
          >
            <span v-if="loading" class="btn-loading-dot" />
            {{ loading ? '登录中...' : '登录' }}
          </button>
        </form>

        <div class="register-entry">
          <span>没有账号？</span>
          <button type="button" class="register-btn" tabindex="6" @click="jumpToRegister">立即注册</button>
        </div>

      </section>
    </main>

    <footer class="login-footer">© 2026 机票预订系统 版权所有</footer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Hide, Lock, Promotion, User, View } from '@element-plus/icons-vue'
import { authApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { useOrderStore } from '@/stores/order'
import { navigateToCheckin } from '@/utils/checkinEntry'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const orderStore = useOrderStore()

const loading = ref(false)
const passwordVisible = ref(false)
const rememberLogin = ref(true)
const focusField = ref('')
const submitError = ref('')
let errorTimer = null

const form = reactive({
  username: '',
  password: ''
})

const errors = reactive({
  username: '',
  password: ''
})
const canSubmit = computed(() => !!form.username && !!form.password)

function validateBeforeSubmit() {
  errors.username = ''
  errors.password = ''
  let ok = true
  if (!form.username) {
    errors.username = '请输入用户名 / 手机号 / 邮箱'
    ok = false
  }
  if (!form.password) {
    errors.password = '请输入密码'
    ok = false
  }
  return ok
}

function setSubmitError(msg) {
  submitError.value = msg || '登录失败，请稍后重试'
  if (errorTimer) {
    clearTimeout(errorTimer)
  }
  errorTimer = setTimeout(() => {
    submitError.value = ''
  }, 3000)
}

function clearSubmitError() {
  submitError.value = ''
  if (errorTimer) {
    clearTimeout(errorTimer)
    errorTimer = null
  }
}

function togglePassword() {
  passwordVisible.value = !passwordVisible.value
}

function persistLoginPreference() {
  const now = Date.now()
  const expireAt = rememberLogin.value ? now + 7 * 24 * 60 * 60 * 1000 : now + 24 * 60 * 60 * 1000
  localStorage.setItem('rememberLogin', rememberLogin.value ? '1' : '0')
  localStorage.setItem('loginExpireAt', String(expireAt))
}

function tokenStillValid() {
  const token = localStorage.getItem('token')
  const expireAtRaw = localStorage.getItem('loginExpireAt')
  if (!token) return false
  if (!expireAtRaw) return true
  const expireAt = Number(expireAtRaw)
  return Number.isFinite(expireAt) && Date.now() < expireAt
}

async function redirectAfterLogin(role) {
  if (role === 'ADMIN') {
    await routerPushSafe(router, '/admin/dashboard')
    return
  }
  const raw = route.query.redirect
  const redirect = typeof raw === 'string' ? raw : ''
  if (
    redirect &&
    redirect.startsWith('/') &&
    !redirect.startsWith('//') &&
    !redirect.startsWith('/login')
  ) {
    const pathOnly = redirect.split('?')[0]
    // 与首页/顶栏一致：登录后进值机时自动带出默认可办已支付订单（URL 已带 orderId 则原样跳转）
    if (pathOnly === '/checkin') {
      const q = redirect.includes('?') ? redirect.slice(redirect.indexOf('?') + 1) : ''
      const oidRaw = q ? new URLSearchParams(q).get('orderId') : ''
      const oid = parsePositiveIntId(oidRaw)
      if (oid != null) {
        orderStore.setOrderId(oid)
        await routerPushSafe(router, redirect)
        return
      }
      await navigateToCheckin(router, orderStore, [], { showEmptyHint: false })
      return
    }
    await routerPushSafe(router, redirect)
  } else {
    await routerPushSafe(router, '/home')
  }
}

async function handleLogin() {
  clearSubmitError()
  if (!validateBeforeSubmit()) {
    return
  }
  loading.value = true
  try {
    const res = await authApi.login(form.username, form.password, rememberLogin.value)
    if (res.token) {
      const finalUsername = res.username || form.username
      userStore.setUser({
        token: res.token,
        role: res.role || '',
        adminRole: res.adminRole || '',
        username: finalUsername
      })
      persistLoginPreference()
      ElMessage.success('登录成功')
      await redirectAfterLogin(res.role || '')
      return
    }
    setSubmitError(res.msg || '用户名/手机号/邮箱或密码错误')
  } catch (error) {
    console.error('登录失败:', error)
    setSubmitError(error?.message || '用户名/手机号/邮箱或密码错误')
  } finally {
    loading.value = false
  }
}

function jumpToRegister() {
  void routerPushSafe(router, '/register')
}

function jumpToResetPassword() {
  void routerPushSafe(router, '/reset-password')
}

onMounted(() => {
  const remember = localStorage.getItem('rememberLogin')
  if (remember === '0') rememberLogin.value = false
  if (typeof route.query.username === 'string' && route.query.username) {
    form.username = route.query.username
  }
  if (tokenStillValid()) {
    void redirectAfterLogin(localStorage.getItem('role') || '')
  }
})
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  position: relative;
  background-image:
    linear-gradient(rgba(0, 0, 0, 0.1), rgba(0, 0, 0, 0.1)),
    url('@/jpg/login-bg.png');
  background-size: cover;
  background-position: center center;
  background-repeat: no-repeat;
}

.brand-bar {
  height: 88px;
  padding: 0 40px;
  background: rgba(0, 0, 0, 0.2);
  display: flex;
  align-items: center;
}

.brand-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.9);
  color: #e31837;
  display: flex;
  align-items: center;
  justify-content: center;
}

.brand-text h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 700;
  color: #333333;
  font-family: "PingFang SC", "Microsoft YaHei", sans-serif;
}

.brand-text p {
  margin: 4px 0 0;
  font-size: 14px;
  color: #666666;
}

.login-main {
  min-height: calc(100vh - 88px);
  display: flex;
  justify-content: flex-end;
  align-items: center;
  padding: 24px clamp(40px, 10vw, 200px) 24px 40px;
  box-sizing: border-box;
}

.login-card {
  width: 420px;
  min-height: 500px;
  background: #ffffff;
  border-radius: 12px;
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.15);
  padding: 40px;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
}

.login-mode-title h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #e31837;
}

.title-line {
  margin-top: 8px;
  display: block;
  width: 120px;
  height: 2px;
  background: #e31837;
}

.form-area {
  margin-top: 24px;
}

.field-wrap + .field-wrap {
  margin-top: 16px;
}

.input-shell {
  width: 100%;
  height: 48px;
  border: 1px solid #dddddd;
  border-radius: 6px;
  display: flex;
  align-items: center;
  padding: 0 16px;
  box-sizing: border-box;
  transition: border-color 0.2s;
  background: #ffffff;
}

.input-shell.focused {
  border-color: #e31837;
}

.input-shell.invalid {
  border-color: #f53f3f;
}

.leading-icon {
  color: #999999;
  font-size: 16px;
}

.native-input {
  border: none;
  outline: none;
  flex: 1;
  margin-left: 10px;
  font-size: 14px;
  color: #333333;
  background: transparent;
  font-family: "PingFang SC", "Microsoft YaHei", sans-serif;
}

.native-input::placeholder {
  color: #999999;
}

.native-input:-webkit-autofill,
.native-input:-webkit-autofill:hover,
.native-input:-webkit-autofill:focus {
  -webkit-text-fill-color: #333333;
  -webkit-box-shadow: 0 0 0 1000px #ffffff inset;
  transition: background-color 9999s ease-out 0s;
}

.visibility-btn {
  border: none;
  background: transparent;
  color: #999999;
  cursor: pointer;
  width: 22px;
  height: 22px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.visibility-btn:hover {
  color: #e31837;
}

.field-error {
  margin: 6px 0 0;
  color: #f53f3f;
  font-size: 12px;
  line-height: 1.4;
}

.options-row {
  margin-top: 24px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.remember-check {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  user-select: none;
}

.remember-check input {
  position: absolute;
  opacity: 0;
  pointer-events: none;
}

.check-mark {
  width: 14px;
  height: 14px;
  border: 1px solid #dddddd;
  border-radius: 2px;
  position: relative;
  box-sizing: border-box;
}

.remember-check input:checked + .check-mark {
  background: #e31837;
  border-color: #e31837;
}

.remember-check input:checked + .check-mark::after {
  content: '';
  position: absolute;
  left: 3px;
  top: 0;
  width: 4px;
  height: 8px;
  border: solid #ffffff;
  border-width: 0 2px 2px 0;
  transform: rotate(45deg);
}

.check-text {
  color: #666666;
  font-size: 14px;
}

.forgot-link {
  border: none;
  padding: 0;
  background: transparent;
  font-size: 13px;
  color: #999999;
  cursor: pointer;
  transition: color 0.2s;
}

.forgot-link:hover {
  color: #409eff;
}

.submit-error {
  margin: 16px 0 0;
  color: #f53f3f;
  font-size: 12px;
  text-align: center;
}

.submit-btn {
  margin-top: 20px;
  width: 100%;
  height: 48px;
  border: none;
  border-radius: 6px;
  background: #e31837;
  color: #ffffff;
  font-size: 16px;
  font-weight: 700;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  transition: background-color 0.2s, transform 0.1s;
}

.submit-btn:hover:not(:disabled) {
  background: #c41230;
}

.submit-btn:active:not(:disabled) {
  transform: scale(0.98);
}

.submit-btn:disabled {
  background: #cccccc;
  cursor: not-allowed;
}

.btn-loading-dot {
  width: 14px;
  height: 14px;
  border: 2px solid rgba(255, 255, 255, 0.5);
  border-top-color: #ffffff;
  border-radius: 50%;
  animation: btn-spin 0.7s linear infinite;
}

@keyframes btn-spin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

.register-entry {
  margin-top: 24px;
  text-align: center;
  font-size: 14px;
  color: #666666;
}

.register-btn {
  margin-left: 6px;
  border: none;
  background: transparent;
  color: #e31837;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

.register-btn:hover {
  color: #c41230;
}

.login-footer {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 16px;
  text-align: center;
  color: rgba(255, 255, 255, 0.8);
  font-size: 12px;
  letter-spacing: 0.2px;
}

@media (max-width: 1366px) {
  .brand-bar {
    height: 72px;
    padding: 0 24px;
  }

  .brand-text h1 {
    font-size: 22px;
  }

  .login-main {
    min-height: calc(100vh - 72px);
    padding: 16px 80px 16px 24px;
  }
}

@media (min-width: 2560px) {
  .login-main {
    padding-right: 200px;
  }
}
</style>
