<template>
  <div class="dashboard-page">
    <div class="page-header">
      <div class="toolbar-row">
        <el-select v-model="timeRangePreset" style="width: 180px" @change="handleTimePresetChange">
          <el-option label="近 7 天" value="7d" />
          <el-option label="近 30 天" value="30d" />
          <el-option label="本月" value="month" />
          <el-option label="上月" value="lastMonth" />
          <el-option label="自定义时间" value="custom" />
        </el-select>
        <el-date-picker
          v-if="timeRangePreset === 'custom'"
          v-model="customDateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          @change="refreshAll"
        />
        <el-button type="primary" :loading="loading || trendLoading || ordersLoading" @click="refreshAll">刷新数据</el-button>
        <el-button plain @click="handleExportReport">导出报表</el-button>
        <el-tag type="danger" effect="light" class="filter-tag">{{ activeFilterLabel }}</el-tag>
      </div>
    </div>

    <el-row :gutter="16" class="stats-row">
      <el-col v-for="card in statCards" :key="card.key" :xs="24" :sm="12" :md="6">
        <div class="stat-card">
          <el-skeleton v-if="loading" animated :rows="2" style="width: 100%" />
          <template v-else>
          <div class="stat-icon">
            <el-icon :size="30"><component :is="card.icon" /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">{{ card.key === 'totalRevenue' ? formatMoney(stats[card.key]) : stats[card.key] || 0 }}</div>
            <div class="stat-label">{{ card.label }}</div>
            <div class="stat-trend">{{ card.trendPrefix }} <span :class="card.trendClass">{{ card.trendValue() }}</span></div>
          </div>
          </template>
        </div>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="stats-row">
      <el-col :xs="24" :lg="16">
        <el-card class="dashboard-card" v-loading="trendLoading">
          <template #header>
            <div class="card-header">
              <span>{{ trendTitle }}</span>
            </div>
          </template>
          <div v-if="chartLoadError" class="chart-state">
            <el-empty description="趋势图数据加载失败" :image-size="72" />
            <el-button type="primary" plain @click="loadTrends">重试</el-button>
          </div>
          <div v-else ref="orderTrendRef" class="chart-box chart-box-trend"></div>
        </el-card>
      </el-col>
      <el-col :xs="24" :lg="8">
        <el-card class="dashboard-card" v-loading="trendLoading">
          <template #header>
            <div class="card-header">
              <span>航班销量 Top 5</span>
            </div>
          </template>
          <div v-if="chartLoadError" class="chart-state">
            <el-empty description="Top5 数据加载失败" :image-size="72" />
            <el-button type="primary" plain @click="loadTrends">重试</el-button>
          </div>
          <div v-else ref="flightSalesRef" class="chart-box chart-box-small"></div>
        </el-card>
      </el-col>
    </el-row>

    <div class="stat-mini-row" role="list" aria-label="控制台待办快捷入口">
      <div
        class="stat-card-mini stat-card-mini--clickable"
        role="button"
        tabindex="0"
        title="查看今日创建的订单"
        @click="goOrdersToday"
        @keydown.enter.prevent="goOrdersToday"
      >
        <div class="mini-label">今日新增订单</div>
        <div class="mini-value">{{ stats.todayOrders || 0 }}</div>
        <div class="mini-hint">点击进入订单管理</div>
      </div>
      <div
        class="stat-card-mini stat-card-mini--clickable"
        role="button"
        tabindex="0"
        title="查看今日注册用户"
        @click="goUsersToday"
        @keydown.enter.prevent="goUsersToday"
      >
        <div class="mini-label">今日新增用户</div>
        <div class="mini-value">{{ stats.todayUsers || 0 }}</div>
        <div class="mini-hint">点击进入用户管理</div>
      </div>
      <div
        class="stat-card-mini stat-card-mini--clickable"
        role="button"
        tabindex="0"
        title="待候补队列"
        @click="goWaitlistPending"
        @keydown.enter.prevent="goWaitlistPending"
      >
        <div class="mini-label">待处理候补</div>
        <div class="mini-value warning">{{ stats.pendingWaitlists || 0 }}</div>
        <div class="mini-hint">点击进入候补管理</div>
      </div>
      <div
        class="stat-card-mini stat-card-mini--clickable"
        role="button"
        tabindex="0"
        title="待支付机票订单"
        @click="goOrdersPending"
        @keydown.enter.prevent="goOrdersPending"
      >
        <div class="mini-label">待支付订单</div>
        <div class="mini-value warning">{{ stats.pendingPayments || 0 }}</div>
        <div class="mini-hint">点击进入订单管理</div>
      </div>
      <div
        class="stat-card-mini stat-card-mini--clickable"
        role="button"
        tabindex="0"
        title="今日支付失败记录"
        @click="goPaymentsFailToday"
        @keydown.enter.prevent="goPaymentsFailToday"
      >
        <div class="mini-label">今日支付失败</div>
        <div class="mini-value danger">{{ stats.todayFailedPayments || 0 }}</div>
        <div class="mini-hint">点击进入支付记录</div>
      </div>
    </div>

    <el-row :gutter="16">
      <el-col :xs="24" :lg="8">
        <el-card class="dashboard-card" v-loading="loading">
          <template #header>
            <div class="card-header">
              <span>订单状态分布</span>
            </div>
          </template>
          <div v-if="statsLoadError" class="chart-state">
            <el-empty description="状态分布加载失败" :image-size="72" />
            <el-button type="primary" plain @click="loadStats">重试</el-button>
          </div>
          <div v-else ref="orderStatusRef" class="chart-box chart-box-small"></div>
        </el-card>
      </el-col>
      <el-col :xs="24" :lg="16">
        <el-card class="dashboard-card">
          <template #header>
            <div class="card-header">
              <span>快捷操作</span>
            </div>
          </template>
          <div class="quick-actions">
            <el-button type="primary" @click="goTo('/admin/flights')"><el-icon><Airplane /></el-icon>航班管理</el-button>
            <el-button type="primary" plain @click="goTo('/admin/users')"><el-icon><User /></el-icon>用户管理</el-button>
            <el-button type="primary" plain @click="goTo('/admin/orders')"><el-icon><Tickets /></el-icon>订单管理</el-button>
            <el-button type="primary" plain @click="goTo('/admin/waitlist')"><el-icon><List /></el-icon>候补管理</el-button>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card class="dashboard-card recent-orders">
      <template #header>
        <div class="card-header">
          <span>最近订单</span>
          <el-button type="primary" link @click="goTo('/admin/orders')">查看全部<el-icon><ArrowRight /></el-icon></el-button>
        </div>
      </template>
      <div v-if="ordersLoadError" class="chart-state">
        <el-empty description="最近订单加载失败" :image-size="72" />
        <el-button type="primary" plain @click="loadRecentOrders">重试</el-button>
      </div>
      <el-table v-else :data="recentOrders" stripe v-loading="ordersLoading">
        <el-table-column prop="id" label="订单ID" width="100" />
        <el-table-column prop="userId" label="用户ID" width="100" />
        <el-table-column prop="flightId" label="航班ID" width="100" />
        <el-table-column prop="seatNo" label="座位号" width="100" />
        <el-table-column prop="totalPrice" label="金额" width="120">
          <template #default="{ row }">
            <span class="price">{{ formatMoney(row.totalPrice || row.price || 0) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="getOrderStatusType(row.status)">{{ getOrderStatusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" min-width="180" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { adminApi } from '@/api'
import { ElMessage } from 'element-plus'
import { routerPushSafe } from '@/utils/safeRouter'
import { flightOrderStatusText, flightOrderStatusTagType } from '@/utils/flightOrderStatus'

const router = useRouter()
const loading = ref(false)
const ordersLoading = ref(false)
const trendLoading = ref(false)
const statsLoadError = ref(false)
const chartLoadError = ref(false)
const ordersLoadError = ref(false)
const timeRangePreset = ref('7d')
const customDateRange = ref([])
const orderTrendRef = ref(null)
const flightSalesRef = ref(null)
const orderStatusRef = ref(null)
let orderTrendChart = null
let flightSalesChart = null
let orderStatusChart = null
let echartsCore = null

const stats = reactive({
  totalFlights: 0,
  totalUsers: 0,
  totalOrders: 0,
  totalRevenue: 0,
  todayOrders: 0,
  todayUsers: 0,
  pendingWaitlists: 0,
  pendingPayments: 0,
  todayFailedPayments: 0,
  orderStatusCounts: {}
})

const statCards = computed(() => [
  {
    key: 'totalFlights',
    label: '航班总数',
    icon: 'Airplane',
    trendPrefix: '较昨日',
    trendClass: 'up',
    trendValue: () => `+${stats.todayOrders || 0}`
  },
  {
    key: 'totalUsers',
    label: '注册用户',
    icon: 'User',
    trendPrefix: '今日新增',
    trendClass: 'up',
    trendValue: () => `+${stats.todayUsers || 0}`
  },
  {
    key: 'totalOrders',
    label: '订单总数',
    icon: 'Tickets',
    trendPrefix: '待支付',
    trendClass: 'warn',
    trendValue: () => `${stats.pendingPayments || 0}`
  },
  {
    key: 'totalRevenue',
    label: '总收入',
    icon: 'Money',
    trendPrefix: '待处理候补',
    trendClass: 'warn',
    trendValue: () => `${stats.pendingWaitlists || 0}`
  }
])

const recentOrders = ref([])
const trendData = reactive({
  days: [],
  orderSeries: [],
  userSeries: [],
  flightSalesTop: []
})

const trendTitle = computed(() => {
  if (timeRangePreset.value === '30d') return '近 30 天订单与用户增长'
  if (timeRangePreset.value === 'month') return '本月订单与用户增长'
  if (timeRangePreset.value === 'lastMonth') return '上月订单与用户增长'
  if (timeRangePreset.value === 'custom') return '自定义时间订单与用户增长'
  return '近 7 天订单与用户增长'
})

const activeFilterLabel = computed(() => {
  if (timeRangePreset.value === '30d') return '当前筛选：近 30 天'
  if (timeRangePreset.value === 'month') return '当前筛选：本月'
  if (timeRangePreset.value === 'lastMonth') return '当前筛选：上月'
  if (timeRangePreset.value === 'custom') {
    if (Array.isArray(customDateRange.value) && customDateRange.value.length === 2) {
      return `当前筛选：${customDateRange.value[0]} 至 ${customDateRange.value[1]}`
    }
    return '当前筛选：自定义时间'
  }
  return '当前筛选：近 7 天'
})

const orderStatusList = computed(() => {
  const statusMap = stats.orderStatusCounts || {}
  return [
    { label: '已支付', count: Number(statusMap['已支付'] || 0), color: '#e31837' },
    { label: '已值机', count: Number(statusMap['已值机'] || 0), color: '#67c23a' },
    { label: '待支付', count: Number(statusMap['待支付'] || 0), color: '#f08a96' },
    { label: '已完成', count: Number(statusMap['已完成'] || 0), color: '#f5b4bc' },
    { label: '已取消', count: Number(statusMap['已取消'] || 0), color: '#8f96a3' },
    { label: '已退款', count: Number(statusMap['已退款'] || 0), color: '#f59e0b' }
  ]
})

function formatMoney(value) {
  return '¥' + Number(value || 0).toLocaleString('zh-CN', { minimumFractionDigits: 2 })
}

function getOrderStatusType(status) {
  return flightOrderStatusTagType(status)
}

function getOrderStatusText(status) {
  return flightOrderStatusText(status)
}

function goTo(path) {
  void routerPushSafe(router, path)
}

function localTodayStr() {
  const d = new Date()
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function goOrdersToday() {
  const t = localTodayStr()
  void routerPushSafe(router, { path: '/admin/orders', query: { startDate: t, endDate: t } })
}

function goUsersToday() {
  const t = localTodayStr()
  void routerPushSafe(router, { path: '/admin/users', query: { createDateStart: t, createDateEnd: t } })
}

function goWaitlistPending() {
  void routerPushSafe(router, { path: '/admin/waitlist', query: { status: 'PENDING' } })
}

function goOrdersPending() {
  void routerPushSafe(router, { path: '/admin/orders', query: { status: 'PENDING' } })
}

function goPaymentsFailToday() {
  const t = localTodayStr()
  void routerPushSafe(router, {
    path: '/admin/payments',
    query: { payStatus: 'FAIL', recordDateStart: t, recordDateEnd: t }
  })
}

function refreshAll() {
  loadStats()
  loadTrends()
  loadRecentOrders()
}

function handleTimePresetChange(val) {
  if (val !== 'custom') {
    customDateRange.value = []
    refreshAll()
  }
}

function formatDate(date) {
  const y = date.getFullYear()
  const m = `${date.getMonth() + 1}`.padStart(2, '0')
  const d = `${date.getDate()}`.padStart(2, '0')
  return `${y}-${m}-${d}`
}

function resolveExportRange() {
  const now = new Date()
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate())
  if (timeRangePreset.value === 'custom' && customDateRange.value?.length === 2) {
    return { startDate: customDateRange.value[0], endDate: customDateRange.value[1] }
  }
  if (timeRangePreset.value === '30d') {
    const start = new Date(today)
    start.setDate(start.getDate() - 29)
    return { startDate: formatDate(start), endDate: formatDate(today) }
  }
  if (timeRangePreset.value === 'month') {
    const start = new Date(today.getFullYear(), today.getMonth(), 1)
    return { startDate: formatDate(start), endDate: formatDate(today) }
  }
  if (timeRangePreset.value === 'lastMonth') {
    const start = new Date(today.getFullYear(), today.getMonth() - 1, 1)
    const end = new Date(today.getFullYear(), today.getMonth(), 0)
    return { startDate: formatDate(start), endDate: formatDate(end) }
  }
  const start = new Date(today)
  start.setDate(start.getDate() - 6)
  return { startDate: formatDate(start), endDate: formatDate(today) }
}

async function handleExportReport() {
  try {
    const blob = await adminApi.exportDashboardReport(resolveExportRange())
    const url = window.URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `控制台报表_${Date.now()}.xlsx`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    window.URL.revokeObjectURL(url)
    ElMessage.success('报表导出成功')
  } catch (e) {
    ElMessage.error(e.message || '报表导出失败')
  }
}

async function loadStats() {
  loading.value = true
  statsLoadError.value = false
  try {
    const res = await adminApi.getDashboardStats()
    if (res.data) Object.assign(stats, res.data)
  } catch {
    statsLoadError.value = true
    Object.assign(stats, {
      totalFlights: 25,
      totalUsers: 156,
      totalOrders: 389,
      totalRevenue: 128500,
      todayOrders: 12,
      todayUsers: 5,
      pendingWaitlists: 8,
      pendingPayments: 15,
      todayFailedPayments: 0,
      orderStatusCounts: {}
    })
  } finally {
    loading.value = false
    await nextTick()
    await renderCharts()
  }
}

async function loadTrends() {
  trendLoading.value = true
  chartLoadError.value = false
  try {
    const res = await adminApi.getDashboardTrends()
    const data = res.data || {}
    trendData.days = Array.isArray(data.days) ? data.days : []
    trendData.orderSeries = Array.isArray(data.orderSeries) ? data.orderSeries : []
    trendData.userSeries = Array.isArray(data.userSeries) ? data.userSeries : []
    trendData.flightSalesTop = Array.isArray(data.flightSalesTop) ? data.flightSalesTop : []
  } catch {
    chartLoadError.value = true
    trendData.days = ['04-16', '04-17', '04-18', '04-19', '04-20', '04-21', '04-22']
    trendData.orderSeries = [12, 18, 16, 20, 24, 19, 27]
    trendData.userSeries = [5, 8, 7, 9, 11, 10, 13]
    trendData.flightSalesTop = [
      { flightNo: 'CA1234', sales: 38 },
      { flightNo: 'MU5678', sales: 31 },
      { flightNo: 'CZ9012', sales: 27 },
      { flightNo: 'HU3344', sales: 19 },
      { flightNo: 'ZH2020', sales: 16 }
    ]
  } finally {
    trendLoading.value = false
    await nextTick()
    await renderCharts()
  }
}

async function ensureEcharts() {
  if (echartsCore) return echartsCore
  const [{ init, use, graphic }, { LineChart, BarChart, PieChart }, { GridComponent, TooltipComponent, LegendComponent }, { CanvasRenderer }] = await Promise.all([
    import('echarts/core'),
    import('echarts/charts'),
    import('echarts/components'),
    import('echarts/renderers')
  ])
  use([LineChart, BarChart, PieChart, GridComponent, TooltipComponent, LegendComponent, CanvasRenderer])
  echartsCore = { init, graphic }
  return echartsCore
}

async function renderCharts() {
  const echarts = await ensureEcharts()
  const safeDays = trendData.days.length ? trendData.days : Array.from({ length: 7 }, (_, i) => `D${i + 1}`)
  const dayCount = Math.max(safeDays.length, 7)
  const orders = Array.from({ length: dayCount }, (_, i) => Number(trendData.orderSeries[i] || 0))
  const users = Array.from({ length: dayCount }, (_, i) => Number(trendData.userSeries[i] || 0))

  if (orderTrendRef.value) {
    orderTrendChart = orderTrendChart || echarts.init(orderTrendRef.value)
    orderTrendChart.setOption({
      color: ['#e31837', '#4b5563'],
      tooltip: { trigger: 'axis', backgroundColor: 'rgba(17,24,39,0.9)', borderWidth: 0, textStyle: { color: '#fff' } },
      legend: { data: ['每日订单量', '每日新增用户'], top: 0 },
      grid: { left: 36, right: 36, top: 42, bottom: 24, containLabel: true },
      xAxis: { type: 'category', data: safeDays, axisTick: { show: false }, axisLine: { lineStyle: { color: '#d1d5db' } } },
      yAxis: [
        { type: 'value', name: '订单量', minInterval: 1, splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } } },
        { type: 'value', name: '新增用户', minInterval: 1, splitLine: { show: false } }
      ],
      series: [
        { name: '每日订单量', type: 'bar', barMaxWidth: 22, data: orders, itemStyle: { borderRadius: [6, 6, 0, 0] } },
        { name: '每日新增用户', type: 'line', yAxisIndex: 1, smooth: true, symbol: 'circle', symbolSize: 8, data: users }
      ],
      graphic: orders.every(v => v === 0) && users.every(v => v === 0)
        ? [{ type: 'text', left: 'center', top: 'middle', style: { text: '暂无趋势数据', fill: '#9ca3af', fontSize: 14 } }]
        : []
    })
  }

  if (flightSalesRef.value) {
    flightSalesChart = flightSalesChart || echarts.init(flightSalesRef.value)
    const sorted = [...trendData.flightSalesTop].map(item => ({ flightNo: item.flightNo || '-', sales: Number(item.sales || 0) }))
      .sort((a, b) => b.sales - a.sales).slice(0, 5)
    const labels = sorted.map(item => item.flightNo)
    const values = sorted.map(item => item.sales)
    const total = values.reduce((s, c) => s + c, 0) || 1
    flightSalesChart.setOption({
      tooltip: { trigger: 'item', formatter: ({ name, value }) => `${name}<br/>销量：${value}<br/>占比：${((value / total) * 100).toFixed(1)}%` },
      grid: { left: 24, right: 20, top: 16, bottom: 8, containLabel: true },
      xAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { type: 'dashed', color: '#e5e7eb' } } },
      yAxis: { type: 'category', inverse: true, data: labels },
      series: [{
        type: 'bar',
        data: values,
        barWidth: 16,
        label: { show: true, position: 'right', color: '#374151' },
        itemStyle: {
          borderRadius: [0, 6, 6, 0],
          color: params => (params.dataIndex === 0 ? '#e31837' : params.dataIndex === 1 ? '#e64a60' : '#eb6f80')
        }
      }],
      graphic: values.length === 0 ? [{ type: 'text', left: 'center', top: 'middle', style: { text: '暂无销量数据', fill: '#9ca3af', fontSize: 14 } }] : []
    })
    flightSalesChart.off('click')
    flightSalesChart.on('click', params => {
      const flightNo = labels[params.dataIndex]
      if (flightNo) void routerPushSafe(router, { path: '/admin/flights', query: { flightNo } })
    })
  }

  if (orderStatusRef.value) {
    orderStatusChart = orderStatusChart || echarts.init(orderStatusRef.value)
    const pieData = orderStatusList.value.filter(item => item.count > 0).map(item => ({
      name: item.label,
      value: item.count,
      itemStyle: { color: item.color }
    }))
    orderStatusChart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}<br/>数量：{c}<br/>占比：{d}%' },
      legend: { bottom: 0, icon: 'circle', textStyle: { color: '#4b5563' } },
      series: [{
        type: 'pie',
        radius: ['48%', '72%'],
        center: ['50%', '42%'],
        label: { show: true, formatter: '{b}\n{c} ({d}%)' },
        labelLine: { length: 10, length2: 8 },
        data: pieData
      }],
      graphic: [
        { type: 'text', left: 'center', top: '33%', style: { text: '订单总数', fill: '#6b7280', fontSize: 12 } },
        { type: 'text', left: 'center', top: '40%', style: { text: String(stats.totalOrders || 0), fill: '#111827', fontSize: 24, fontWeight: 700 } },
        ...(pieData.length === 0 ? [{ type: 'text', left: 'center', top: '58%', style: { text: '暂无数据', fill: '#9ca3af', fontSize: 13 } }] : [])
      ]
    })
    orderStatusChart.off('click')
    orderStatusChart.on('click', params => {
      const map = { 待支付: 'PENDING', 已支付: 'PAID', 已值机: 'CHECKED_IN', 已完成: 'COMPLETED', 已取消: 'CANCELLED', 已退款: 'REFUNDED' }
      void routerPushSafe(router, { path: '/admin/orders', query: { status: map[params.name] || '' } })
    })
  }
}

