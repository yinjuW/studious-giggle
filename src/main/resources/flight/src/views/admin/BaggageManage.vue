<template>
  <div class="admin-page">
    <div class="page-header">
      <h2 class="page-title"><el-icon><Box /></el-icon>行李托运管理</h2>
      <el-button type="primary" @click="openCreate">新增托运记录</el-button>
    </div>

    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="用户ID">
          <el-input v-model="searchForm.userId" clearable />
        </el-form-item>
        <el-form-item label="订单ID">
          <el-input v-model="searchForm.orderId" clearable />
        </el-form-item>
        <el-form-item label="服务状态">
          <el-select v-model="searchForm.status" clearable style="width: 160px">
            <el-option label="已申请" value="APPLIED" />
            <el-option label="已支付" value="PAID" />
            <el-option label="已使用" value="USED" />
            <el-option label="已取消" value="CANCELLED" />
            <el-option label="已退款" value="REFUNDED" />
          </el-select>
        </el-form-item>
        <el-form-item label="大件标识">
          <el-select v-model="searchForm.oversized" clearable style="width: 120px">
            <el-option label="是" value="1" />
            <el-option label="否" value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="applyNo" label="申请单号" min-width="180" />
        <el-table-column prop="userId" label="用户ID" width="90" />
        <el-table-column prop="orderId" label="订单ID" width="90" />
        <el-table-column prop="flightNo" label="航班号" width="110" />
        <el-table-column label="重量" width="130">
          <template #default="{ row }">
            {{ row.baggageWeightKg }}kg / {{ row.baggageWeightJin }}斤
          </template>
        </el-table-column>
        <el-table-column label="大件" width="80">
          <template #default="{ row }">
            <el-tag :type="row.oversized ? 'danger' : 'info'" size="small">
              {{ row.oversized ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sizeDesc" label="规格说明" min-width="150" />
        <el-table-column prop="totalAmount" label="金额" width="100" />
        <el-table-column prop="status" label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small">{{ baggageStatusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="contactPhone" label="联系电话" width="140" />
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="warning" @click="refundRow(row)">退订</el-button>
            <el-button link type="danger" @click="removeRow(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑托运记录' : '新增托运记录'" width="620px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="用户ID"><el-input v-model="form.userId" :disabled="!!editingId" /></el-form-item>
        <el-form-item label="订单ID"><el-input v-model="form.orderId" :disabled="!!editingId" /></el-form-item>
        <el-form-item label="套餐编码"><el-input v-model="form.packageCode" placeholder="如 BAG_10KG" /></el-form-item>
        <el-form-item label="重量(kg)">
          <el-select v-model="form.baggageWeightKg" style="width: 180px">
            <el-option :label="'5'" :value="5" />
            <el-option :label="'10'" :value="10" />
            <el-option :label="'15'" :value="15" />
            <el-option :label="'20'" :value="20" />
          </el-select>
        </el-form-item>
        <el-form-item label="大件标识"><el-switch v-model="form.oversized" /></el-form-item>
        <el-form-item label="规格说明"><el-input v-model="form.sizeDesc" placeholder="大件时必填，如 70x50x40cm" /></el-form-item>
        <el-form-item label="服务状态">
          <el-select v-model="form.status" style="width: 180px">
            <el-option label="已申请" value="APPLIED" />
            <el-option label="已支付" value="PAID" />
            <el-option label="已使用" value="USED" />
            <el-option label="已取消" value="CANCELLED" />
            <el-option label="已退款" value="REFUNDED" />
          </el-select>
        </el-form-item>
        <el-form-item label="联系电话"><el-input v-model="form.contactPhone" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" type="textarea" /></el-form-item>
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
import { adminListPageSize, optionalPositiveIntParam, parsePositiveIntId } from '@/utils/parseIds'

const loading = ref(false)
const saving = ref(false)
const list = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const dialogVisible = ref(false)
const editingId = ref(null)

const searchForm = reactive({
  userId: '',
  orderId: '',
  status: '',
  oversized: ''
})

const form = reactive({
  userId: '',
  orderId: '',
  packageCode: '',
  baggageWeightKg: 10,
  oversized: false,
  sizeDesc: '',
  status: 'APPLIED',
  contactPhone: '',
  remark: ''
})

function onSearch() {
  page.value = 1
  void loadData()
}

function baggageStatusLabel(status) {
  if (status === 'APPLIED') return '已申请'
  if (status === 'PAID') return '已支付'
  if (status === 'USED') return '已使用'
  if (status === 'CANCELLED') return '已取消'
  if (status === 'REFUNDED') return '已退款'
  return status || '-'
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const params = {
      page: p,
      size: s,
      userId: optionalPositiveIntParam(searchForm.userId),
      orderId: optionalPositiveIntParam(searchForm.orderId),
      status: searchForm.status || undefined
    }
    if (searchForm.oversized === '1') params.oversized = true
    if (searchForm.oversized === '0') params.oversized = false
    const res = await adminApi.getBaggageServices(params)
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '托运行李数据暂不可用')
  } finally {
    loading.value = false
  }
}

