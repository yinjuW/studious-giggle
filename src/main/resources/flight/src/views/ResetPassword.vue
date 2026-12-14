<template>
  <div class="reset-page">
    <section class="reset-card">
      <h2>找回密码</h2>
      <p class="desc">请输入登录账号（用户名/手机号/邮箱），通过验证码重置密码。</p>

      <div class="field">
        <label>登录账号</label>
        <input v-model.trim="form.identity" type="text" placeholder="用户名 / 手机号 / 邮箱" />
      </div>

      <div class="field code-row">
        <div class="code-input-wrap">
          <label>验证码</label>
          <input
            v-model.trim="form.code"
            type="text"
            inputmode="numeric"
            maxlength="6"
            placeholder="请输入6位验证码"
            @input="onCodeInput"
          />
        </div>
        <button type="button" class="minor-btn" :disabled="sending || countDown > 0" @click="handleSendCode">
          {{ countDown > 0 ? `${countDown}s后重发` : '获取验证码' }}
        </button>
      </div>

      <div class="field">
        <label>新密码</label>
        <input v-model="form.newPassword" type="password" placeholder="至少6位" />
      </div>

      <div class="actions">
        <button type="button" class="primary-btn" :disabled="submitting" @click="handleReset">
          {{ submitting ? '提交中...' : '确认重置' }}
        </button>
        <button type="button" class="link-btn" @click="goLogin">返回登录</button>
      </div>

      <p class="tip">说明：当前未接入短信/邮件网关，验证码会同步写入后端标准输出日志，便于核对与联调。</p>
    </section>
  </div>
</template>

<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi } from '@/api'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()
const sending = ref(false)
const submitting = ref(false)
const countDown = ref(0)
const sentIdentity = ref('')
let timer = null

const form = reactive({
  identity: '',
  code: '',
  newPassword: ''
})

function startCountDown() {
  countDown.value = 60
  timer = setInterval(() => {
    if (countDown.value <= 1) {
      clearInterval(timer)
      timer = null
      countDown.value = 0
      return
    }
    countDown.value -= 1
  }, 1000)
}

async function handleSendCode() {
  if (!form.identity) {
    ElMessage.warning('请先输入登录账号')
    return
  }
  sending.value = true
  try {
    const res = await authApi.sendResetCode(form.identity)
    if (res.debugCode) {
      sentIdentity.value = form.identity
      ElMessage.success(`验证码已发送（开发码：${res.debugCode}）`)
      startCountDown()
    } else {
      ElMessage.warning('未获取到开发验证码，请检查账号是否存在，或确认后端已重启到最新代码')
    }
  } catch (error) {
    ElMessage.error(error?.message || '发送验证码失败')
  } finally {
    sending.value = false
  }
}

async function handleReset() {
  if (!form.identity || !form.code || !form.newPassword) {
    ElMessage.warning('请完整填写账号、验证码和新密码')
    return
  }
  if (!/^\d{6}$/.test(form.code)) {
    ElMessage.warning('验证码必须是6位数字')
    return
  }
  if (sentIdentity.value && form.identity !== sentIdentity.value) {
    ElMessage.warning('账号已变更，请重新获取验证码')
    return
  }
  if (form.newPassword.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  submitting.value = true
  try {
    await authApi.resetPassword(form.identity, form.code, form.newPassword)
    ElMessage.success('密码重置成功，请重新登录')
    goLogin()
  } catch (error) {
    ElMessage.error(error?.message || '密码重置失败')
  } finally {
    submitting.value = false
  }
}

function goLogin() {
  void routerPushSafe(router, '/login')
}

function onCodeInput() {
  form.code = form.code.replace(/\D/g, '').slice(0, 6)
}

onBeforeUnmount(() => {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
})
</script>

<style scoped>
.reset-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #f5f7fa 0%, #e6ecf5 100%);
  padding: 24px;
  box-sizing: border-box;
}

.reset-card {
  width: 440px;
  background: #fff;
  border-radius: 10px;
  box-shadow: 0 6px 24px rgba(0, 0, 0, 0.08);
  padding: 28px;
  box-sizing: border-box;
}

h2 {
  margin: 0;
  color: #e31837;
}

.desc {
  margin: 10px 0 20px;
  color: #666;
  font-size: 13px;
}

.field {
  margin-bottom: 14px;
}

label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  color: #555;
}

input {
  width: 100%;
  height: 40px;
  border: 1px solid #d9d9d9;
  border-radius: 6px;
  padding: 0 12px;
  box-sizing: border-box;
  outline: none;
}

input:focus {
  border-color: #e31837;
}

.code-row {
  display: flex;
  gap: 10px;
  align-items: flex-end;
}

.code-input-wrap {
  flex: 1;
}

.minor-btn {
  width: 120px;
  height: 40px;
  border: 1px solid #d9d9d9;
  border-radius: 6px;
  background: #fff;
  cursor: pointer;
}

.minor-btn:disabled {
  color: #aaa;
  cursor: not-allowed;
}

.actions {
  margin-top: 20px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.primary-btn {
  flex: 1;
  height: 42px;
  border: none;
  border-radius: 6px;
  color: #fff;
  background: #e31837;
  cursor: pointer;
  font-weight: 700;
}

.primary-btn:disabled {
  background: #ccc;
  cursor: not-allowed;
}

.link-btn {
  border: none;
  background: transparent;
  color: #666;
  cursor: pointer;
}

.tip {
  margin-top: 16px;
  font-size: 12px;
  color: #999;
}
</style>
