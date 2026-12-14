<template>
  <div class="sp-apply">
    <el-card class="page-card">
      <template #header>
        <div class="header-line">
          <div class="title-wrap">
            <h2>特殊旅客服务办理</h2>
            <p>请按步骤填写申请信息，提交后进入管理员审核流程。</p>
          </div>
          <el-button type="danger" plain @click="void routerPushSafe(router, '/special-passenger/my')">我的申请</el-button>
        </div>
      </template>

      <el-steps :active="activeStep" finish-status="success" simple>
        <el-step title="选择订单" />
        <el-step title="选择服务" />
        <el-step title="填写信息" />
        <el-step title="确认提交" />
      </el-steps>

      <div class="step-body">
        <template v-if="activeStep === 0">
          <h3>步骤 1：选择订单</h3>
          <el-alert
            type="info"
            :closable="false"
            show-icon
            title="订单可申请状态由后端统一判定，不可申请订单会灰显并展示原因。"
          />
          <el-form label-width="110px" class="form-wrap">
            <el-form-item label="机票订单">
              <el-select
                v-model="form.orderId"
                filterable
                placeholder="请选择订单"
                style="width: 460px"
                :loading="loadingOrders"
                @change="onOrderChange"
              >
                <el-option
                  v-for="item in candidateOrders"
                  :key="item.id"
                  :label="orderOptionLabel(item)"
                  :value="item.id"
                  :disabled="item.canApply === false"
                />
              </el-select>
            </el-form-item>
          </el-form>
        </template>

        <template v-else-if="activeStep === 1">
          <h3>步骤 2：选择服务类型</h3>
          <div class="service-grid">
            <label v-for="item in serviceTypes" :key="item.value" class="service-option">
              <input v-model="form.serviceType" type="radio" :value="item.value" />
              <div class="service-panel">
                <div class="service-title">{{ item.label }}</div>
                <div class="service-desc">{{ item.intro }}</div>
                <div class="service-rule">
                  申请时限：起飞前 {{ item.deadlineHours }} 小时
                  <span v-if="item.deadlineCutoff">（{{ item.deadlineCutoff }} 截止）</span>
                </div>
              </div>
            </label>
          </div>
        </template>

        <template v-else-if="activeStep === 2">
          <h3>步骤 3：填写申请信息</h3>
          <el-form label-width="120px" class="form-wrap">
            <el-form-item label="乘客">
              <el-select v-model="form.passengerId" filterable placeholder="请选择乘客" style="width: 420px" @change="fillPassengerInfo">
                <el-option
                  v-for="p in passengers"
                  :key="p.passengerId"
                  :label="`${p.passengerName} | ${p.certNo || ''}`"
                  :value="p.passengerId"
                />
              </el-select>
            </el-form-item>
            <el-form-item label="旅客信息预览">
              <el-input v-model="passengerInfoPreview" type="textarea" :rows="3" readonly />
            </el-form-item>
            <el-form-item label="特殊需求说明">
              <el-input
                v-model="form.serviceRequirement"
                type="textarea"
                :rows="4"
                maxlength="500"
                show-word-limit
                placeholder="请输入具体需求，如陪同人信息、轮椅规格说明等"
              />
            </el-form-item>
            <el-form-item label="证明材料上传">
              <el-upload
                :auto-upload="false"
                :file-list="uploadFiles"
                :on-change="onFileChange"
                :on-remove="onFileRemove"
                multiple
              >
                <el-button type="danger" plain>选择文件</el-button>
              </el-upload>
              <div class="upload-tip">{{ currentType?.materialHint || '可按需上传材料附件（支持多文件）' }}</div>
            </el-form-item>
          </el-form>
        </template>

        <template v-else>
          <h3>步骤 4：确认提交</h3>
          <el-descriptions border :column="2">
            <el-descriptions-item label="订单号">{{ selectedOrder?.orderNo || form.orderId || '-' }}</el-descriptions-item>
            <el-descriptions-item label="航班号">{{ selectedOrder?.flightNo || '-' }}</el-descriptions-item>
            <el-descriptions-item label="服务类型">{{ currentType?.label || '-' }}</el-descriptions-item>
            <el-descriptions-item label="乘客">{{ selectedPassenger?.passengerName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="材料数量">{{ materialUrls.length }} 个</el-descriptions-item>
            <el-descriptions-item label="申请状态">待审核</el-descriptions-item>
            <el-descriptions-item label="需求说明" :span="2">{{ form.serviceRequirement || '无' }}</el-descriptions-item>
          </el-descriptions>
          <div class="agree-line">
            <el-checkbox v-model="form.agreed">我已阅读并同意办理须知</el-checkbox>
          </div>
        </template>
      </div>

      <div class="actions">
        <el-button v-if="activeStep > 0" @click="activeStep -= 1">上一步</el-button>
        <el-button v-if="activeStep < 3" type="danger" @click="nextStep">下一步</el-button>
        <el-button v-else type="danger" :loading="submitting" @click="submitApply">
          {{ editingServiceId ? '保存修改' : '提交申请' }}
        </el-button>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { authApi, orderApi, specialPassengerApi } from '@/api'
import { SPECIAL_SERVICE_TYPES } from '@/constants/special-passenger'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId, routeQuerySingle } from '@/utils/parseIds'

const route = useRoute()
const router = useRouter()

const activeStep = ref(0)
const loadingOrders = ref(false)
const submitting = ref(false)
const uploadFiles = ref([])
const materialUrls = ref([])
const userId = ref(null)
const editingServiceId = ref('')

const allOrders = ref([])
const candidateOrders = ref([])
const passengers = ref([])
const existingMyRecords = ref([])

const form = reactive({
  orderId: '',
  serviceType: '',
  passengerId: '',
  passengerInfo: '',
  serviceRequirement: '',
  agreed: false
})

const serviceTypes = SPECIAL_SERVICE_TYPES

const currentType = computed(() => serviceTypes.find(item => item.value === form.serviceType))
const selectedOrder = computed(() => candidateOrders.value.find(item => String(item.id) === String(form.orderId)))
const selectedPassenger = computed(() => passengers.value.find(item => String(item.passengerId) === String(form.passengerId)))
const passengerInfoPreview = computed(() => form.passengerInfo || '请选择乘客后自动带出')

function statusLabel(status) {
  const map = { CREATED: '待支付', PAID: '已支付', CHECKED_IN: '已值机', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退票' }
  return map[status] || status || '-'
}

function orderOptionLabel(item) {
  const base = `${item.orderNo || item.id} | ${item.flightNo || '航班待确认'} | ${statusLabel(item.status)}`
  if (item.canApply === false) {
    return `${base} | 不可申请：${item.unavailableReason || '不满足申请条件'}`
  }
  return base
}

function normalizeRecordList(data) {
  const list = Array.isArray(data) ? data : (Array.isArray(data?.list) ? data.list : [])
  return list.filter(item => String(item.userId) === String(userId.value))
}

async function loadCurrentUser() {
  const res = await authApi.me()
  userId.value = res.userId || res.data?.userId || null
}

async function loadOrders() {
  loadingOrders.value = true
  try {
    const res = await specialPassengerApi.orderOptions()
    allOrders.value = Array.isArray(res.data) ? res.data : []
    candidateOrders.value = allOrders.value
  } catch (e) {
    ElMessage.error(e.message || '订单数据加载失败')
  } finally {
    loadingOrders.value = false
  }
}

async function loadMyRecords() {
  const params = {}
  if (route.query.serviceType) params.serviceType = route.query.serviceType
  try {
    const res = await specialPassengerApi.list(params)
    existingMyRecords.value = normalizeRecordList(res.data)
  } catch (e) {
    existingMyRecords.value = []
    ElMessage.error(e.message || '申请记录加载失败')
  }
}

async function onOrderChange() {
  form.passengerId = ''
  form.passengerInfo = ''
  passengers.value = []
  if (!form.orderId) return
  const res = await orderApi.detail(form.orderId)
  const detail = res.data || {}
  passengers.value = Array.isArray(detail.passengers) ? detail.passengers : []
}

function fillPassengerInfo() {
  const passenger = selectedPassenger.value
  if (!passenger) {
    form.passengerInfo = ''
    return
  }
  form.passengerInfo = JSON.stringify({
    passengerId: passenger.passengerId,
    passengerName: passenger.passengerName,
    gender: passenger.gender ?? 0,
    certType: passenger.certType,
    certNo: passenger.certNo,
    phone: passenger.phone
  })
}

function onFileChange(file, fileList) {
  uploadFiles.value = fileList
  materialUrls.value = fileList.map(item => item.url || (item.raw ? URL.createObjectURL(item.raw) : '')).filter(Boolean)
}

function onFileRemove(_, fileList) {
  uploadFiles.value = fileList
  materialUrls.value = fileList.map(item => item.url || (item.raw ? URL.createObjectURL(item.raw) : '')).filter(Boolean)
}

function checkDeadlineRule() {
  const type = currentType.value
  if (!type) return true
  const order = selectedOrder.value
  if (!order) return false
  const departRaw = order.departureTime || order.departTime || order.flightDepartTime
  if (!departRaw) return true
  const departAt = new Date(departRaw)
  if (Number.isNaN(departAt.getTime())) return true
  const now = new Date()
  const diffHours = (departAt.getTime() - now.getTime()) / (1000 * 60 * 60)
  if (diffHours < type.deadlineHours) {
    ElMessage.warning(`该服务需在起飞前 ${type.deadlineHours} 小时申请，当前订单已超时`)
    return false
  }
  if (type.value === 'UNACCOMPANIED_MINOR') {
    const cutoff = new Date(departAt)
    cutoff.setDate(cutoff.getDate() - 1)
    cutoff.setHours(16, 0, 0, 0)
    if (now.getTime() > cutoff.getTime()) {
      ElMessage.warning('无成人陪伴儿童服务需在起飞前 1 天 16:00 前提交')
      return false
    }
  }
  return true
}

function checkDuplicateRule() {
  if (!form.orderId || !form.serviceType) return true
  return !existingMyRecords.value.some(item =>
    String(item.orderId) === String(form.orderId)
      && String(item.serviceType) === String(form.serviceType)
      && String(item.id) !== String(editingServiceId.value || '')
  )
}

function nextStep() {
  if (activeStep.value === 0 && !form.orderId) {
    ElMessage.warning('请先选择订单')
    return
  }
  if (activeStep.value === 0 && selectedOrder.value?.canApply === false) {
    ElMessage.warning(selectedOrder.value.unavailableReason || '当前订单不可申请')
    return
  }
  if (activeStep.value === 1) {
    if (!form.serviceType) {
      ElMessage.warning('请选择服务类型')
      return
    }
    if (!checkDeadlineRule()) return
    if (!checkDuplicateRule()) {
      ElMessage.warning('同一订单同一服务类型仅可提交一次')
      return
    }
  }
  if (activeStep.value === 2) {
    if (!form.passengerId) {
      ElMessage.warning('请选择乘客')
      return
    }
    if (form.serviceType === 'PREGNANCY_CARE' && Number(selectedPassenger.value?.gender) !== 2) {
      ElMessage.warning('该服务仅女性旅客可申请')
      return
    }
    if (currentType.value?.requiredMaterial && materialUrls.value.length === 0) {
      ElMessage.warning('当前服务类型需上传证明材料')
      return
    }
  }
  activeStep.value += 1
}

async function loadEditingRecord(serviceId) {
  let target = null
  try {
    const detailRes = await specialPassengerApi.detail(serviceId)
    target = detailRes.data || null
  } catch (e) {
    target = existingMyRecords.value.find(item => String(item.id) === String(serviceId))
  }
  if (!target) return
  form.orderId = target.orderId
  if (!candidateOrders.value.some(item => String(item.id) === String(form.orderId))) {
    try {
      const detailRes = await orderApi.detail(form.orderId)
      const d = detailRes.data || {}
      candidateOrders.value.unshift({
        id: d.id || form.orderId,
        orderNo: d.orderNo || String(form.orderId),
        status: d.status || 'PAID',
        flightNo: d.flightNo || '',
        departureTime: d.departureTime || d.departTime || ''
      })
    } catch (e) {
      // ignore
    }
  }
  await onOrderChange()
  form.serviceType = target.serviceType || ''
  form.serviceRequirement = target.serviceRequirement || ''
  form.passengerInfo = target.passengerInfo || ''
  const parsedUrls = (() => {
    if (!target.materialUrls) return []
    if (Array.isArray(target.materialUrls)) return target.materialUrls
    try {
      const arr = JSON.parse(target.materialUrls)
      return Array.isArray(arr) ? arr : []
    } catch (e) {
      return []
    }
  })()
  materialUrls.value = parsedUrls
  uploadFiles.value = parsedUrls.map((url, idx) => ({ name: `附件${idx + 1}`, url }))
  try {
    const info = JSON.parse(target.passengerInfo || '{}')
    form.passengerId = info.passengerId ? String(info.passengerId) : ''
  } catch (e) {
    form.passengerId = ''
  }
}

async function submitApply() {
  if (!form.agreed) {
    ElMessage.warning('请先勾选办理须知')
    return
  }
  const orderId = parsePositiveIntId(form.orderId)
  const uid = parsePositiveIntId(userId.value)
  if (orderId == null) {
    ElMessage.warning('请选择有效订单')
    return
  }
  if (uid == null) {
    ElMessage.warning('请先登录后再提交申请')
    return
  }
  submitting.value = true
  try {
    const payload = {
      orderId,
      userId: uid,
      serviceType: form.serviceType,
      passengerInfo: form.passengerInfo,
      serviceRequirement: form.serviceRequirement,
      materialUrls: JSON.stringify(materialUrls.value)
    }
    if (editingServiceId.value) {
      await specialPassengerApi.update(editingServiceId.value, payload)
      ElMessage.success('申请信息已更新')
    } else {
      await specialPassengerApi.create(payload)
      ElMessage.success('特殊旅客服务申请已提交')
    }
    await routerPushSafe(router, '/special-passenger/my')
  } catch (e) {
    ElMessage.error(e.message || '提交失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await loadCurrentUser()
  await Promise.all([loadOrders(), loadMyRecords()])
  const qOrder = parsePositiveIntId(routeQuerySingle(route.query.orderId))
  if (qOrder != null) {
    form.orderId = String(qOrder)
    await onOrderChange()
  }
  const st = routeQuerySingle(route.query.serviceType)
  if (st) {
    form.serviceType = st
  }
  const qSvc = parsePositiveIntId(routeQuerySingle(route.query.serviceId))
  if (qSvc != null) {
    editingServiceId.value = String(qSvc)
    await loadEditingRecord(editingServiceId.value)
  }
})
</script>

<style scoped>
.sp-apply { max-width: 1100px; }
.page-card {
  border-radius: 10px;
}
.header-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.title-wrap h2 {
  margin: 0;
  color: #111827;
  font-size: 22px;
}
.title-wrap p {
  margin: 8px 0 0;
  color: #6b7280;
}
.step-body {
  margin-top: 18px;
  padding: 18px;
  border: 1px solid #f1f5f9;
  border-radius: 10px;
}
.step-body h3 {
  margin: 0 0 12px;
  color: #1f2937;
}
.form-wrap { margin-top: 14px; }
.service-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
.service-option {
  cursor: pointer;
}
.service-option input {
  display: none;
}
.service-panel {
  border: 1px solid #f0f0f0;
  border-radius: 10px;
  padding: 14px;
  transition: all 0.2s;
}
.service-option input:checked + .service-panel {
  border-color: #e31837;
  box-shadow: 0 10px 20px rgba(227, 24, 55, 0.08);
}
.service-title { font-weight: 700; color: #111827; }
.service-desc { margin-top: 6px; color: #4b5563; line-height: 1.7; min-height: 46px; }
.service-rule { margin-top: 8px; color: #e31837; font-size: 13px; }
.upload-tip { color: #6b7280; font-size: 12px; margin-top: 8px; }
.agree-line { margin-top: 14px; }
.actions {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
