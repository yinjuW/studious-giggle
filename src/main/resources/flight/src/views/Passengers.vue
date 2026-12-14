<template>
  <div class="page-card">
    <h2 class="title">乘客管理</h2>
    <el-button type="danger" @click="open()">新增乘客</el-button>
    <el-table :data="rows" style="margin-top: 14px" stripe>
      <el-table-column prop="passengerName" label="姓名" width="130" />
      <el-table-column prop="certType" label="证件类型" width="130" />
      <el-table-column prop="certNo" label="证件号" />
      <el-table-column prop="genderLabel" label="性别" width="90">
        <template #default="{ row }">{{ genderText(row.gender) }}</template>
      </el-table-column>
      <el-table-column prop="phone" label="手机号" width="150" />
      <el-table-column label="操作" width="190">
        <template #default="{ row }">
          <el-button size="small" @click="open(row)">编辑</el-button>
          <el-button size="small" type="danger" plain @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="visible" :title="editId ? '编辑乘客' : '新增乘客'" width="460px">
      <el-form :model="form" label-width="88px">
        <el-form-item label="姓名"><el-input v-model="form.passengerName" /></el-form-item>
        <el-form-item label="证件类型"><el-input v-model="form.certType" /></el-form-item>
        <el-form-item label="证件号"><el-input v-model="form.certNo" @blur="syncGenderByCertNo" /></el-form-item>
        <el-form-item label="性别">
          <el-radio-group v-model="form.gender">
            <el-radio :label="1">男</el-radio>
            <el-radio :label="2">女</el-radio>
            <el-radio :label="0">保密</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="手机号"><el-input v-model="form.phone" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visible = false">取消</el-button>
        <el-button type="danger" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { userApi } from '@/api'
import { ElMessage } from 'element-plus'

const rows = ref([])
const visible = ref(false)
const saving = ref(false)
const editId = ref(null)
const form = reactive({ passengerName: '', certType: 'ID_CARD', certNo: '', gender: 0, phone: '' })

async function load() {
  const res = await userApi.listPassengers()
  rows.value = Array.isArray(res.data) ? res.data : []
}
function open(row) {
  if (row) {
    editId.value = row.passengerId
    Object.assign(form, row)
  } else {
    editId.value = null
    Object.assign(form, { passengerName: '', certType: 'ID_CARD', certNo: '', gender: 0, phone: '' })
  }
  visible.value = true
}
async function save() {
  saving.value = true
  try {
    if (editId.value) await userApi.updatePassenger(editId.value, form)
    else await userApi.createPassenger(form)
    visible.value = false
    ElMessage.success('保存成功')
    await load()
  } finally {
    saving.value = false
  }
}
async function remove(row) {
  await userApi.deletePassenger(row.passengerId)
  ElMessage.success('删除成功')
  await load()
}

function genderByIdCard(idCard) {
  const text = String(idCard || '').trim()
  if (!/^\d{17}[\dXx]$/.test(text)) return null
  const n = Number(text[16])
  if (Number.isNaN(n)) return null
  return n % 2 === 0 ? 2 : 1
}

function syncGenderByCertNo() {
  if (form.certType !== 'ID_CARD') return
  const mapped = genderByIdCard(form.certNo)
  if (mapped) form.gender = mapped
}

function genderText(value) {
  if (Number(value) === 1) return '男'
  if (Number(value) === 2) return '女'
  return '保密'
}

load()
</script>

<style scoped>
.page-card { background: #fff; border-radius: 10px; padding: 20px; box-shadow: 0 2px 12px rgba(0,0,0,.05); }
.title { margin: 0 0 16px; }
</style>
