<template>
  <div class="baggage-page">
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><Tickets /></el-icon>
        额外行李托运服务
      </h2>

      <el-alert
        title="可在出行前在线加购托运行李额度：先提交申请，再在「我的行李服务记录」中完成支付。"
        type="info"
        :closable="false"
        show-icon
      />

      <div class="section">
        <h3 class="section-title">服务规则摘要</h3>
        <ul class="rule-list">
          <li>仅支持已支付 / 已值机 / 已完成等有效机票订单办理，每单同时仅保留一条有效行李申请（已申请或已支付）。</li>
          <li>可按需选择 5/10/15/20kg 重量包；提交后为「已申请」，请在「我的行李服务记录」中点击「去支付」完成付款。</li>
          <li>支付成功后状态为「已支付」，请保留申请单号，机场值机时可快速核对。</li>
          <li>超规、特殊类别行李请在值机柜台办理，以现场复核结果为准。</li>
        </ul>
      </div>

      <div class="section">
        <h3 class="section-title">选择机票订单并申请</h3>
        <el-form :model="form" label-width="110px" class="apply-form">
          <el-form-item label="订单">
            <el-select
              v-model="form.orderId"
              placeholder="请选择订单"
              filterable
              style="width: 380px"
              :loading="loadingOrders"
            >
              <el-option
                v-for="item in eligibleOrders"
                :key="item.id"
                :label="`${item.orderNo} | ${item.flightNo || '航班待确认'} | ${orderStatusLabel(item.status)}`"
                :value="item.id"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="套餐">
            <el-radio-group v-model="form.packageCode" class="package-grid">
              <el-radio
                v-for="pkg in packages"
                :key="pkg.code"
                :value="pkg.code"
                class="package-card"
              >
                <div class="pkg-title">{{ pkg.name }}</div>
                <div class="pkg-desc">{{ pkg.description }}</div>
                <div class="pkg-price">¥{{ pkg.price }}</div>
              </el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="联系电话">
            <el-input v-model="form.contactPhone" placeholder="用于行李服务通知" style="width: 260px" />
          </el-form-item>
          <el-form-item label="备注">
            <el-input
              v-model="form.remark"
              type="textarea"
              :rows="2"
              maxlength="200"
              show-word-limit
              placeholder="可填写特殊说明（选填）"
              style="width: 420px"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="danger" :loading="submitting" @click="submitApply">提交申请</el-button>
          </el-form-item>
        </el-form>
      </div>

      <div class="section">
        <h3 class="section-title">我的行李服务记录</h3>
        <el-table :data="records" v-loading="loadingRecords" stripe>
          <el-table-column prop="applyNo" label="申请单号" min-width="180" />
          <el-table-column prop="flightNo" label="航班号" width="120" />
          <el-table-column prop="packageName" label="套餐" min-width="160" />
          <el-table-column prop="baggageWeight" label="重量(kg)" width="100" />
          <el-table-column prop="totalAmount" label="金额" width="120">
            <template #default="{ row }">¥{{ row.totalAmount }}</template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="120">
            <template #default="{ row }">
              <el-tag :type="baggageStatusTagType(row.status)">{{ baggageStatusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="申请时间" min-width="170" />
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="String(row.status || '').toUpperCase() === 'APPLIED'"
                type="primary"
                link
                @click="openPayDialog(row)"
              >
                去支付
              </el-button>
              <span v-else class="muted-op">—</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="payDialogVisible" title="行李服务支付" width="480px" destroy-on-close @closed="onPayDialogClosed">
      <p v-if="payTarget" class="pay-summary">
        申请单 <strong>{{ payTarget.applyNo }}</strong> · 应付
        <strong class="price">¥{{ payTarget.totalAmount }}</strong>
      </p>
      <el-form :model="payForm" label-width="100px">
        <el-form-item label="支付方式">
          <el-radio-group v-model="payForm.payType">
            <el-radio value="WECHAT">微信</el-radio>
            <el-radio value="ALIPAY">支付宝</el-radio>
            <el-radio value="BANK_CARD">银行卡</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="支付编号">
          <el-input v-model="payForm.paymentNo" placeholder="唯一编号，重复成功提交幂等" style="width: 100%" />
        </el-form-item>
        <el-form-item label="支付结果">
          <el-radio-group v-model="payForm.success">
            <el-radio :value="true">支付成功</el-radio>
            <el-radio :value="false">支付失败</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="payDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="payLoading" @click="submitPay">确认支付</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { baggageApi, orderApi } from '@/api'
import { parsePositiveIntId } from '@/utils/parseIds'

const loadingOrders = ref(false)
const loadingRecords = ref(false)
const submitting = ref(false)
const eligibleOrders = ref([])
const packages = ref([])
const records = ref([])

const payDialogVisible = ref(false)
const payLoading = ref(false)
const payTarget = ref(null)
const payForm = reactive({
  baggageId: null,
  paymentNo: '',
  payType: 'ALIPAY',
  success: true
})

const form = reactive({
  orderId: '',
  packageCode: '',
  contactPhone: '',
  remark: ''
})

function buildPaymentNo() {
  const d = new Date()
  const pad = n => String(n).padStart(2, '0')
  return `PAY${d.getFullYear()}${pad(d.getMonth() + 1)}${pad(d.getDate())}${pad(d.getHours())}${pad(d.getMinutes())}${pad(d.getSeconds())}${String(Math.floor(Math.random() * 900) + 100)}`
}

function orderStatusLabel(status) {
  const s = String(status || '')
  if (s === 'PAID') return '已支付'
  if (s === 'CHECKED_IN') return '已值机'
  if (s === 'COMPLETED') return '已完成'
  return s || '-'
}

function baggageStatusLabel(status) {
  const u = String(status || '').toUpperCase()
  if (u === 'APPLIED') return '已申请'
  if (u === 'PAID') return '已支付'
  if (u === 'USED') return '已使用'
  if (u === 'CANCELLED') return '已取消'
  if (u === 'REFUNDED') return '已退款'
  return status || '-'
}

function baggageStatusTagType(status) {
  const u = String(status || '').toUpperCase()
  if (u === 'APPLIED') return 'warning'
  if (u === 'PAID') return 'success'
  if (u === 'USED') return 'info'
  if (u === 'REFUNDED') return 'info'
  if (u === 'CANCELLED') return 'danger'
  return ''
}

async function loadBaseData() {
  loadingOrders.value = true
  try {
    const [paidRes, checkedRes, completedRes, pkgRes] = await Promise.all([
      orderApi.list('PAID'),
      orderApi.list('CHECKED_IN'),
      orderApi.list('COMPLETED'),
      baggageApi.packages()
    ])
    const merge = [
      ...(Array.isArray(paidRes.data) ? paidRes.data : []),
      ...(Array.isArray(checkedRes.data) ? checkedRes.data : []),
      ...(Array.isArray(completedRes.data) ? completedRes.data : [])
    ]
    const byId = new Map()
    for (const o of merge) {
      const id = o?.id ?? o?.orderId
      if (id != null && id !== '') byId.set(String(id), o)
    }
    eligibleOrders.value = Array.from(byId.values())
    packages.value = Array.isArray(pkgRes.data) ? pkgRes.data : []
    if (!form.packageCode && packages.value.length) {
      form.packageCode = packages.value[0].code
    }
  } finally {
    loadingOrders.value = false
  }
}

async function loadRecords() {
  loadingRecords.value = true
  try {
    const res = await baggageApi.myList()
    records.value = Array.isArray(res.data) ? res.data : []
  } finally {
    loadingRecords.value = false
  }
}

async function submitApply() {
  if (!form.orderId) {
    ElMessage.warning('请先选择订单')
    return
  }
  if (!form.packageCode) {
    ElMessage.warning('请选择行李套餐')
    return
  }
  if (!form.contactPhone) {
    ElMessage.warning('请填写联系电话')
    return
  }
  const oid = parsePositiveIntId(form.orderId)
  if (oid == null) {
    ElMessage.warning('请选择有效订单')
    return
  }
  submitting.value = true
  try {
    const res = await baggageApi.apply({
      orderId: oid,
      packageCode: form.packageCode,
      contactPhone: form.contactPhone,
      remark: form.remark || undefined
    })
    ElMessage.success(res.msg || '申请提交成功')
    form.remark = ''
    await Promise.all([loadRecords(), loadBaseData()])
  } finally {
    submitting.value = false
  }
}

function openPayDialog(row) {
  payTarget.value = row
  payForm.baggageId = row.id
  payForm.paymentNo = buildPaymentNo()
  payForm.payType = 'ALIPAY'
  payForm.success = true
  payDialogVisible.value = true
}

function onPayDialogClosed() {
  payTarget.value = null
  payForm.baggageId = null
}

async function submitPay() {
  const bid = parsePositiveIntId(payForm.baggageId)
  if (bid == null) {
    ElMessage.warning('记录无效')
    return
  }
  const pn = String(payForm.paymentNo || '').trim()
  if (!pn) {
    ElMessage.warning('请填写支付编号')
    return
  }
  const successFlag = typeof payForm.success === 'boolean' ? payForm.success : true
  payLoading.value = true
  try {
    const data = await baggageApi.paySimulate({
      baggageId: bid,
      paymentNo: pn,
      payType: payForm.payType,
      success: successFlag
    })
    ElMessage.success(data.msg || '支付成功')
    payDialogVisible.value = false
    try {
      await loadRecords()
    } catch {
      ElMessage.warning('支付已成功，列表刷新失败，请稍后手动刷新页面')
    }
  } catch (e) {
    if (!e._displayed) {
      ElMessage.error(e.message || '支付失败')
    }
  } finally {
    payLoading.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadBaseData(), loadRecords()])
})
</script>

