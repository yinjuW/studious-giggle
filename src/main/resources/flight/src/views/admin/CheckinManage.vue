<template>
  <div class="admin-page">
    <div class="page-header"><h2 class="page-title"><el-icon><Checked /></el-icon>值机管理</h2></div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="订单号"><el-input v-model="searchForm.orderId" clearable /></el-form-item>
        <el-form-item label="乘客"><el-input v-model="searchForm.passengerName" clearable /></el-form-item>
        <el-form-item label="座位号"><el-input v-model="searchForm.seatNo" clearable /></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="searchForm.status" clearable style="width: 140px">
            <el-option label="已值机" value="CHECKED_IN" />
            <el-option label="已取消" value="CANCELLED" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="loadData">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="值机ID" width="90" />
        <el-table-column prop="orderId" label="订单ID" width="100" />
        <el-table-column prop="passengerName" label="乘客" width="120" />
        <el-table-column prop="seatNo" label="座位号" width="100" />
        <el-table-column prop="status" label="状态" width="120">
          <template #default="{ row }">{{ checkinStatusLabel(row.status) }}</template>
        </el-table-column>
        <el-table-column prop="checkinTime" label="值机时间" width="180" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link size="small" @click="goOrderDetail(row.orderId)">订单详情</el-button>
            <el-button
              v-if="row.status === 'CHECKED_IN'"
              type="danger"
              link
              size="small"
              @click="handleCancelCheckin(row)"
            >
              取消值机
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next, jumper" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, optionalPositiveIntParam, parsePositiveIntId } from '@/utils/parseIds'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()
const loading = ref(false), list = ref([]), page = ref(1), size = ref(20), total = ref(0)
const searchForm = reactive({ orderId: '', passengerName: '', seatNo: '', status: '' })
function checkinStatusLabel(status){
  if (status === 'CHECKED_IN') return '已值机'
  if (status === 'CANCELLED') return '已取消'
  return status || '-'
}

function goOrderDetail(orderId) {
  const oid = parsePositiveIntId(orderId)
  if (oid == null) {
    ElMessage.warning('订单 ID 无效')
    return
  }
  void routerPushSafe(router, `/admin/orders/${oid}`)
}

async function handleCancelCheckin(row) {
  const cid = parsePositiveIntId(row.id)
  if (cid == null) {
    ElMessage.error('值机 ID 无效')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定取消值机记录 ${cid}（订单 ${row.orderId}、乘客 ${row.passengerName || '-'}）？`,
      '取消值机',
      { type: 'warning' }
    )
    await adminApi.cancelCheckin(cid)
    ElMessage.success('已取消值机')
    await loadData()
  } catch (e) {
    if (e !== 'cancel') {
      ElMessage.error(e?.message || e?.msg || '取消失败')
    }
  }
}

async function loadData(){
  loading.value=true
  try{
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getCheckins({
      page: p,
      size: s,
      orderId: optionalPositiveIntParam(searchForm.orderId),
      passengerName: searchForm.passengerName?.trim() || undefined,
      seatNo: searchForm.seatNo?.trim() || undefined,
      status: searchForm.status || undefined
    })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '值机数据暂不可用')
  } finally{
    loading.value=false
  }
}
onMounted(loadData)
</script>

<style scoped>.admin-page{max-width:100%}.page-header{margin-bottom:20px}.page-title{display:flex;align-items:center;gap:8px;margin:0}.filter-card{margin-bottom:20px}.pager{margin-top:16px;display:flex;justify-content:flex-end}</style>

