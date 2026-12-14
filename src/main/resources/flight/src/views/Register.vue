<template>
  <div class="register-page">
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

    <main class="register-main">
      <section class="register-card">
        <div class="register-title-wrap">
          <h2>账号注册</h2>
          <span class="title-line" />
        </div>

        <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" class="register-form">
          <el-form-item label="用户名" prop="username">
            <el-input v-model="form.username" placeholder="请输入用户名" />
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="form.phone" placeholder="请输入手机号" />
          </el-form-item>
          <el-form-item label="邮箱" prop="email">
            <el-input v-model.trim="form.email" placeholder="请输入邮箱地址（选填）" />
          </el-form-item>
          <el-form-item label="身份证号" prop="idCard">
            <el-input v-model="form.idCard" placeholder="选填，支持自动识别性别" @blur="syncGenderByIdCard" />
          </el-form-item>
          <el-form-item label="性别">
            <el-radio-group v-model="form.gender">
              <el-radio :label="1">男</el-radio>
              <el-radio :label="2">女</el-radio>
              <el-radio :label="0">保密</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input v-model="form.password" type="password" show-password placeholder="至少6位" />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirmPassword">
            <el-input v-model="form.confirmPassword" type="password" show-password />
          </el-form-item>

          <p v-if="submitError" class="submit-error">{{ submitError }}</p>

          <el-form-item>
            <el-button type="danger" class="submit-btn" :loading="loading" @click="handleSubmit">注册</el-button>
          </el-form-item>
        </el-form>

        <div class="login-entry">
          <span>已有账号？</span>
          <button type="button" class="login-btn" @click="void routerPushSafe(router, '/login')">返回登录</button>
        </div>
      </section>
    </main>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Promotion } from '@element-plus/icons-vue'
import { authApi } from '@/api'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()
const formRef = ref(null)
const loading = ref(false)
const submitError = ref('')

const form = reactive({
  username: '',
  phone: '',
  email: '',
  idCard: '',
  gender: 0,
  password: '',
  confirmPassword: ''
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  phone: [{ required: true, message: '请输入手机号', trigger: 'blur' }],
  email: [
    { max: 100, message: '邮箱地址过长', trigger: 'blur' },
    { pattern: /^(|[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,})$/, message: '邮箱格式不正确', trigger: 'blur' }
  ],
  idCard: [{ pattern: /^(|\d{17}[\dXx])$/, message: '身份证号格式不正确', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }, { min: 6, message: '密码至少6位', trigger: 'blur' }],
  confirmPassword: [{ required: true, message: '请确认密码', trigger: 'blur' }]
}

function genderByIdCard(idCard) {
  const text = String(idCard || '').trim()
  if (!/^\d{17}[\dXx]$/.test(text)) return null
  const n = Number(text[16])
  if (Number.isNaN(n)) return null
  return n % 2 === 0 ? 2 : 1
}

function syncGenderByIdCard() {
  const mapped = genderByIdCard(form.idCard)
  if (mapped) form.gender = mapped
}

async function handleSubmit() {
  if (!formRef.value) return
  submitError.value = ''
  await formRef.value.validate(async valid => {
    if (!valid) return
    if (form.password !== form.confirmPassword) {
      submitError.value = '两次密码不一致'
      return
    }
    loading.value = true
    try {
      await authApi.register({
        username: form.username,
        phone: form.phone,
        email: form.email || null,
        idCard: form.idCard,
        gender: form.gender,
        password: form.password
      })
      await routerPushSafe(router, { path: '/login', query: { username: form.username } })
    } catch (error) {
      submitError.value = error?.message || '注册失败，请稍后重试'
    } finally {
      loading.value = false
    }
  })
}
</script>

<style scoped>
.register-page {
  min-height: 100vh;
  background-image:
    linear-gradient(rgba(0, 0, 0, 0.1), rgba(0, 0, 0, 0.1)),
    url('@/jpg/login-bg.png');
  background-size: cover;
  background-position: center center;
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
}

.brand-text p {
  margin: 4px 0 0;
  font-size: 14px;
  color: #666666;
}

.register-main {
  min-height: calc(100vh - 88px);
  display: flex;
  justify-content: flex-end;
  align-items: center;
  padding: 24px clamp(40px, 10vw, 200px) 24px 40px;
  box-sizing: border-box;
}

.register-card {
  width: 420px;
  min-height: 540px;
  background: #fff;
  border-radius: 12px;
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.15);
  padding: 40px;
  box-sizing: border-box;
}

.register-title-wrap h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #e31837;
}

.title-line {
  margin-top: 8px;
  display: block;
  width: 88px;
  height: 2px;
  background: #e31837;
}

.register-form {
  margin-top: 24px;
}

.submit-btn {
  width: 100%;
  height: 48px;
}

.submit-error {
  margin: 0 0 8px;
  color: #f53f3f;
  font-size: 12px;
  line-height: 1.4;
}

:deep(.el-input__inner:-webkit-autofill),
:deep(.el-input__inner:-webkit-autofill:hover),
:deep(.el-input__inner:-webkit-autofill:focus) {
  -webkit-text-fill-color: #333333;
  -webkit-box-shadow: 0 0 0 1000px #ffffff inset;
  transition: background-color 9999s ease-out 0s;
}

.login-entry {
  margin-top: 8px;
  text-align: center;
  font-size: 14px;
  color: #666666;
}

.login-btn {
  margin-left: 6px;
  border: none;
  background: transparent;
  color: #e31837;
  font-size: 14px;
  font-weight: 700;
  cursor: pointer;
}

@media (min-width: 2560px) {
  .register-main {
    padding-right: 200px;
  }
}
</style>
