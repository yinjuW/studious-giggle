<template>
  <div class="profile-page">
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><User /></el-icon>
        账户安全
      </h2>
      <el-form :model="profileForm" label-width="100px" class="form-area">
        <el-form-item label="用户名">
          <el-input v-model="profileForm.username" disabled />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="profileForm.nickname" placeholder="请输入昵称" />
          <div class="field-tip" :class="{ danger: nicknameCount > 10 || nicknameCount < 2 }">
            已输入 {{ nicknameCount }}/10 字符
          </div>
        </el-form-item>
        <el-form-item label="头像">
          <div class="avatar-area">
            <el-avatar :size="64" :src="profileForm.avatar">
              {{ (profileForm.nickname || profileForm.username || 'U').slice(0, 1).toUpperCase() }}
            </el-avatar>
            <el-upload
              action="#"
              :show-file-list="false"
              :auto-upload="false"
              accept="image/*"
              :on-change="onAvatarSelect"
            >
              <el-button :loading="uploadingAvatar" plain>本地上传头像</el-button>
            </el-upload>
          </div>
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="profileForm.phone" placeholder="请输入手机号" />
          <div v-if="phoneError" class="field-tip danger">{{ phoneError }}</div>
        </el-form-item>
        <el-form-item label="性别">
          <el-radio-group v-model="profileForm.gender">
            <el-radio :label="1">男</el-radio>
            <el-radio :label="2">女</el-radio>
            <el-radio :label="0">保密</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="身份证号">
          <el-input v-model="profileForm.idCard" disabled />
          <div v-if="idCardError" class="field-tip danger">{{ idCardError }}</div>
          <div v-else-if="idCardBirthday || idCardGenderText" class="field-tip">
            <span v-if="idCardBirthday">生日：{{ idCardBirthday }}</span>
            <span v-if="idCardBirthday && idCardGenderText">，</span>
            <span v-if="idCardGenderText">性别：{{ idCardGenderText }}</span>
          </div>
        </el-form-item>
        <el-form-item>
          <el-button type="danger" :loading="savingProfile" @click="saveProfile">保存资料</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="page-card">
      <h3 class="sub-title">密码修改</h3>
      <el-form :model="passwordForm" label-width="100px" class="form-area">
        <el-form-item label="旧密码">
          <el-input v-model="passwordForm.oldPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="新密码">
          <el-input v-model="passwordForm.newPassword" type="password" show-password />
        </el-form-item>
        <el-form-item label="确认密码">
          <el-input v-model="passwordForm.confirmPassword" type="password" show-password />
        </el-form-item>
        <el-form-item>
          <el-button type="danger" plain :loading="changingPassword" @click="changePassword">修改密码</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="stats-grid">
      <div class="stat-card">
        <div class="stat-title">订单总数</div>
        <div class="stat-value">{{ stats.totalOrders || 0 }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-title">已完成航班数</div>
        <div class="stat-value">{{ stats.completedFlights || 0 }}</div>
      </div>
    </div>

    <el-dialog v-model="cropDialogVisible" title="裁剪头像" width="520px" destroy-on-close>
      <div class="crop-wrap">
        <VueCropper
          ref="cropperRef"
          :img="cropSource"
          :autoCrop="true"
          :autoCropWidth="260"
          :autoCropHeight="260"
          :fixed="true"
          :fixedNumber="[1, 1]"
          :canMoveBox="true"
          :canScale="true"
          :centerBox="true"
          outputType="png"
          class="cropper"
        />
      </div>
      <template #footer>
        <el-button @click="cropDialogVisible = false">取消</el-button>
        <el-button type="danger" :loading="uploadingAvatar" @click="applyCrop">确认裁剪</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { userApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { VueCropper } from 'vue-cropper'
import 'vue-cropper/dist/index.css'

const savingProfile = ref(false)
const changingPassword = ref(false)
const uploadingAvatar = ref(false)
const cropDialogVisible = ref(false)
const cropSource = ref('')
const cropperRef = ref(null)
const userStore = useUserStore()

const profileForm = reactive({
  username: '',
  nickname: '',
  avatar: '',
  phone: '',
  gender: 0,
  idCard: ''
})

const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const stats = reactive({
  totalOrders: 0,
  completedFlights: 0
})

const nicknameCount = computed(() => String(profileForm.nickname || '').trim().length)
const phoneError = computed(() => {
  const phone = String(profileForm.phone || '').trim()
  if (!phone) return ''
  return /^1\d{10}$/.test(phone) ? '' : '请输入正确的手机号'
})
const idCardError = computed(() => {
  const idCard = String(profileForm.idCard || '').trim()
  if (!idCard) return ''
  return /^\d{17}[\dXx]$/.test(idCard) ? '' : '身份证号格式不正确'
})
const idCardBirthday = computed(() => {
  const idCard = String(profileForm.idCard || '').trim()
  if (!/^\d{17}[\dXx]$/.test(idCard)) return ''
  const y = idCard.slice(6, 10)
  const m = idCard.slice(10, 12)
  const d = idCard.slice(12, 14)
  return `${y}-${m}-${d}`
})
const idCardGenderText = computed(() => {
  const idCard = String(profileForm.idCard || '').trim()
  if (!/^\d{17}[\dXx]$/.test(idCard)) return ''
  const num = Number(idCard[16])
  if (!Number.isFinite(num)) return ''
  return num % 2 === 0 ? '女' : '男'
})

async function loadProfile() {
  const res = await userApi.profile()
  const data = res.data || {}
  profileForm.username = data.username || ''
  profileForm.nickname = data.nickname || ''
  profileForm.avatar = data.avatar || ''
  profileForm.phone = data.phone || ''
  profileForm.gender = Number.isFinite(Number(data.gender)) ? Number(data.gender) : 0
  profileForm.idCard = data.idCard || ''
}

async function saveProfile() {
  const nickname = String(profileForm.nickname || '').trim()
  if (nickname.length < 2 || nickname.length > 10) {
    ElMessage.warning('昵称长度需为 2-10 个字符')
    return
  }
  if (phoneError.value) {
    ElMessage.warning(phoneError.value)
    return
  }
  if (idCardError.value) {
    ElMessage.warning(idCardError.value)
    return
  }
  savingProfile.value = true
  try {
    await userApi.updateProfile({
      nickname: profileForm.nickname,
      avatar: profileForm.avatar,
      phone: profileForm.phone,
      gender: profileForm.gender
    })
    userStore.setAvatar(profileForm.avatar || '')
    ElMessage.success('资料已更新')
  } finally {
    savingProfile.value = false
  }
}

function fileToDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(new Error('头像读取失败'))
    reader.readAsDataURL(file)
  })
}

