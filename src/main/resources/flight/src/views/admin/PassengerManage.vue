<template>
  <div class="admin-page">
    <div class="page-header"><h2 class="page-title"><el-icon><UserFilled /></el-icon>乘客管理</h2></div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="乘客姓名"><el-input v-model="searchForm.passengerName" clearable /></el-form-item>
        <el-form-item label="证件号"><el-input v-model="searchForm.idNo" clearable /></el-form-item>
        <el-form-item label="所属用户"><el-input v-model="searchForm.userId" clearable /></el-form-item>
        <el-form-item><el-button type="primary" @click="loadData">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="userId" label="用户ID" width="90" />
        <el-table-column prop="passengerName" label="乘客姓名" width="120" />
        <el-table-column prop="idType" label="证件类型" width="100" />
        <el-table-column prop="idNo" label="证件号" min-width="180" />
        <el-table-column prop="gender" label="性别" width="90">
          <template #default="{ row }">{{ genderText(row.gender) }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="140" />
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="170">
          <template #default="{ row }">
            <el-button size="small" @click="openEdit(row)">编辑</el-button>
            <el-button size="small" type="danger" plain @click="removePassenger(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>

    <el-dialog v-model="dialogVisible" title="编辑乘客" width="480px">
      <el-form :model="formData" label-width="90px">
        <el-form-item label="姓名"><el-input v-model="formData.passengerName" /></el-form-item>
        <el-form-item label="证件类型"><el-input v-model="formData.idType" /></el-form-item>
        <el-form-item label="证件号"><el-input v-model="formData.idNo" @blur="syncGenderByIdNo" /></el-form-item>
        <el-form-item label="性别">
          <el-radio-group v-model="formData.gender">
            <el-radio :label="1">男</el-radio>
            <el-radio :label="2">女</el-radio>
            <el-radio :label="0">保密</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="手机号"><el-input v-model="formData.phone" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="savePassenger">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, optionalPositiveIntParam, parsePositiveIntId } from '@/utils/parseIds'
const loading = ref(false), list = ref([]), page = ref(1), size = ref(20), total = ref(0)
const dialogVisible = ref(false)
const saving = ref(false)
const searchForm = reactive({ passengerName: '', idNo: '', userId: '' })
const formData = reactive({ id: null, passengerName: '', idType: 'ID_CARD', idNo: '', gender: 0, phone: '' })
async function loadData(){
  loading.value=true
  try{
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getPassengers({
      page: p,
      size: s,
      passengerName: searchForm.passengerName?.trim() || undefined,
      idNo: searchForm.idNo?.trim() || undefined,
      userId: optionalPositiveIntParam(searchForm.userId)
    })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '乘客数据暂不可用')
  } finally{
    loading.value=false
  }
}

function genderText(value) {
  if (Number(value) === 1) return '男'
  if (Number(value) === 2) return '女'
  return '保密'
}

function genderByIdCard(idCard) {
  const text = String(idCard || '').trim()
  if (!/^\d{17}[\dXx]$/.test(text)) return null
  const n = Number(text[16])
  if (Number.isNaN(n)) return null
  return n % 2 === 0 ? 2 : 1
}

function syncGenderByIdNo() {
  if (formData.idType !== 'ID_CARD') return
  const mapped = genderByIdCard(formData.idNo)
  if (mapped) formData.gender = mapped
}

function openEdit(row) {
  formData.id = row.id
  formData.passengerName = row.passengerName || ''
  formData.idType = row.idType || 'ID_CARD'
  formData.idNo = row.idNo || ''
  formData.gender = Number.isFinite(Number(row.gender)) ? Number(row.gender) : 0
  formData.phone = row.phone || ''
  dialogVisible.value = true
}

async function savePassenger() {
  const pid = parsePositiveIntId(formData.id)
  if (pid == null) {
    ElMessage.error('乘客ID无效')
    return
  }
  saving.value = true
  try {
    await adminApi.updatePassenger(pid, { ...formData })
    ElMessage.success('乘客信息已更新')
    dialogVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

async function removePassenger(row) {
  const pid = parsePositiveIntId(row.id)
  if (pid == null) {
    ElMessage.error('乘客ID无效')
    return
  }
  await ElMessageBox.confirm(`确认删除乘客 ${row.passengerName} 吗？`, '删除确认', { type: 'warning' })
  await adminApi.deletePassenger(pid)
  ElMessage.success('删除成功')
  await loadData()
}
onMounted(loadData)
</script>

<style scoped>.admin-page{max-width:100%}.page-header{margin-bottom:20px}.page-title{display:flex;align-items:center;gap:8px;margin:0}.filter-card{margin-bottom:20px}.pager{margin-top:16px;display:flex;justify-content:flex-end}</style>

