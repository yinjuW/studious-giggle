<template>
  <div class="sp-my">
    <el-card>
        <template #header>
          <div class="header-line">
            <h2>我的特殊旅客服务申请</h2>
            <el-button type="danger" @click="void routerPushSafe(router, '/special-passenger')">新建申请</el-button>
          </div>
        </template>

        <div class="toolbar">
          <el-select v-model="query.serviceType" clearable placeholder="服务类型" style="width: 190px">
            <el-option v-for="item in serviceTypes" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="query.status" clearable placeholder="申请状态" style="width: 140px">
            <el-option label="待审核" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已拒绝" value="REJECTED" />
            <el-option label="已取消" value="CANCELLED" />
          </el-select>
          <el-input v-model="query.keyword" clearable placeholder="申请单号/订单号" style="width: 220px" />
          <el-button type="primary" @click="loadData">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </div>

        <el-table :data="pagedRows" stripe v-loading="loading">
          <el-table-column prop="serviceNo" label="申请单号" min-width="180" />
          <el-table-column prop="orderNo" label="关联订单号" width="180" />
          <el-table-column label="服务类型" width="180">
            <template #default="{ row }">{{ typeLabel(row.serviceType) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="120">
            <template #default="{ row }">
              <el-tag :type="statusMeta(row.status).tagType">{{ statusMeta(row.status).label }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="applyTime" label="提交时间" width="180" />
          <el-table-column label="操作" width="260" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="viewDetail(row)">查看详情</el-button>
              <el-button v-if="row.status === 'PENDING'" link type="warning" @click="editRow(row)">编辑</el-button>
              <el-button v-if="row.status === 'PENDING'" link type="danger" @click="cancelRow(row)">取消申请</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager">
          <el-pagination
            v-model:current-page="page"
            v-model:page-size="size"
            :total="total"
            layout="total, sizes, prev, pager, next"
            :page-sizes="[10, 20, 50, 100, 200]"
          />
        </div>
    </el-card>

    <el-dialog v-model="detailVisible" title="申请详情" width="760px">
      <el-descriptions v-if="currentRow" border :column="2">
        <el-descriptions-item label="申请单号">{{ currentRow.serviceNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="关联订单号">{{ currentRow.orderNo || currentRow.orderId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="服务类型">{{ typeLabel(currentRow.serviceType) }}</el-descriptions-item>
        <el-descriptions-item label="申请状态">{{ statusMeta(currentRow.status).label }}</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ currentRow.applyTime || currentRow.createTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="审核时间">{{ currentRow.auditTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="审核意见" :span="2">{{ currentRow.auditOpinion || '-' }}</el-descriptions-item>
        <el-descriptions-item label="旅客信息" :span="2">{{ currentRow.passengerInfo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="特殊需求" :span="2">{{ currentRow.serviceRequirement || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div v-if="currentRow" class="timeline-wrap">
        <div class="timeline-title">进度时间线</div>
        <el-timeline>
          <el-timeline-item :timestamp="currentRow.applyTime || currentRow.createTime || '-'" type="primary" placement="top">
            申请已提交，等待管理员审核
          </el-timeline-item>
          <el-timeline-item
            v-if="currentRow.status === 'APPROVED'"
            :timestamp="currentRow.auditTime || '-'"
            type="success"
            placement="top"
          >
            审核通过：{{ currentRow.auditOpinion || '无' }}
          </el-timeline-item>
          <el-timeline-item
            v-if="currentRow.status === 'REJECTED'"
            :timestamp="currentRow.auditTime || '-'"
            type="danger"
            placement="top"
          >
            审核拒绝：{{ currentRow.auditOpinion || '无' }}
          </el-timeline-item>
          <el-timeline-item
            v-if="currentRow.status === 'CANCELLED'"
            :timestamp="currentRow.updateTime || currentRow.auditTime || '-'"
            placement="top"
          >
            用户已取消申请
          </el-timeline-item>
        </el-timeline>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { authApi, specialPassengerApi } from '@/api'
import { SPECIAL_SERVICE_TYPES, SPECIAL_STATUS_META } from '@/constants/special-passenger'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'

const router = useRouter()
const loading = ref(false)
const page = ref(1)
const size = ref(20)
const total = ref(0)
const rows = ref([])
const myUserId = ref(null)
const detailVisible = ref(false)
const currentRow = ref(null)

const query = reactive({
  serviceType: '',
  status: '',
  keyword: ''
})

const serviceTypes = SPECIAL_SERVICE_TYPES

const pagedRows = computed(() => {
  const start = (page.value - 1) * size.value
  return rows.value.slice(start, start + size.value)
})

function statusMeta(status) {
  return SPECIAL_STATUS_META[status] || { label: status || '-', tagType: 'info' }
}

function typeLabel(type) {
  return SPECIAL_SERVICE_TYPES.find(item => item.value === type)?.label || type || '-'
}

async function loadUser() {
  const res = await authApi.me()
  myUserId.value = res.userId || res.data?.userId || null
}

async function loadData() {
  loading.value = true
  try {
    const params = {
      serviceType: query.serviceType || undefined,
      status: query.status || undefined,
      keyword: query.keyword || undefined
    }
    const res = await specialPassengerApi.list(params)
    const list = Array.isArray(res.data) ? res.data : (Array.isArray(res.data?.list) ? res.data.list : [])
    rows.value = list.filter(item => String(item.userId) === String(myUserId.value))
    total.value = rows.value.length
    if ((page.value - 1) * size.value >= total.value) page.value = 1
  } catch (e) {
    rows.value = []
    total.value = 0
    ElMessage.error(e.message || '获取申请列表失败')
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.serviceType = ''
  query.status = ''
  query.keyword = ''
  page.value = 1
  loadData()
}

async function viewDetail(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('数据异常，无法查看详情')
    return
  }
  try {
    const res = await specialPassengerApi.detail(sid)
    currentRow.value = res.data || row
  } catch (e) {
    currentRow.value = row
  }
  detailVisible.value = true
}

function editRow(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('数据异常')
    return
  }
  void routerPushSafe(router, `/special-passenger/apply?serviceId=${sid}`)
}

async function cancelRow(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('数据异常，无法取消')
    return
  }
  try {
    await ElMessageBox.confirm('确认取消该申请？取消后将同步为已取消状态。', '取消确认', { type: 'warning' })
    await specialPassengerApi.cancel(sid, {
      serviceType: row.serviceType,
      passengerInfo: row.passengerInfo,
      serviceRequirement: row.serviceRequirement,
      materialUrls: row.materialUrls
    })
    ElMessage.success('申请已取消')
    await loadData()
  } catch (e) {
    if (e === 'cancel') return
    ElMessage.error(e.message || '取消申请失败')
  }
}

onMounted(async () => {
  await loadUser()
  await loadData()
})
</script>

<style scoped>
.sp-my {
  min-width: 0;
}
.header-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.header-line h2 {
  margin: 0;
  font-size: 20px;
}
.toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
}
.pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
.timeline-wrap {
  margin-top: 14px;
  border-top: 1px solid #f1f5f9;
  padding-top: 12px;
}
.timeline-title {
  margin-bottom: 10px;
  color: #111827;
  font-weight: 700;
}
</style>
