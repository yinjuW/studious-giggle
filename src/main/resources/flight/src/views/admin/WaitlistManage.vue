<template>
  <div class="admin-page">
    <div class="page-header"><h2 class="page-title"><el-icon><List /></el-icon>候补管理</h2></div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="航班ID"><el-input v-model="searchForm.flightId" clearable /></el-form-item>
        <el-form-item label="用户ID"><el-input v-model="searchForm.userId" clearable /></el-form-item>
        <el-form-item label="状态"><el-select v-model="searchForm.status" clearable style="width:120px"><el-option label="待候补" value="PENDING" /><el-option label="候补成功" value="SUCCESS" /><el-option label="已取消" value="CANCELLED" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" @click="loadData">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="候补ID" width="100" />
        <el-table-column prop="userId" label="用户ID" width="100" />
        <el-table-column prop="username" label="用户名" width="120" />
        <el-table-column prop="flightId" label="航班ID" width="100" />
        <el-table-column prop="priority" label="优先级" width="100" />
        <el-table-column prop="status" label="状态" width="110">
          <template #default="{ row }">{{ waitlistStatusLabel(row.status) }}</template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button size="small" type="primary" plain @click="promote(row)" :disabled="row.status !== 'PENDING'">晋升</el-button>
            <el-button size="small" type="danger" plain @click="cancelRow(row)" :disabled="row.status !== 'PENDING'">取消</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next, jumper" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { useRoute, onBeforeRouteUpdate } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, optionalPositiveIntParam, parsePositiveIntId } from '@/utils/parseIds'

const route = useRoute()
const loading = ref(false)
const list = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const searchForm = reactive({ flightId: '', userId: '', status: '' })

function waitlistStatusLabel(status) {
  if (status === 'PENDING') return '待候补'
  if (status === 'SUCCESS') return '候补成功'
  if (status === 'CANCELLED') return '已取消'
  return status || '-'
}

function applyQueryFromRoute(q = route.query) {
  if (q.status != null && String(q.status).trim() !== '') {
    searchForm.status = String(q.status).trim()
  }
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getAllWaitlists({
      page: p,
      size: s,
      flightId: optionalPositiveIntParam(searchForm.flightId),
      userId: optionalPositiveIntParam(searchForm.userId),
      status: searchForm.status || undefined
    })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '候补数据暂不可用')
  } finally {
    loading.value = false
  }
}

async function promote(row) {
  const fid = parsePositiveIntId(row.flightId)
  if (fid == null) {
    ElMessage.error('航班ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认为航班 ${fid} 执行「晋升下一顺位候补」？将按业务规则生成锁座/待支付订单，请谨慎操作。`,
      '候补晋升确认',
      { type: 'warning', confirmButtonText: '确认晋升', cancelButtonText: '取消' }
    )
    await adminApi.promoteNext(fid)
    ElMessage.success('候补已晋升')
    loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e.message || '晋升失败')
  }
}

async function cancelRow(row) {
  const wid = parsePositiveIntId(row.id)
  if (wid == null) {
    ElMessage.error('候补记录ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认取消候补记录 ID ${wid}（用户 ${row.username || row.userId}）？取消后用户需重新排队。`,
      '取消候补确认',
      { type: 'warning', confirmButtonText: '确认取消', cancelButtonText: '返回' }
    )
    await adminApi.cancelWaitlist(wid)
    ElMessage.success('候补已取消')
    loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e.message || '取消失败')
  }
}

onMounted(() => {
  applyQueryFromRoute()
  loadData()
})

onBeforeRouteUpdate(to => {
  if (to.name !== 'AdminWaitlist') return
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