function handleResize() {
  orderTrendChart?.resize()
  flightSalesChart?.resize()
  orderStatusChart?.resize()
}

async function loadRecentOrders() {
  ordersLoading.value = true
  ordersLoadError.value = false
  try {
    const res = await adminApi.getOrders({ page: 1, size: 5 })
    recentOrders.value = Array.isArray(res.data) ? res.data : (res.data?.list || [])
  } catch {
    ordersLoadError.value = true
    recentOrders.value = [
      { id: 10001, userId: 1, flightId: 1, seatNo: '12A', price: 1280, status: 'PAID', createTime: '2024-01-15 10:30:00' },
      { id: 10002, userId: 2, flightId: 2, seatNo: '8B', price: 980, status: 'PENDING', createTime: '2024-01-15 09:15:00' },
      { id: 10003, userId: 3, flightId: 1, seatNo: '15C', price: 1280, status: 'COMPLETED', createTime: '2024-01-14 16:45:00' }
    ]
  } finally {
    ordersLoading.value = false
  }
}

onMounted(() => {
  refreshAll()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  orderTrendChart?.dispose()
  flightSalesChart?.dispose()
  orderStatusChart?.dispose()
})
</script>

<style scoped>
.dashboard-page {
  max-width: 100%;
}

.page-header {
  margin-bottom: 16px;
}

