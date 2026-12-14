<template>
  <div class="admin-page">
    <div class="page-header"><h2 class="page-title"><el-icon><CreditCard /></el-icon>支付记录管理</h2></div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="支付单号"><el-input v-model="searchForm.payNo" clearable /></el-form-item>
        <el-form-item label="订单类型"><el-select v-model="searchForm.orderType" clearable style="width:140px"><el-option label="机票" value="FLIGHT" /><el-option label="酒店" value="HOTEL" /><el-option label="套餐" value="PACKAGE" /></el-select></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="searchForm.payStatus" clearable style="width:140px">
            <el-option label="待支付" value="PENDING" />
            <el-option label="支付成功" value="SUCCESS" />
            <el-option label="支付失败" value="FAIL" />
            <el-option label="已退款" value="REFUNDED" />
          </el-select>
        </el-form-item>
        <el-form-item label="记录日期">
          <el-date-picker
            v-model="recordDateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始"
            end-placeholder="结束"
            value-format="YYYY-MM-DD"
            clearable
            style="width: 260px"
            @change="onRecordDateChange"
          />
        </el-form-item>
        <el-form-item><el-button type="primary" @click="loadData">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="支付ID" width="100" />
        <el-table-column prop="payNo" label="支付单号" min-width="180" />
        <el-table-column prop="orderType" label="订单类型" width="120">
          <template #default="{ row }">{{ orderTypeLabel(row.orderType) }}</template>
        </el-table-column>
        <el-table-column prop="orderId" label="关联订单" width="120" />
        <el-table-column prop="payAmount" label="支付金额" width="120" />
        <el-table-column prop="payType" label="支付方式" width="100">
          <template #default="{ row }">{{ payTypeLabel(row.payType) }}</template>
        </el-table-column>
        <el-table-column prop="payStatus" label="支付状态" width="100">
          <template #default="{ row }">{{ payStatusLabel(row.payStatus) }}</template>
        </el-table-column>
        <el-table-column prop="payTime" label="支付时间" width="180" />
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next, jumper" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { useRoute, onBeforeRouteUpdate } from 'vue-router'
import { ElMessage } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize } from '@/utils/parseIds'

const route = useRoute()
const loading = ref(false)
const list = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const searchForm = reactive({
  payNo: '',
  orderType: '',
  payStatus: '',
  recordDateStart: '',
  recordDateEnd: ''
})
const recordDateRange = ref([])

function orderTypeLabel(v) {
  if (v === 'FLIGHT') return '机票'
  if (v === 'HOTEL') return '酒店'
  if (v === 'PACKAGE') return '套餐'
  return v || '-'
}
function payTypeLabel(v) {
  if (v === 'ALIPAY') return '支付宝'
  if (v === 'WECHAT') return '微信支付'
  if (v === 'UNIONPAY') return '银联'
  return v || '-'
}
function payStatusLabel(v) {
  if (v === 'PENDING') return '待支付'
  if (v === 'SUCCESS') return '支付成功'
  if (v === 'FAIL') return '支付失败'
  if (v === 'REFUNDED') return '已退款'
  return v || '-'
}

function onRecordDateChange(val) {
  if (Array.isArray(val) && val.length === 2) {
    searchForm.recordDateStart = val[0]
    searchForm.recordDateEnd = val[1]
  } else {
    searchForm.recordDateStart = ''
    searchForm.recordDateEnd = ''
  }
}

function applyQueryFromRoute(q = route.query) {
  if (q.payStatus != null && String(q.payStatus).trim() !== '') {
    searchForm.payStatus = String(q.payStatus).trim()
  }
  const rs = q.recordDateStart != null ? String(q.recordDateStart).trim() : ''
  const re = q.recordDateEnd != null ? String(q.recordDateEnd).trim() : ''
  if (rs && re) {
    searchForm.recordDateStart = rs
    searchForm.recordDateEnd = re
    recordDateRange.value = [rs, re]
  }
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getPayments({ page: p, size: s, ...searchForm })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '支付记录暂不可用')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  applyQueryFromRoute()
  loadData()
})

onBeforeRouteUpdate(to => {
  if (to.name !== 'AdminPayments') return
  applyQueryFromRoute(to.query)
  page.value = 1
  loadData()
})
</script>

<style scoped>
.admin-page {
  max-width: 100%;
}
.page-header {
  margin-bottom: 20px;
}
.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
}
.filter-card {
  margin-bottom: 20px;
}
.pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
