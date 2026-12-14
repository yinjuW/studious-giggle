<template>
  <div class="page-card">
    <h2 class="title">退改签服务</h2>
    <el-alert
      title="退票：已支付或已值机订单可提交退票。改签：点击「改签订新票」将二次确认，确认后为该订单先办理退票（不可撤销），再跳转航班查询并预填原订单起降机场与出发日期，请您选新航班后按正常流程锁座、下单与支付。"
      type="info"
      :closable="false"
    />
    <div class="form-card">
      <el-form :model="form" inline>
        <el-form-item label="退票原因">
          <el-input v-model="form.refundReason" placeholder="如 行程变更/时间冲突" style="width: 260px" />
        </el-form-item>
      </el-form>
    </div>
    <div class="block">
      <el-table :data="orders" v-loading="loading" stripe>
        <el-table-column prop="orderNo" label="订单号" width="180" />
        <el-table-column prop="flightNo" label="航班号" width="140" />
        <el-table-column prop="amount" label="金额" width="120" />
        <el-table-column label="订单状态" width="120">
          <template #default="{ row }">
            <el-tag :type="orderStatusTagType(row.status)">{{ orderStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="退票状态" min-width="140">
          <template #default="{ row }">
            <el-tag :type="refundStatusTagType(row)">{{ refundStatusText(row) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="280">
          <template #default="{ row }">
            <el-button size="small" type="warning" :disabled="!canApplyRefund(row)" @click="refund(row)">申请退票</el-button>
            <el-button size="small" type="primary" plain :disabled="!canRebook(row)" @click="goRebook(row)">改签订新票</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { orderApi } from '@/api'
import { ElMessage, ElMessageBox } from 'element-plus'
import { parsePositiveIntId } from '@/utils/parseIds'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()
const loading = ref(false)
const orders = ref([])
const refundSubmittingIds = ref(new Set())
const form = reactive({
  refundReason: ''
})

async function loadOrders() {
  loading.value = true
  try {
    const res = await orderApi.list()
    const list = Array.isArray(res.data) ? res.data : []
    orders.value = list
  } finally {
    loading.value = false
  }
}

async function refund(row) {
  const oid = parsePositiveIntId(row.id)
  if (oid == null) {
    ElMessage.error('订单数据异常，无法申请退票')
    return
  }
  try {
    refundSubmittingIds.value.add(row.id)
    ElMessage.info('退票申请提交中，请稍候...')
    await orderApi.refund(oid, form.refundReason || '用户主动申请退票')
    ElMessage.success('退票申请已提交')
    await loadOrders()
  } finally {
    refundSubmittingIds.value.delete(row.id)
  }
}

function rebookErrorMsg(err) {
  const d = err?.response?.data
  if (d && (d.msg || d.message)) return String(d.msg || d.message)
  return err?.message ? String(err.message) : ''
}

/** 改签：二次确认 → 先退原票 → 跳转航班查询并预填原起降机场（或城市） */
async function goRebook(row) {
  const oid = parsePositiveIntId(row.id)
  if (oid == null) {
    ElMessage.error('订单数据异常')
    return
  }
  let d = {}
  try {
    const res = await orderApi.detail(oid)
    d = res?.data || {}
  } catch (err) {
    ElMessage.error(rebookErrorMsg(err) || '无法加载订单详情')
    return
  }

  try {
    await ElMessageBox.confirm(
      '改签将先为当前订单办理退票（不可撤销，规则与「申请退票」一致）。退票成功后将跳转到航班查询，并预填原订单起降机场与出发日期（若库中无机场则预填城市）；请在列表中选新航班后完成锁座、下单与支付。',
      '确认改签',
      {
        type: 'warning',
        confirmButtonText: '先退票并去选航班',
        cancelButtonText: '取消',
        distinguishCancelAndClose: true
      }
    )
  } catch {
    return
  }

  const reason = (form.refundReason || '').trim() || '改签订新票-系统自动退票'
  try {
    await orderApi.refund(oid, reason)
  } catch (err) {
    ElMessage.error(rebookErrorMsg(err) || '退票失败，未跳转')
    return
  }

  ElMessage.success('已退票，正在进入航班查询')
  await loadOrders()

  const q = { rebookFromOrderId: String(oid) }
  const depAp = d.departureAirportId ?? d.departure_airport_id
  const arrAp = d.arriveAirportId ?? d.arrive_airport_id
  if (depAp != null && depAp !== '' && arrAp != null && arrAp !== '') {
    q.departureAirportId = String(depAp)
    q.arriveAirportId = String(arrAp)
  } else {
    if (d.departureCityId != null && d.departureCityId !== '') q.departureCityId = String(d.departureCityId)
    if (d.arriveCityId != null && d.arriveCityId !== '') q.arriveCityId = String(d.arriveCityId)
  }
  if (d.flightDepartDate) q.departDate = String(d.flightDepartDate)
  void routerPushSafe(router, { path: '/flights', query: q })
}

function orderStatusText(status) {
  const map = {
    CREATED: '待支付',
    PENDING: '待支付',
    PAID: '已支付',
    CHECKED_IN: '已值机',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
    REFUNDED: '已退票'
  }
  return map[status] || status || '-'
}

function orderStatusTagType(status) {
  const map = {
    CREATED: 'warning',
    PENDING: 'warning',
    PAID: 'success',
    CHECKED_IN: 'primary',
    COMPLETED: 'info',
    CANCELLED: 'danger',
    REFUNDED: 'danger'
  }
  return map[status] || 'info'
}

function refundStatusText(row) {
  if (refundSubmittingIds.value.has(row.id)) return '退票审核中'
  if (row.status === 'REFUNDED') return '已退票'
  if (row.status === 'CANCELLED') return '已取消'
  if (row.status === 'PAID' || row.status === 'CHECKED_IN') return '可申请退票'
  return '不可申请'
}

function refundStatusTagType(row) {
  if (refundSubmittingIds.value.has(row.id)) return 'warning'
  if (row.status === 'REFUNDED') return 'success'
  if (row.status === 'PAID' || row.status === 'CHECKED_IN') return 'info'
  if (row.status === 'CANCELLED') return 'danger'
  return ''
}

function canApplyRefund(row) {
  return (row.status === 'PAID' || row.status === 'CHECKED_IN') && !refundSubmittingIds.value.has(row.id)
}

function canRebook(row) {
  return !!row.flightId && (row.status === 'PAID' || row.status === 'CHECKED_IN')
}

void loadOrders()
</script>

<style scoped>
.page-card { background: #fff; border-radius: 10px; padding: 20px; box-shadow: 0 2px 12px rgba(0,0,0,.05); }
.title { margin: 0 0 16px; }
.block { margin-top: 16px; }
.form-card {
  margin-top: 14px;
  padding: 12px;
  border-radius: 8px;
  background: #f9fafb;
  border: 1px solid #f0f0f0;
}
</style>