.toolbar-row {
  margin-top: 0;
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}

.filter-tag {
  max-width: 100%;
}

.stats-row {
  margin-bottom: 16px;
}

.stat-card {
  background: #fff;
  border-radius: 8px;
  border: 1px solid #ebeef5;
  padding: 20px;
  display: flex;
  align-items: center;
  gap: 16px;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.05);
  transition: box-shadow 0.2s ease, transform 0.2s ease;
  margin-bottom: 12px;
}

.stat-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgba(15, 23, 42, 0.08);
}

.stat-icon {
  width: 58px;
  height: 58px;
  background: #fff1f2;
  border: 1px solid #ffe4e8;
  border-radius: 10px;
  color: #e31837;
  display: flex;
  align-items: center;
  justify-content: center;
}

.stat-content {
  flex: 1;
}

.stat-value {
  font-size: 30px;
  font-weight: 800;
  line-height: 1.2;
  color: #111827;
}

.stat-label {
  font-size: 14px;
  color: #9ca3af;
  margin-top: 4px;
}

.stat-trend {
  margin-top: 6px;
  font-size: 12px;
  color: #6b7280;
}

.stat-trend .up {
  color: #e31837;
  font-weight: 700;
}

.stat-trend .warn {
  color: #f59e0b;
  font-weight: 700;
}

