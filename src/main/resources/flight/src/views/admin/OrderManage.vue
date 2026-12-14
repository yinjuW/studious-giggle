<template>
  <div class="order-manage-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><Tickets /></el-icon>
        机票订单管理
      </h2>
      <div class="header-actions">
        <el-button @click="handleExport">
          <el-icon><Download /></el-icon>
          导出 Excel
        </el-button>
        <el-button type="primary" @click="loadOrders" :loading="loading">
          <el-icon><Refresh /></el-icon>
          刷新
        </el-button>
      </div>
    </div>

    <!-- 搜索筛选 -->
    <el-card class="filter-card">
      <el-alert
        class="op-log-tip"
        type="info"
        :closable="false"
        show-icon
        title="退款、取消等写操作已启用二次确认；管理端写请求在响应完成后写入操作日志（含 HTTP 状态）。"
      />
      <el-form :model="searchForm" inline>
        <el-form-item label="订单ID">
          <el-input v-model="searchForm.orderId" placeholder="请输入订单ID" clearable style="width: 120px" />
        </el-form-item>
        <el-form-item label="用户ID">
          <el-input v-model="searchForm.userId" placeholder="请输入用户ID" clearable style="width: 100px" />
        </el-form-item>
        <el-form-item label="航班ID">
          <el-input v-model="searchForm.flightId" placeholder="请输入航班ID" clearable style="width: 100px" />
        </el-form-item>
        <el-form-item label="订单状态">
          <el-select v-model="searchForm.status" placeholder="全部" clearable style="width: 140px">
            <el-option label="待支付" value="PENDING" />
            <el-option label="待支付(下单)" value="CREATED" />
            <el-option label="已支付" value="PAID" />
            <el-option label="已值机" value="CHECKED_IN" />
            <el-option label="已完成" value="COMPLETED" />
            <el-option label="已取消" value="CANCELLED" />
            <el-option label="已退款" value="REFUNDED" />
          </el-select>
        </el-form-item>
        <el-form-item label="下单时间">
          <el-date-picker
            v-model="searchForm.dateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            format="YYYY-MM-DD"
            value-format="YYYY-MM-DD"
            style="width: 240px"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">
            <el-icon><Search /></el-icon>
            搜索
          </el-button>
          <el-button @click="resetSearch">
            <el-icon><Refresh /></el-icon>
            重置
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 订单统计卡片 -->
    <el-row :gutter="16" class="stats-row">
      <el-col :span="6">
        <div class="mini-stat pending">
          <div class="mini-stat-value">{{ orderStats.pending }}</div>
          <div class="mini-stat-label">待支付</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="mini-stat paid">
          <div class="mini-stat-value">{{ orderStats.paid }}</div>
          <div class="mini-stat-label">已支付</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="mini-stat completed">
          <div class="mini-stat-value">{{ orderStats.completed }}</div>
          <div class="mini-stat-label">已完成</div>
        </div>
      </el-col>
      <el-col :span="6">
        <div class="mini-stat cancelled">
          <div class="mini-stat-value">{{ orderStats.cancelled }}</div>
          <div class="mini-stat-label">已取消/退款</div>
        </div>
      </el-col>
    </el-row>

    <!-- 订单列表 -->
    <el-card class="table-card">
      <el-table :data="orderList" stripe v-loading="loading" row-key="id">
        <el-table-column prop="id" label="订单ID" width="90" />
        <el-table-column prop="userId" label="用户" width="100">
          <template #default="{ row }">
            <el-link type="primary" @click="viewUserDetail(row.userId)">
              {{ row.username || `用户${row.userId}` }}
            </el-link>
          </template>
        </el-table-column>
        <el-table-column prop="flightId" label="航班" width="120">
          <template #default="{ row }">
            <div class="flight-info">
              <span class="flight-no">{{ row.flightNo || `FL${row.flightId}` }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="计划到达" width="155" align="center">
          <template #default="{ row }">
            {{ formatPlanDateTime(row.arriveTime) }}
          </template>
        </el-table-column>
        <el-table-column prop="seatNo" label="座位号" width="80" />
        <el-table-column prop="passengerName" label="乘客" width="100">
          <template #default="{ row }">
            {{ displayPassengerName(row) }}
          </template>
        </el-table-column>
        <el-table-column label="金额" width="100">
          <template #default="{ row }">
            <span class="price">¥{{ row.totalPrice || row.price || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">
              {{ getStatusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="paymentNo" label="支付单号" width="150">
          <template #default="{ row }">
            {{ row.paymentNo || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="下单时间" width="160" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button size="small" @click="viewOrderDetail(row)">
              <el-icon><View /></el-icon>
              详情
            </el-button>
            <el-button 
              v-if="row.status === 'PAID' || row.status === 'CHECKED_IN'" 
              type="danger"
              plain
              size="small" 
              @click="handleRefund(row)"
            >
              <el-icon><RefreshLeft /></el-icon>
              退款
            </el-button>
            <el-button 
              v-if="row.status === 'PENDING'" 
              type="danger" 
              plain
              size="small" 
              @click="handleCancel(row)"
            >
              <el-icon><Close /></el-icon>
              取消
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrapper">
        <el-pagination
          v-model:current-page="pagination.page"
          v-model:page-size="pagination.size"
          :page-sizes="[10, 20, 50, 100, 200]"
          :total="pagination.total"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="handleSizeChange"
          @current-change="handlePageChange"
        />
      </div>
    </el-card>

    <!-- 订单详情弹窗 -->
    <el-dialog
      v-model="detailVisible"
      title="订单详情"
      width="600px"
    >
      <el-descriptions :column="2" border>
        <el-descriptions-item label="订单ID">{{ currentOrder.id }}</el-descriptions-item>
        <el-descriptions-item label="订单状态">
          <el-tag :type="getStatusType(currentOrder.status)">
            {{ getStatusText(currentOrder.status) }}
          </el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="用户ID">{{ currentOrder.userId }}</el-descriptions-item>
        <el-descriptions-item label="用户名">{{ currentOrder.username || '-' }}</el-descriptions-item>
        <el-descriptions-item label="航班ID">{{ currentOrder.flightId }}</el-descriptions-item>
        <el-descriptions-item label="航班号">{{ currentOrder.flightNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="计划到达">{{ formatPlanDateTime(currentOrder.arriveTime) }}</el-descriptions-item>
        <el-descriptions-item label="座位号">{{ currentOrder.seatNo }}</el-descriptions-item>
        <el-descriptions-item label="乘客姓名">{{ currentOrder.passengerName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="订单金额">
          <span class="price">¥{{ currentOrder.totalPrice || currentOrder.price || 0 }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="支付单号">{{ currentOrder.paymentNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="下单时间" :span="2">{{ currentOrder.createTime }}</el-descriptions-item>
        <el-descriptions-item label="支付时间" :span="2">{{ currentOrder.payTime || '-' }}</el-descriptions-item>
      </el-descriptions>

      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button 
          v-if="currentOrder.status === 'PAID' || currentOrder.status === 'CHECKED_IN'" 
          type="warning" 
          @click="handleRefund(currentOrder); detailVisible = false"
        >
          退款
        </el-button>
        <el-button 
          v-if="currentOrder.status === 'PENDING'" 
          type="danger" 
          @click="handleCancel(currentOrder); detailVisible = false"
        >
          取消订单
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute, useRouter, onBeforeRouteUpdate } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { routerPushSafe } from '@/utils/safeRouter'
import { adminListPageSize, optionalPositiveIntParam, parsePositiveIntId } from '@/utils/parseIds'
import { flightOrderStatusText, flightOrderStatusTagType } from '@/utils/flightOrderStatus'

const loading = ref(false)
const route = useRoute()
const router = useRouter()
const detailVisible = ref(false)
const currentOrder = ref({})

const searchForm = reactive({
  orderId: '',
  userId: '',
  flightId: '',
  status: '',
  dateRange: []
})

const pagination = reactive({
  page: 1,
  size: 20,
  total: 0
})

const orderList = ref([])

/** 从控制台待办跳转：?status=PENDING & ?startDate=&endDate= */
function applyQueryFromRoute(q = route.query) {
  if (q.status != null && String(q.status).trim() !== '') {
    searchForm.status = String(q.status).trim()
  }
  const sd = q.startDate != null ? String(q.startDate).trim() : ''
  const ed = q.endDate != null ? String(q.endDate).trim() : ''
  if (sd && ed) {
    searchForm.dateRange = [sd, ed]
  }
}

const orderStats = computed(() => {
  const stats = { pending: 0, paid: 0, completed: 0, cancelled: 0 }
  orderList.value.forEach(order => {
    const st = order.status
    if (st === 'PENDING' || st === 'CREATED') stats.pending++
    else if (st === 'PAID' || st === 'CHECKED_IN') stats.paid++
    else if (st === 'COMPLETED') stats.completed++
    else if (st === 'CANCELLED' || st === 'REFUNDED') stats.cancelled++
  })
  return stats
})

function getStatusType(status) {
  return flightOrderStatusTagType(status)
}

function getStatusText(status) {
  return flightOrderStatusText(status)
}

function displayPassengerName(row) {
  if (!row) return '-'
  const v = row.passengerName ?? row.passenger_name ?? row.passengername
  return v != null && String(v).trim() !== '' ? v : '-'
}

/** 计划到达时间展示（与完结批处理锚点 t_flight.arrive_time 一致） */
function formatPlanDateTime(v) {
  if (v == null || v === '') return '-'
  const s = String(v).trim().replace('T', ' ')
  return s.length >= 16 ? s.slice(0, 16) : s
}

async function loadOrders() {
  loading.value = true
  try {
    const { page, size } = adminListPageSize(pagination.page, pagination.size)
    const params = {
      page,
      size,
      orderId: optionalPositiveIntParam(searchForm.orderId),
      userId: optionalPositiveIntParam(searchForm.userId),
      flightId: optionalPositiveIntParam(searchForm.flightId),
      status: searchForm.status || undefined
    }
    if (searchForm.dateRange && searchForm.dateRange.length === 2) {
      params.startDate = searchForm.dateRange[0]
      params.endDate = searchForm.dateRange[1]
    }

    const res = await adminApi.getOrders(params)
    const { rows, total } = parseAdminPagedPayload(res?.data, params.page, params.size)
    orderList.value = rows
    pagination.total = total
  } catch (error) {
    console.error('加载订单列表失败:', error)
    // 模拟数据
    orderList.value = [
      { id: 10001, userId: 1, username: 'user1', flightId: 1, flightNo: 'CA1234', arriveTime: '2024-01-15 14:30:00', seatNo: '12A', passengerName: '张三', price: 1280, status: 'PAID', paymentNo: 'PAY2024011510001', createTime: '2024-01-15 10:30:00', payTime: '2024-01-15 10:35:00' },
      { id: 10002, userId: 2, username: 'user2', flightId: 2, flightNo: 'MU5678', arriveTime: '2024-01-16 12:00:00', seatNo: '8B', passengerName: '李四', price: 980, status: 'PENDING', createTime: '2024-01-15 09:15:00' },
      { id: 10003, userId: 3, username: 'user3', flightId: 1, flightNo: 'CA1234', arriveTime: '2024-01-14 13:20:00', seatNo: '15C', passengerName: '王五', price: 1280, status: 'COMPLETED', paymentNo: 'PAY2024011410003', createTime: '2024-01-14 16:45:00', payTime: '2024-01-14 16:50:00' },
      { id: 10004, userId: 1, username: 'user1', flightId: 3, flightNo: 'CZ9012', arriveTime: '2024-01-14 11:50:00', seatNo: '20A', passengerName: '张三', price: 1580, status: 'CANCELLED', createTime: '2024-01-13 11:00:00' },
      { id: 10005, userId: 4, username: 'user4', flightId: 2, flightNo: 'MU5678', arriveTime: '2024-01-12 16:10:00', seatNo: '10D', passengerName: '赵六', price: 980, status: 'REFUNDED', paymentNo: 'PAY2024011210005', createTime: '2024-01-12 14:20:00', payTime: '2024-01-12 14:25:00' }
    ]
    pagination.total = 5
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  loadOrders()
}

function resetSearch() {
  Object.assign(searchForm, {
    orderId: '',
    userId: '',
    flightId: '',
    status: '',
    dateRange: []
  })
  handleSearch()
}

function handleSizeChange(size) {
  pagination.size = size
  loadOrders()
}

function handlePageChange(page) {
  pagination.page = page
  loadOrders()
}

function viewOrderDetail(row) {
  const oid = parsePositiveIntId(row.id)
  if (oid == null) {
    ElMessage.error('订单ID无效')
    return
  }
  void routerPushSafe(router, `/admin/orders/${oid}`)
}

function viewUserDetail(userId) {
  ElMessage.info(`查看用户 ${userId} 详情（可跳转到用户管理页）`)
}

async function handleRefund(row) {
  const oid = parsePositiveIntId(row.id)
  if (oid == null) {
    ElMessage.error('订单ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定要退款订单 ${oid} 吗？退款金额：¥${row.totalPrice || row.price}`,
      '退款确认',
      { type: 'warning' }
    )
    await adminApi.refundOrder(oid)
    ElMessage.success('退款成功')
    loadOrders()
  } catch (error) {
    if (error !== 'cancel') {
      console.error('退款失败:', error)
      ElMessage.error(error.message || '退款失败')
    }
  }
}

async function handleCancel(row) {
  const oid = parsePositiveIntId(row.id)
  if (oid == null) {
    ElMessage.error('订单ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定要取消订单 ${oid} 吗？`,
      '取消订单确认',
      { type: 'warning' }
    )
    await adminApi.cancelOrder(oid)
    ElMessage.success('订单已取消')
    loadOrders()
  } catch (error) {
    if (error !== 'cancel') {
      console.error('取消订单失败:', error)
      ElMessage.error(error.message || '取消订单失败')
    }
  }
}

async function handleExport() {
  try {
    const params = {
      userId: optionalPositiveIntParam(searchForm.userId),
      flightId: optionalPositiveIntParam(searchForm.flightId),
      status: searchForm.status || undefined
    }
    if (searchForm.dateRange && searchForm.dateRange.length === 2) {
      params.startDate = searchForm.dateRange[0]
      params.endDate = searchForm.dateRange[1]
    }
    const blob = await adminApi.exportOrders(params)
    downloadBlob(blob, `机票订单列表_${Date.now()}.xlsx`)
    ElMessage.success('导出成功')
  } catch (error) {
    console.error('导出订单失败:', error)
    ElMessage.error(error.message || '导出失败')
  }
}

function downloadBlob(blobData, filename) {
  const url = window.URL.createObjectURL(blobData)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  window.URL.revokeObjectURL(url)
}

onMounted(() => {
  applyQueryFromRoute()
  loadOrders()
})

onBeforeRouteUpdate(to => {
  if (to.name !== 'AdminOrders') return
  applyQueryFromRoute(to.query)
  pagination.page = 1
  loadOrders()
})
</script>

<style scoped>
.order-manage-page {
  max-width: 100%;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.header-actions {
  display: flex;
  gap: 10px;
}

.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 20px;
  font-weight: 600;
  color: #303133;
  margin: 0;
}

.filter-card {
  margin-bottom: 20px;
}

.op-log-tip {
  margin-bottom: 14px;
}

.stats-row {
  margin-bottom: 20px;
}

.mini-stat {
  background: #fff;
  border-radius: 8px;
  padding: 16px;
  text-align: center;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  border-left: 4px solid #409eff;
}

.mini-stat.pending {
  border-left-color: #e6a23c;
}

.mini-stat.paid {
  border-left-color: #409eff;
}

.mini-stat.completed {
  border-left-color: #67c23a;
}

.mini-stat.cancelled {
  border-left-color: #909399;
}

.mini-stat-value {
  font-size: 28px;
  font-weight: 700;
  color: #303133;
}

.mini-stat-label {
  font-size: 13px;
  color: #909399;
  margin-top: 4px;
}

.table-card {
  margin-bottom: 20px;
}

.flight-info {
  display: flex;
  flex-direction: column;
}

.flight-no {
  font-weight: 600;
  color: #409eff;
}

.price {
  color: #f56c6c;
  font-weight: 500;
}

.pagination-wrapper {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}
</style>