async function onAvatarSelect(uploadFile) {
  const raw = uploadFile?.raw
  if (!raw) return
  if (!/^image\//.test(raw.type)) {
    ElMessage.warning('请上传图片格式文件')
    return
  }
  if (raw.size > 2 * 1024 * 1024) {
    ElMessage.warning('头像大小不能超过 2MB')
    return
  }
  uploadingAvatar.value = true
  try {
    cropSource.value = await fileToDataUrl(raw)
    cropDialogVisible.value = true
  } finally {
    uploadingAvatar.value = false
  }
}

async function applyCrop() {
  const cropper = cropperRef.value
  if (!cropper) return
  uploadingAvatar.value = true
  try {
    const dataUrl = await new Promise((resolve) => {
      cropper.getCropData((data) => resolve(String(data || '')))
    })
    const blob = await (await fetch(dataUrl)).blob()
    const file = new File([blob], `avatar-${Date.now()}.png`, { type: 'image/png' })
    const uploadRes = await userApi.uploadAvatar(file)
    const uploadedUrl = uploadRes.url || uploadRes.data?.url || ''
    if (!uploadedUrl) throw new Error('头像上传失败')
    profileForm.avatar = uploadedUrl
    cropDialogVisible.value = false
    ElMessage.success('头像上传成功，保存资料后生效')
  } finally {
    uploadingAvatar.value = false
  }
}

async function changePassword() {
  if (!passwordForm.oldPassword || !passwordForm.newPassword) {
    ElMessage.warning('请填写完整密码信息')
    return
  }
  if (passwordForm.newPassword !== passwordForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  changingPassword.value = true
  try {
    await userApi.changePassword(passwordForm.oldPassword, passwordForm.newPassword)
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmPassword = ''
    ElMessage.success('密码修改成功，请重新登录')
  } finally {
    changingPassword.value = false
  }
}

async function loadStats() {
  const res = await userApi.stats()
  const data = res.data || {}
  stats.totalOrders = data.totalOrders || 0
  stats.completedFlights = data.completedFlights || 0
}

onMounted(async () => {
  await Promise.all([loadProfile(), loadStats()])
})
</script>

<style scoped>
.profile-page {
  max-width: 980px;
}
.page-card {
  background: #fff;
  border-radius: 10px;
  padding: 20px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
  margin-bottom: 16px;
}
.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 700;
  color: #1f2937;
  margin-bottom: 16px;
}
.sub-title {
  margin: 0 0 12px;
  font-size: 16px;
  font-weight: 700;
  color: #1f2937;
}
.form-area {
  max-width: 560px;
}
.avatar-area {
  display: flex;
  align-items: center;
  gap: 12px;
}
.field-tip {
  margin-top: 6px;
  color: #6b7280;
  font-size: 12px;
}
.field-tip.danger {
  color: #ef4444;
}
.crop-wrap {
  height: 320px;
  background: #f8fafc;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  overflow: hidden;
}
.cropper {
  width: 100%;
  height: 100%;
}
.stats-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.stat-card {
  border: 1px solid #f0f0f0;
  border-radius: 10px;
  background: #fff;
  padding: 14px;
}
.stat-title {
  font-size: 14px;
  color: #6b7280;
}
.stat-value {
  margin-top: 6px;
  font-size: 26px;
  color: #e31837;
  font-weight: 700;
}
</style>