.stat-mini-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.stat-card-mini {
  background: #fff;
  border-radius: 8px;
  padding: 16px 20px;
  border: 1px solid #ebeef5;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
  flex: 1 1 160px;
  min-width: 140px;
  max-width: 100%;
}

.stat-card-mini--clickable {
  cursor: pointer;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.stat-card-mini--clickable:hover {
  border-color: #fca5a5;
  box-shadow: 0 4px 14px rgba(227, 24, 55, 0.12);
}

.stat-card-mini--clickable:focus-visible {
  outline: 2px solid #e31837;
  outline-offset: 2px;
}

.mini-hint {
  margin-top: 6px;
  font-size: 11px;
  color: #94a3b8;
}

.mini-value.danger {
  color: #dc2626;
}

.mini-label {
  font-size: 13px;
  color: #909399;
  margin-bottom: 8px;
}

.mini-value {
  font-size: 24px;
  font-weight: 700;
  color: #303133;
}

.mini-value.warning {
  color: #f59e0b;
}

.dashboard-card {
  margin-bottom: 16px;
  border-radius: 8px;
}

.dashboard-card :deep(.el-card__header) {
  border-bottom: 1px solid #f1f5f9;
}

.chart-box {
  height: 280px;
}

.chart-state {
  min-height: 240px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 6px;
}

.chart-box-trend {
  aspect-ratio: 16 / 6;
  max-height: 280px;
}

.chart-box-small {
  height: 280px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 700;
  color: #333;
}

.quick-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.quick-actions .el-button {
  flex: 1;
  min-width: 120px;
}

.recent-orders {
  margin-top: 0;
}

.price {
  color: #e31837;
  font-weight: 600;
}
</style>
