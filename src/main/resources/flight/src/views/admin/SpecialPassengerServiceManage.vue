<template>
  <div class="admin-page">
    <div class="page-header">
      <h2 class="page-title"><el-icon><Service /></el-icon>特殊旅客服务管理</h2>
      <el-button type="primary" @click="openCreate">新增申请</el-button>
    </div>

    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="服务类型">
          <el-input v-model="searchForm.serviceType" clearable placeholder="如 轮椅服务" />
        </el-form-item>
        <el-form-item label="审核状态">
          <el-select v-model="searchForm.status" clearable style="width: 140px">
            <el-option label="待审核" value="PENDING" />
            <el-option label="审核通过" value="APPROVED" />
            <el-option label="审核拒绝" value="REJECTED" />
            <el-option label="已取消" value="CANCELLED" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="searchForm.keyword" clearable placeholder="申请单号/订单号/申请人" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadData">查询</el-button>
          <el-button @click="resetSearch">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="serviceNo" label="申请单号" min-width="180" />
        <el-table-column prop="orderNo" label="关联订单号" width="160" />
        <el-table-column prop="applicantName" label="申请人" width="120" />
        <el-table-column prop="serviceType" label="服务类型" width="150" />
        <el-table-column prop="serviceRequirement" label="特殊需求" min-width="220" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag :type="statusTag(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="applyTime" label="提交时间" width="180" />
        <el-table-column label="操作" width="230" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.status === 'PENDING'" link type="success" @click="openAudit(row, 'APPROVED')">通过</el-button>
            <el-button v-if="row.status === 'PENDING'" link type="danger" @click="openAudit(row, 'REJECTED')">拒绝</el-button>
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
          @current-change="loadData"
          @size-change="loadData"
        />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑特殊旅客服务申请' : '新增特殊旅客服务申请'" width="640px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="关联订单ID"><el-input v-model="form.orderId" :disabled="!!editingId" /></el-form-item>
        <el-form-item label="申请人ID"><el-input v-model="form.userId" :disabled="!!editingId" /></el-form-item>
        <el-form-item label="服务类型"><el-input v-model="form.serviceType" placeholder="如 轮椅服务" /></el-form-item>
        <el-form-item label="旅客信息">
          <el-input v-model="form.passengerInfo" type="textarea" placeholder="可填 JSON 或文本" />
        </el-form-item>
        <el-form-item label="特殊需求">
          <el-input v-model="form.serviceRequirement" type="textarea" />
        </el-form-item>
        <el-form-item label="材料URL列表">
          <el-input v-model="form.materialUrls" type="textarea" placeholder='例如 ["https://..."]' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, parsePositiveIntId } from '@/utils/parseIds'

const loading = ref(false)
const saving = ref(false)
const list = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const dialogVisible = ref(false)
const editingId = ref(null)

const searchForm = reactive({
  serviceType: '',
  status: '',
  keyword: ''
})

const form = reactive({
  orderId: '',
  userId: '',
  serviceType: '',
  passengerInfo: '',
  serviceRequirement: '',
  materialUrls: ''
})

function statusLabel(status) {
  if (status === 'APPROVED') return '审核通过'
  if (status === 'REJECTED') return '审核拒绝'
  if (status === 'CANCELLED') return '已取消'
  return '待审核'
}

function statusTag(status) {
  if (status === 'APPROVED') return 'success'
  if (status === 'REJECTED') return 'danger'
  if (status === 'CANCELLED') return 'info'
  return 'warning'
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const params = {
      page: p,
      size: s,
      serviceType: searchForm.serviceType || undefined,
      status: searchForm.status || undefined,
      keyword: searchForm.keyword || undefined
    }
    const res = await adminApi.getSpecialPassengerServices(params)
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.error(e.message || '数据加载失败')
  } finally {
    loading.value = false
  }
}

function resetSearch() {
  searchForm.serviceType = ''
  searchForm.status = ''
  searchForm.keyword = ''
  page.value = 1
  loadData()
}

function resetForm() {
  form.orderId = ''
  form.userId = ''
  form.serviceType = ''
  form.passengerInfo = ''
  form.serviceRequirement = ''
  form.materialUrls = ''
}

function openCreate() {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.orderId = String(row.orderId ?? '')
  form.userId = String(row.userId ?? '')
  form.serviceType = row.serviceType || ''
  form.passengerInfo = row.passengerInfo || ''
  form.serviceRequirement = row.serviceRequirement || ''
  form.materialUrls = row.materialUrls || ''
  dialogVisible.value = true
}

async function submitForm() {
  if (!form.serviceType) {
    ElMessage.warning('服务类型不能为空')
    return
  }
  const oid = parsePositiveIntId(form.orderId)
  const uid = parsePositiveIntId(form.userId)
  if (oid == null || uid == null) {
    ElMessage.warning('订单ID与申请人ID须为正整数')
    return
  }
  saving.value = true
  try {
    const payload = {
      orderId: oid,
      userId: uid,
      serviceType: form.serviceType,
      passengerInfo: form.passengerInfo,
      serviceRequirement: form.serviceRequirement,
      materialUrls: form.materialUrls
    }
    if (editingId.value) {
      const sid = parsePositiveIntId(editingId.value)
      if (sid == null) {
        ElMessage.error('记录ID无效')
        return
      }
      await adminApi.updateSpecialPassengerService(sid, payload)
      ElMessage.success('申请信息已更新')
    } else {
      await adminApi.createSpecialPassengerService(payload)
      ElMessage.success('申请已创建')
    }
    dialogVisible.value = false
    await loadData()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function openAudit(row, status) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('记录ID无效')
    return
  }
  const actionLabel = status === 'APPROVED' ? '通过' : '拒绝'
  try {
    const { value } = await ElMessageBox.prompt(
      `请输入审核意见（${actionLabel}原因）`,
      `${actionLabel}申请`,
      {
        inputPattern: /\S+/,
        inputErrorMessage: '审核意见不能为空',
        confirmButtonText: '确认',
        cancelButtonText: '取消'
      }
    )
    await adminApi.auditSpecialPassengerService(sid, status, value)
    ElMessage.success(`已${actionLabel}`)
    await loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e.message || '审核失败')
  }
}

onMounted(loadData)
</script>

<style scoped>
.admin-page { max-width: 100%; }
.page-header { margin-bottom: 20px; display: flex; align-items: center; justify-content: space-between; }
.page-title { display: flex; align-items: center; gap: 8px; margin: 0; }
.filter-card { margin-bottom: 20px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