<style scoped>
.baggage-page {
  max-width: 1100px;
}
.page-card {
  background: #fff;
  border-radius: 10px;
  padding: 20px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.page-title {
  margin: 0 0 16px;
  font-size: 20px;
  display: flex;
  gap: 8px;
  align-items: center;
}
.section {
  margin-top: 20px;
}
.section-title {
  margin: 0 0 12px;
  font-size: 16px;
  color: #1f2937;
}
.rule-list {
  margin: 0;
  padding-left: 18px;
  color: #4b5563;
  line-height: 1.8;
}
.apply-form {
  margin-top: 12px;
}
.package-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(220px, 1fr));
  gap: 10px;
}
.package-card {
  border: 1px solid #f0f0f0;
  border-radius: 8px;
  margin: 0;
  padding: 10px;
  min-height: 88px;
  display: flex;
}
.pkg-title {
  font-weight: 700;
  color: #111827;
}
.pkg-desc {
  margin-top: 4px;
  font-size: 12px;
  color: #6b7280;
}
.pkg-price {
  margin-top: 8px;
  color: #e31837;
  font-weight: 700;
}
.pay-summary {
  margin: 0 0 16px;
  font-size: 14px;
  color: #374151;
}
.pay-summary .price {
  color: #e31837;
}
.muted-op {
  color: #9ca3af;
  font-size: 13px;
}
</style>
