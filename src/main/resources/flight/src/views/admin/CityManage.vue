<template>
  <div class="admin-page">
    <div class="page-header">
      <h2 class="page-title"><el-icon><Location /></el-icon>城市管理</h2>
      <el-button type="primary" @click="openCreate">新增城市</el-button>
    </div>

    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="城市名称"><el-input v-model="searchForm.cityName" clearable /></el-form-item>
        <el-form-item label="城市编码"><el-input v-model="searchForm.cityCode" clearable /></el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadData">查询</el-button>
          <el-button @click="resetSearch">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="90" />
        <el-table-column prop="cityName" label="城市名称" />
        <el-table-column prop="cityCode" label="城市编码" width="160" />
        <el-table-column prop="provinceName" label="省/地区" width="120" show-overflow-tooltip />
        <el-table-column label="省会/直辖市" width="110">
          <template #default="{ row }">
            <el-tag :type="row.isCapital === 1 || row.isCapital === true ? 'success' : 'info'" size="small">
              {{ row.isCapital === 1 || row.isCapital === true ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="longitude" label="经度" width="110" show-overflow-tooltip />
        <el-table-column prop="latitude" label="纬度" width="110" show-overflow-tooltip />
        <el-table-column prop="airports" label="机场列表" min-width="220" />
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editing ? '编辑城市' : '新增城市'" width="620px">
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="110px">
        <el-form-item label="城市名称" prop="cityName"><el-input v-model="form.cityName" /></el-form-item>
        <el-form-item label="城市编码" prop="cityCode"><el-input v-model="form.cityCode" /></el-form-item>
        <el-form-item label="省/地区" prop="provinceName">
          <el-input v-model="form.provinceName" placeholder="如：辽宁省，吉林省，上海市" />
        </el-form-item>
        <el-form-item label="省会/直辖市">
          <el-switch v-model="form.isCapital" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="经度">
          <el-input-number v-model="form.longitude" :precision="6" :step="0.000001" :controls="true" style="width:100%" />
        </el-form-item>
        <el-form-item label="纬度">
          <el-input-number v-model="form.latitude" :precision="6" :step="0.000001" :controls="true" style="width:100%" />
        </el-form-item>
        <el-form-item label="机场列表"><el-input v-model="form.airports" placeholder='例如: ["首都机场","大兴机场"]' /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, parsePositiveIntId } from '@/utils/parseIds'

const loading = ref(false)
const list = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const dialogVisible = ref(false)
const editing = ref(false)
const formRef = ref(null)

const searchForm = reactive({ cityName: '', cityCode: '' })
const form = reactive({
  id: null,
  cityName: '',
  cityCode: '',
  provinceName: '',
  isCapital: 0,
  longitude: undefined,
  latitude: undefined,
  airports: ''
})

const formRules = {
  cityName: [{ required: true, message: '请输入城市名称', trigger: 'blur' }],
  cityCode: [{ required: true, message: '请输入城市编码', trigger: 'blur' }],
  provinceName: [{ required: true, message: '请输入省/地区', trigger: 'blur' }]
}

function resetSearch() {
  searchForm.cityName = ''
  searchForm.cityCode = ''
  page.value = 1
  loadData()
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getCities({
      page: p,
      size: s,
      cityName: searchForm.cityName?.trim() || undefined,
      cityCode: searchForm.cityCode?.trim() || undefined
    })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editing.value = false
  Object.assign(form, {
    id: null,
    cityName: '',
    cityCode: '',
    provinceName: '',
    isCapital: 0,
    longitude: undefined,
    latitude: undefined,
    airports: ''
  })
  dialogVisible.value = true
}
function openEdit(row) {
  editing.value = true
  Object.assign(form, {
    id: row.id,
    cityName: row.cityName ?? '',
    cityCode: row.cityCode ?? '',
    provinceName: row.provinceName ?? '',
    isCapital: row.isCapital === 1 || row.isCapital === true ? 1 : 0,
    longitude: row.longitude != null && row.longitude !== '' ? Number(row.longitude) : undefined,
    latitude: row.latitude != null && row.latitude !== '' ? Number(row.latitude) : undefined,
    airports: typeof row.airports === 'string' ? row.airports : JSON.stringify(row.airports ?? [])
  })
  dialogVisible.value = true
}
async function submit() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  try {
    if (editing.value) {
      const cid = parsePositiveIntId(form.id)
      if (cid == null) {
        ElMessage.error('城市ID无效')
        return
      }
      await adminApi.updateCity(cid, form)
    } else await adminApi.createCity(form)
    ElMessage.success('保存成功')
    dialogVisible.value = false
    loadData()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  }
}
async function handleDelete(row) {
  const cid = parsePositiveIntId(row.id)
  if (cid == null) {
    ElMessage.error('城市ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(`确认删除城市 ${row.cityName}？`, '提示', { type: 'warning' })
    await adminApi.deleteCity(cid)
    ElMessage.success('删除成功')
    loadData()
  } catch (e) {}
}

onMounted(loadData)
</script>

<style scoped>
.admin-page { max-width: 100%; }
.page-header { display:flex; justify-content:space-between; align-items:center; margin-bottom:20px; }
.page-title { display:flex; align-items:center; gap:8px; margin:0; }
.filter-card { margin-bottom: 20px; }
.pager { margin-top: 16px; display:flex; justify-content:flex-end; }
</style>

