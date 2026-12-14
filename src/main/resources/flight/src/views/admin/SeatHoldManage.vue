<template>
  <div class="admin-page">
    <div class="page-header"><h2 class="page-title"><el-icon><Lock /></el-icon>锁座管理</h2></div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="航班ID"><el-input v-model="searchForm.flightId" clearable /></el-form-item>
        <el-form-item label="座位号"><el-input v-model="searchForm.seatNo" clearable /></el-form-item>
        <el-form-item label="状态">
          <el-select v-model="searchForm.status" clearable placeholder="全部状态" style="width: 140px">
            <el-option label="锁座中" value="HELD" />
            <el-option label="已确认" value="CONFIRMED" />
            <el-option label="已释放" value="RELEASED" />
            <el-option label="已过期" value="EXPIRED" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="loadData">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="holdId" label="锁座ID" min-width="220" />
        <el-table-column prop="userId" label="用户ID" width="90" />
        <el-table-column prop="flightId" label="航班ID" width="90" />
        <el-table-column prop="seatNo" label="座位号" width="90" />
        <el-table-column prop="status" label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="seatHoldStatusTagType(row.status)">{{ seatHoldStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="expireTime" label="过期时间" width="180" />
        <el-table-column prop="orderId" label="关联订单" width="100" />
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="danger" plain :disabled="!canRelease(row.status)" @click="release(row)">释放</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next, jumper" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, optionalPositiveIntParam } from '@/utils/parseIds'
const loading = ref(false), list = ref([]), page = ref(1), size = ref(20), total = ref(0)
const searchForm = reactive({ flightId: '', seatNo: '', status: '' })
function seatHoldStatusLabel(status) {
  const map = {
    HELD: '锁座中',
    CONFIRMED: '已确认',
    RELEASED: '已释放',
    EXPIRED: '已过期'
  }
  return map[status] || status || '-'
}
function seatHoldStatusTagType(status) {
  const map = {
    HELD: 'warning',
    CONFIRMED: 'success',
    RELEASED: 'info',
    EXPIRED: 'danger'
  }
  return map[status] || 'info'
}
function canRelease(status) {
  return status === 'HELD' || status === 'CONFIRMED'
}
async function loadData(){
  loading.value=true
  try{
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getSeatHolds({
      page: p,
      size: s,
      flightId: optionalPositiveIntParam(searchForm.flightId),
      seatNo: searchForm.seatNo?.trim() || undefined,
      status: searchForm.status || undefined
    })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '锁座数据暂不可用')
  } finally{
    loading.value=false
  }
}
async function release(row) {
  try {
    await ElMessageBox.confirm(
      `确认释放锁座「${row.holdId}」？航班 ${row.flightId} 座位 ${row.seatNo} 将恢复可售/可抢状态，请确认不会影响在办订单。`,
      '释放锁座确认',
      { type: 'warning', confirmButtonText: '确认释放', cancelButtonText: '取消' }
    )
    await adminApi.releaseSeatHold(row.holdId)
    ElMessage.success('已释放')
    loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e.message || '释放失败')
  }
}
onMounted(loadData)
</script>

<style scoped>.admin-page{max-width:100%}.page-header{margin-bottom:20px}.page-title{display:flex;align-items:center;gap:8px;margin:0}.filter-card{margin-bottom:20px}.pager{margin-top:16px;display:flex;justify-content:flex-end}</style>