function resetForm() {
  form.userId = ''
  form.orderId = ''
  form.packageCode = ''
  form.baggageWeightKg = 10
  form.oversized = false
  form.sizeDesc = ''
  form.status = 'APPLIED'
  form.contactPhone = ''
  form.remark = ''
}

function openCreate() {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.userId = String(row.userId ?? '')
  form.orderId = String(row.orderId ?? '')
  form.packageCode = row.packageCode || ''
  form.baggageWeightKg = Number(row.baggageWeightKg || 10)
  form.oversized = !!row.oversized
  form.sizeDesc = row.sizeDesc || ''
  form.status = row.status || 'APPLIED'
  form.contactPhone = row.contactPhone || ''
  form.remark = row.remark || ''
  dialogVisible.value = true
}

async function submitForm() {
  const uid = parsePositiveIntId(form.userId)
  const oid = parsePositiveIntId(form.orderId)
  if (uid == null || oid == null) {
    ElMessage.warning('用户ID与订单ID须为正整数')
    return
  }
  saving.value = true
  try {
    const payload = {
      userId: uid,
      orderId: oid,
      packageCode: form.packageCode,
      baggageWeightKg: Number(form.baggageWeightKg),
      oversized: form.oversized,
      sizeDesc: form.sizeDesc,
      status: form.status,
      contactPhone: form.contactPhone,
      remark: form.remark
    }
    if (editingId.value) {
      const bid = parsePositiveIntId(editingId.value)
      if (bid == null) {
        ElMessage.error('记录ID无效')
        return
      }
      await adminApi.updateBaggageService(bid, payload)
      ElMessage.success('托运记录已更新')
    } else {
      await adminApi.createBaggageService(payload)
      ElMessage.success('托运记录已创建')
    }
    dialogVisible.value = false
    await loadData()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function refundRow(row) {
  const bid = parsePositiveIntId(row.id)
  if (bid == null) {
    ElMessage.error('记录ID无效')
    return
  }
  try {
    await ElMessageBox.confirm('确认退订该行李托运服务？', '提示', { type: 'warning' })
    await adminApi.refundBaggageService(bid)
    ElMessage.success('退订成功')
    await loadData()
  } catch (e) {
    if (e !== 'cancel') {
      ElMessage.error(e.message || '退订失败')
    }
  }
}

async function removeRow(row) {
  const bid = parsePositiveIntId(row.id)
  if (bid == null) {
    ElMessage.error('记录ID无效')
    return
  }
  try {
    await ElMessageBox.confirm('仅已取消/退款记录可删除，确认继续？', '删除确认', { type: 'warning' })
    await adminApi.deleteBaggageService(bid)
    ElMessage.success('删除成功')
    await loadData()
  } catch (e) {
    if (e !== 'cancel') {
      ElMessage.error(e.message || '删除失败')
    }
  }
}

onMounted(loadData)
</script>

<style scoped>
.admin-page { max-width: 100%; }
.page-header { margin-bottom: 20px; display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.page-title { display: flex; align-items: center; gap: 8px; margin: 0; }
.filter-card { margin-bottom: 20px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
