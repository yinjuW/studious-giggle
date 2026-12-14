<template>
  <div class="orders-page">
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><Document /></el-icon>
        机票订单管理
      </h2>

      <div class="toolbar">
        <el-select v-model="query.statusFilter" placeholder="订单状态" style="width: 180px">
          <el-option label="查看全部" value="" />
          <el-option label="待支付" value="CREATED" />
          <el-option label="待出行" value="WAIT_TRAVEL" />
          <el-option label="已值机" value="CHECKED_IN" />
          <el-option label="已完成" value="COMPLETED" />
          <el-option label="已退票" value="REFUNDED" />
          <el-option label="已取消" value="CANCELLED" />
        </el-select>
        <el-button type="primary" @click="fetchOrders" :loading="loading">
          <el-icon><Search /></el-icon>
          查询
        </el-button>
        <el-button @click="resetQuery">
          <el-icon><Refresh /></el-icon>
          重置
        </el-button>
        <el-input
          v-model="query.flightNoKeyword"
          placeholder="航班号"
          clearable
          style="width: 140px"
        />
        <el-input
          v-model="query.passengerKeyword"
          placeholder="乘客姓名"
          clearable
          style="width: 140px"
        />
        <el-date-picker
          v-model="query.dateRange"
          type="daterange"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          style="width: 280px"
        />
        <el-input
          v-model="query.orderNoKeyword"
          placeholder="输入订单号快速打印"
          clearable
          style="width: 220px"
        />
        <el-button type="danger" plain @click="printByOrderNo">
          按订单号打印
        </el-button>
        <el-button type="danger" plain @click="exportCsv">
          导出订单摘要
        </el-button>
        <el-button type="danger" @click="printSummary">
          打印摘要
        </el-button>
        <el-button type="primary" plain :disabled="!selectedOrders.length" @click="exportCsv(true)">
          批量导出（{{ selectedOrders.length }}）
        </el-button>
        <el-button type="primary" :disabled="!selectedOrders.length" @click="printSummary(true)">
          批量打印（{{ selectedOrders.length }}）
        </el-button>
      </div>
      
      <el-table :data="filteredOrders" stripe v-loading="loading" empty-text="暂无订单" @selection-change="onSelectionChange">
        <el-table-column type="selection" width="48" />
        <el-table-column prop="orderNo" label="订单号" width="180" />
        <el-table-column prop="id" label="订单ID" width="100" align="center" />
        <el-table-column label="航班" width="160" align="center">
          <template #default="{ row }">
            {{ row.flightNo || `航班${row.flightId}` }}
          </template>
        </el-table-column>
        <el-table-column prop="seatNo" label="座位号" width="100" align="center">
          <template #default="{ row }">
            <el-tag>{{ row.seatNo || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="amount" label="订单金额" width="120" align="center">
          <template #default="{ row }">
            <span class="price">¥{{ row.amount || row.price || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="订单状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="getStatusType(normalizeStatus(row))">
              {{ statusTagText(row) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" align="center" />
        <el-table-column prop="ticketNo" label="电子客票号" width="180" align="center">
          <template #default="{ row }">
            {{ row.ticketNo || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="320" align="center" fixed="right">
          <template #default="{ row }">
            <el-tooltip :content="actionTip(row, 'pay')" :disabled="!actionTip(row, 'pay')" placement="top">
              <el-button
                type="primary"
                size="small"
                :disabled="!!actionTip(row, 'pay')"
                @click="goToPay(row)"
              >
                去支付
              </el-button>
            </el-tooltip>
            <el-tooltip :content="actionTip(row, 'checkin')" :disabled="!actionTip(row, 'checkin')" placement="top">
              <el-button
                type="success"
                size="small"
                :disabled="!!actionTip(row, 'checkin')"
                @click="goToCheckin(row)"
              >
                去值机
              </el-button>
            </el-tooltip>
            <el-tooltip :content="actionTip(row, 'refund')" :disabled="!actionTip(row, 'refund')" placement="top">
              <el-button
                type="warning"
                size="small"
                plain
                :disabled="!!actionTip(row, 'refund')"
                @click="refundOrder(row)"
              >
                申请退票
              </el-button>
            </el-tooltip>
            <el-tooltip :content="actionTip(row, 'cancel')" :disabled="!actionTip(row, 'cancel')" placement="top">
              <el-button
                type="danger"
                size="small"
                plain
                :disabled="!!actionTip(row, 'cancel')"
                @click="cancelOrder(row)"
              >
                取消订单
              </el-button>
            </el-tooltip>
            <el-button 
              size="small"
              @click="viewDetail(row)"
            >
              详情
            </el-button>
            <el-tooltip :content="actionTip(row, 'special')" :disabled="!actionTip(row, 'special')" placement="top">
              <el-button
                size="small"
                type="danger"
                plain
                :disabled="!!actionTip(row, 'special')"
                @click="goSpecialPassenger(row)"
              >
                特殊旅客服务
              </el-button>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>
    </div>
    
    <!-- 订单详情弹窗 -->
    <el-dialog v-model="detailVisible" title="订单详情" width="760px">
      <el-descriptions v-if="currentOrder" :column="2" border>
        <el-descriptions-item label="订单ID" :span="2">{{ currentOrder.id }}</el-descriptions-item>
        <el-descriptions-item label="订单号">{{ currentOrder.orderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="航班">{{ currentOrder.flightNo || currentOrder.flightId }}</el-descriptions-item>
        <el-descriptions-item label="座位号">{{ currentOrder.seatNo }}</el-descriptions-item>
        <el-descriptions-item label="电子客票号">{{ currentOrder.ticketNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="订单金额">
          <span class="price">¥{{ currentOrder.amount || currentOrder.price || '-' }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="订单状态">
          <el-tag :type="getStatusType(normalizeStatus(currentOrder))">
            {{ statusTagText(currentOrder) }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="创建时间" :span="2">{{ currentOrder.createTime }}</el-descriptions-item>
        <el-descriptions-item label="支付时间" :span="2">{{ currentOrder.payTime || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div v-if="currentOrder?.passengers?.length" class="detail-section">
        <div class="detail-title">乘客信息</div>
        <el-table :data="currentOrder.passengers" size="small" border>
          <el-table-column prop="passengerName" label="姓名" width="120" />
          <el-table-column prop="certType" label="证件类型" width="120" />
          <el-table-column prop="certNo" label="证件号" />
          <el-table-column prop="phone" label="手机号" width="140" />
        </el-table>
      </div>
      <div v-if="currentOrder?.payments?.length" class="detail-section">
        <div class="detail-title">支付记录</div>
        <el-table :data="currentOrder.payments" size="small" border>
          <el-table-column prop="payNo" label="支付单号" min-width="180" />
          <el-table-column prop="payType" label="方式" width="100" />
          <el-table-column prop="payAmount" label="金额" width="100" />
          <el-table-column prop="payStatus" label="状态" width="100" />
          <el-table-column prop="payTime" label="时间" width="180" />
        </el-table>
      </div>
      <template #footer>
        <el-button
          v-if="currentOrder && !actionTip(currentOrder, 'checkin')"
          type="success"
          @click="goToCheckinFromDetail"
        >
          去值机
        </el-button>
        <el-button
          v-if="currentOrder && canApplySpecialService(currentOrder)"
          type="danger"
          plain
          @click="goSpecialPassenger(currentOrder)"
        >
          申请特殊旅客服务
        </el-button>
        <el-button type="danger" plain @click="printCurrentOrder" :disabled="!currentOrder">
          打印此订单
        </el-button>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
// 图标已在 main.js 全局注册，无需局部导入
import { orderApi } from '@/api'
import { useOrderStore } from '@/stores/order'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId, routeQuerySingle } from '@/utils/parseIds'

const router = useRouter()
const route = useRoute()
const orderStore = useOrderStore()

const loading = ref(false)
const orders = ref([])
const detailVisible = ref(false)
const currentOrder = ref(null)
const selectedOrders = ref([])
const query = reactive({
  statusFilter: '',
  orderNoKeyword: '',
  flightNoKeyword: '',
  passengerKeyword: '',
  dateRange: []
})

const filteredOrders = computed(() => {
  return orders.value.filter(item => {
    if (query.statusFilter && normalizeStatus(item) !== query.statusFilter) return false
    if (query.flightNoKeyword) {
      const flightNo = String(item.flightNo || item.flightId || '').toLowerCase()
      if (!flightNo.includes(String(query.flightNoKeyword).trim().toLowerCase())) return false
    }
    if (query.passengerKeyword) {
      const target = String(query.passengerKeyword).trim().toLowerCase()
      const names = Array.isArray(item.passengers)
        ? item.passengers.map(p => String(p.passengerName || '').toLowerCase())
        : [String(item.passengerName || '').toLowerCase()]
      if (!names.some(name => name.includes(target))) return false
    }
    if (Array.isArray(query.dateRange) && query.dateRange.length === 2) {
      const start = Date.parse(`${query.dateRange[0]}T00:00:00`)
      const end = Date.parse(`${query.dateRange[1]}T23:59:59`)
      const created = parseTime(item.createTime)
      if (Number.isFinite(start) && Number.isFinite(end) && Number.isFinite(created)) {
        if (created < start || created > end) return false
      }
    }
    return true
  })
})

function onSelectionChange(rows) {
  selectedOrders.value = rows || []
}

function getStatusType(status) {
  const map = {
    'CREATED': 'info',
    'PAID': 'success',
    'WAIT_TRAVEL': 'success',
    'CHECKED_IN': 'success',
    'COMPLETED': 'info',
    'REFUNDED': 'warning',
    'CANCELLED': 'danger'
  }
  return map[status] || 'info'
}

function getStatusText(status) {
  const map = {
    'CREATED': '待支付',
    'PAID': '待出行',
    'WAIT_TRAVEL': '待出行',
    'CHECKED_IN': '已值机',
    'COMPLETED': '已完成',
    'REFUNDED': '已退票',
    'CANCELLED': '已取消'
  }
  return map[status] || status
}

/**
 * 与筛选项对齐的「逻辑状态」：
 * - 后端在航班计划到达后会把订单写成 COMPLETED（定时任务 completeOrdersAfterFlightArrival）；
 * - 若尚未跑批，则用计划到达时间（有 arriveTime 时优先，否则退回起飞时间）将 PAID/CHECKED_IN 映射为 COMPLETED。
 */
function normalizeStatus(order) {
  if (!order) return ''
  const raw = String(order.status || '')
  if (raw === 'CREATED') return 'CREATED'
  if (raw === 'CANCELLED') return 'CANCELLED'
  if (raw === 'REFUNDED') return 'REFUNDED'
  if (raw === 'COMPLETED') return 'COMPLETED'
  if (isTripEndedBySchedule(order)) {
    if (raw === 'PAID' || raw === 'CHECKED_IN') return 'COMPLETED'
  }
  if (raw === 'PAID') return 'WAIT_TRAVEL'
  if (raw === 'CHECKED_IN') return 'CHECKED_IN'
  return raw
}

function statusTagText(order) {
  return getStatusText(normalizeStatus(order))
}

function parseTime(raw) {
  if (!raw) return NaN
  const text = String(raw).replace(' ', 'T')
  const ts = Date.parse(text)
  return Number.isNaN(ts) ? NaN : ts
}

/** 计划到达优先（与后端完结判定一致）；无则退回起飞时间 */
function tripEndTimestamp(order) {
  const arr = parseTime(order?.arriveTime || order?.arrivalTime || order?.flightArriveTime)
  if (Number.isFinite(arr)) return arr
  return parseTime(order?.departTime || order?.departureTime || order?.flightDepartTime || order?.flightDepartureTime)
}

function departTimestamp(order) {
  return parseTime(order?.departTime || order?.departureTime || order?.flightDepartTime || order?.flightDepartureTime)
}

function isTripEndedBySchedule(order) {
  const ts = tripEndTimestamp(order)
  return Number.isFinite(ts) ? Date.now() >= ts : false
}

function isFlightDeparted(order) {
  const ts = departTimestamp(order)
  return Number.isFinite(ts) ? Date.now() >= ts : false
}

function actionTip(order, action) {
  const status = order?.status
  const departed = isFlightDeparted(order)
  if (action === 'pay') {
    if (status === 'CREATED') return ''
    return '该订单状态不可支付'
  }
  if (action === 'checkin') {
    if (status === 'COMPLETED') return '行程已结束，无法办理值机'
    if (status !== 'PAID') return status === 'CHECKED_IN' ? '该订单已值机' : '当前状态不可值机'
    if (departed) return '航班已起飞，无法办理值机'
    return ''
  }
  if (action === 'refund') {
    if (status !== 'PAID') return status === 'REFUNDED' ? '该订单已退票' : '当前状态不可退票'
    if (isTripEndedBySchedule(order)) return '行程已结束（到达后），无法在线退票'
    return ''
  }
  if (action === 'cancel') {
    return status === 'CREATED' ? '' : '仅待支付订单支持取消'
  }
  if (action === 'special') {
    if (status !== 'PAID') return '仅待出行订单可申请特殊旅客服务'
    if (departed) return '航班已起飞，无法再申请服务'
    return ''
  }
  return ''
}

async function fetchOrders() {
  loading.value = true
  try {
    const res = await orderApi.list(undefined)
    const all = Array.isArray(res.data) ? res.data : []
    const orderIdNum = parsePositiveIntId(routeQuerySingle(route.query.orderId))
    const flightIdNum = parsePositiveIntId(routeQuerySingle(route.query.flightId))
    if (orderIdNum != null) {
      orders.value = all.filter(item => parsePositiveIntId(item.id) === orderIdNum)
    } else if (flightIdNum != null) {
      orders.value = all.filter(item => parsePositiveIntId(item.flightId) === flightIdNum)
    } else {
      orders.value = all
    }
    if ((orderIdNum != null || flightIdNum != null) && orders.value.length === 1) {
      await viewDetail(orders.value[0])
    }
  } catch (error) {
    console.error('获取订单列表失败:', error)
  } finally {
    loading.value = false
  }
}

async function cancelOrder(order) {
  const oid = parsePositiveIntId(order.id)
  if (oid == null) {
    ElMessage.error('订单数据异常，无法取消')
    return
  }
  try {
    await ElMessageBox.confirm(`确认取消订单 ${order.orderNo || order.id} 吗？`, '取消确认', {
      type: 'warning'
    })
    await orderApi.cancel(oid)
    ElMessage.success('订单已取消')
    await fetchOrders()
  } catch (error) {
    if (error !== 'cancel') console.error('取消订单失败:', error)
  }
}

async function refundOrder(order) {
  const oid = parsePositiveIntId(order.id)
  if (oid == null) {
    ElMessage.error('订单数据异常，无法退票')
    return
  }
  try {
    await ElMessageBox.confirm(`确认申请退票 ${order.orderNo || order.id} 吗？`, '退票确认', {
      type: 'warning'
    })
    await orderApi.refund(oid, '用户在订单页申请退票')
    ElMessage.success('退票申请成功')
    await fetchOrders()
  } catch (error) {
    if (error !== 'cancel') console.error('退票失败:', error)
  }
}

function exportCsv(onlySelected = false) {
  const source = onlySelected ? selectedOrders.value : filteredOrders.value
  if (!source.length) {
    ElMessage.warning('暂无可导出订单')
    return
  }
  const headers = ['订单号', '订单ID', '航班号', '座位号', '金额', '状态', '创建时间', '电子客票号']
  const lines = source.map(o => [
    o.orderNo || '',
    o.id || '',
    o.flightNo || o.flightId || '',
    o.seatNo || '',
    o.amount || o.price || '',
    statusTagText(o),
    o.createTime || '',
    o.ticketNo || ''
  ])
  const csv = [headers, ...lines]
    .map(row => row.map(v => `"${String(v).replace(/"/g, '""')}"`).join(','))
    .join('\n')
  const blob = new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `flight-orders-${Date.now()}.csv`
  a.click()
  URL.revokeObjectURL(url)
}

function printSummary(onlySelected = false) {
  const source = onlySelected ? selectedOrders.value : filteredOrders.value
  if (!source.length) {
    ElMessage.warning('暂无可打印订单')
    return
  }
  const html = `
    <html>
      <head>
        <title>订单摘要</title>
        <style>
          body{font-family:Arial,sans-serif;padding:20px;}
          h2{color:#e31837;}
          table{border-collapse:collapse;width:100%;margin-top:12px;}
          th,td{border:1px solid #ddd;padding:8px;font-size:12px;}
          th{background:#f9fafb;}
        </style>
      </head>
      <body>
        <h2>机票订单摘要</h2>
        <table>
          <thead>
            <tr><th>订单号</th><th>航班</th><th>金额</th><th>状态</th><th>创建时间</th></tr>
          </thead>
          <tbody>
            ${source.map(o => `<tr><td>${o.orderNo || '-'}</td><td>${o.flightNo || o.flightId || '-'}</td><td>¥${o.amount || o.price || '-'}</td><td>${statusTagText(o)}</td><td>${o.createTime || '-'}</td></tr>`).join('')}
          </tbody>
        </table>
      </body>
    </html>
  `
  const win = window.open('', '_blank')
  if (!win) return
  win.document.write(html)
  win.document.close()
  win.focus()
  win.print()
}

function printCurrentOrder() {
  if (!currentOrder.value) {
    ElMessage.warning('暂无可打印订单详情')
    return
  }
  const order = currentOrder.value
  const html = buildOrderPrintHtml(order)
  openPrintWindow(html)
}

async function printByOrderNo() {
  const keyword = String(query.orderNoKeyword || '').trim()
  if (!keyword) {
    ElMessage.warning('请先输入订单号')
    return
  }
  try {
    let source = orders.value
    if (!source.length) {
      const listRes = await orderApi.list(undefined)
      source = Array.isArray(listRes.data) ? listRes.data : []
    }
    const matched = source.find(item => item.orderNo === keyword) || source.find(item => String(item.orderNo || '').includes(keyword))
    if (!matched) {
      ElMessage.warning('未找到匹配订单号')
      return
    }
    const printId = parsePositiveIntId(matched.id)
    if (printId == null) {
      ElMessage.error('订单数据异常')
      return
    }
    const detailRes = await orderApi.detail(printId)
    const html = buildOrderPrintHtml(detailRes.data || matched)
    openPrintWindow(html)
  } catch (error) {
    console.error('按订单号打印失败:', error)
  }
}

function buildOrderPrintHtml(order) {
  const html = `
    <html>
      <head>
        <title>订单详情打印</title>
        <style>
          body{font-family:Arial,sans-serif;padding:20px;color:#111827;}
          h2{color:#e31837;margin-bottom:14px;}
          .row{margin:6px 0;font-size:13px;}
          .label{display:inline-block;width:88px;color:#6b7280;}
          table{border-collapse:collapse;width:100%;margin-top:12px;}
          th,td{border:1px solid #ddd;padding:8px;font-size:12px;}
          th{background:#f9fafb;}
        </style>
      </head>
      <body>
        <h2>机票订单详情</h2>
        <div class="row"><span class="label">订单号</span>${order.orderNo || '-'}</div>
        <div class="row"><span class="label">航班</span>${order.flightNo || order.flightId || '-'}</div>
        <div class="row"><span class="label">状态</span>${statusTagText(order)}</div>
        <div class="row"><span class="label">金额</span>¥${order.amount || order.price || '-'}</div>
        <div class="row"><span class="label">座位</span>${order.seatNo || '-'}</div>
        <div class="row"><span class="label">客票号</span>${order.ticketNo || '-'}</div>
        <div class="row"><span class="label">创建时间</span>${order.createTime || '-'}</div>
        <h3 style="margin-top:16px;">乘客信息</h3>
        <table>
          <thead>
            <tr><th>姓名</th><th>证件类型</th><th>证件号</th><th>手机号</th></tr>
          </thead>
          <tbody>
            ${(order.passengers || []).map(p => `<tr><td>${p.passengerName || '-'}</td><td>${p.certType || '-'}</td><td>${p.certNo || '-'}</td><td>${p.phone || '-'}</td></tr>`).join('') || '<tr><td colspan="4">无</td></tr>'}
          </tbody>
        </table>
      </body>
    </html>
  `
  return html
}

function openPrintWindow(html) {
  const win = window.open('', '_blank')
  if (!win) return
  win.document.write(html)
  win.document.close()
  win.focus()
  win.print()
}

function goToPay(order) {
  const oid = parsePositiveIntId(order?.id)
  if (oid == null) {
    ElMessage.error('订单数据异常')
    return
  }
  orderStore.setOrderId(oid)
  void routerPushSafe(router, '/payment')
}

function goToCheckin(order) {
  const oid = parsePositiveIntId(order?.id)
  if (oid == null) return
  orderStore.setOrderId(oid)
  void routerPushSafe(router, { path: '/checkin', query: { orderId: String(oid) } })
}

function goToCheckinFromDetail() {
  if (!currentOrder.value?.id) return
  goToCheckin(currentOrder.value)
  detailVisible.value = false
}

function canApplySpecialService(order) {
  return !actionTip(order, 'special')
}

function goSpecialPassenger(order) {
  const oid = parsePositiveIntId(order?.id)
  if (oid == null) return
  void routerPushSafe(router, `/special-passenger/apply?orderId=${oid}`)
}

async function viewDetail(order) {
  const oid = parsePositiveIntId(order?.id)
  if (oid == null) {
    ElMessage.error('订单数据异常')
    return
  }
  const res = await orderApi.detail(oid)
  currentOrder.value = res.data || order
  detailVisible.value = true
}

function resetQuery() {
  query.statusFilter = ''
  query.flightNoKeyword = ''
  query.passengerKeyword = ''
  query.dateRange = []
  fetchOrders()
}

onMounted(() => {
  fetchOrders()
})
</script>

<style scoped>
.orders-page {
  max-width: 1100px;
}

.page-card {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.05);
}

.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 20px;
  padding-bottom: 15px;
  border-bottom: 1px solid #ebeef5;
}

.toolbar {
  display: flex;
  gap: 10px;
  margin-bottom: 15px;
  flex-wrap: wrap;
}

.price {
  color: #f56c6c;
  font-weight: 600;
}
.detail-section {
  margin-top: 16px;
}
.detail-title {
  font-weight: 700;
  color: #1f2937;
  margin: 0 0 8px;
}
</style>
