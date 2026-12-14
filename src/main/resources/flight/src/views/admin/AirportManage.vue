<template>
  <div class="admin-page">
    <div class="page-header">
      <h2 class="page-title"><el-icon><Place /></el-icon>机场管理</h2>
      <el-button type="primary" @click="openCreate">新增机场</el-button>
    </div>

    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="所属城市">
          <el-select v-model="searchForm.cityId" clearable filterable style="width: 180px">
            <el-option v-for="item in cityOptions" :key="item.id" :label="item.cityName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="机场类型">
          <el-select v-model="searchForm.airportType" clearable style="width: 140px">
            <el-option label="民用机场" value="民用机场" />
            <el-option label="通航机场" value="通航机场" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="searchForm.status" clearable style="width: 120px">
            <el-option label="启用" value="ENABLED" />
            <el-option label="禁用" value="DISABLED" />
          </el-select>
        </el-form-item>
        <el-form-item label="关键词">
          <el-input v-model="searchForm.keyword" placeholder="机场名称 / IATA" clearable />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="resetSearch">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="airportName" label="机场名称" min-width="220" />
        <el-table-column prop="iataCode" label="IATA三字码" width="130" />
        <el-table-column prop="provinceName" label="省份/地区" width="120" show-overflow-tooltip />
        <el-table-column prop="cityName" label="城市名（库）" width="130" show-overflow-tooltip />
        <el-table-column prop="airportType" label="机场类型" width="120" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
              {{ row.status === 'ENABLED' ? '启用' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="180" />
        <el-table-column prop="updateTime" label="更新时间" width="180" />
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="warning" @click="toggleStatus(row)">
              {{ row.status === 'ENABLED' ? '禁用' : '启用' }}
            </el-button>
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

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑机场' : '新增机场'" width="620px">
      <el-form :model="form" label-width="120px">
        <el-form-item label="机场名称"><el-input v-model="form.airportName" /></el-form-item>
        <el-form-item label="IATA三字码">
          <el-input v-model="form.iataCode" maxlength="3" :disabled="!!editingId" @input="form.iataCode = form.iataCode.toUpperCase()" />
        </el-form-item>
        <el-form-item label="所属城市">
          <el-select v-model="form.cityId" filterable style="width: 100%" @change="onFormCityChange">
            <el-option v-for="item in cityOptions" :key="item.id" :label="item.cityName" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="省份/地区">
          <el-input v-model="form.provinceName" placeholder="可空：选城市后自动带出，也可手改" clearable />
        </el-form-item>
        <el-form-item label="城市名（展示）">
          <el-input v-model="form.airportCityName" placeholder="写入 t_airport.city_name；可空则取 t_city.city_name" clearable />
        </el-form-item>
        <el-form-item label="机场类型">
          <el-select v-model="form.airportType" style="width: 100%">
            <el-option label="民用机场" value="民用机场" />
            <el-option label="通航机场" value="通航机场" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="form.status" style="width: 100%">
            <el-option label="启用" value="ENABLED" />
            <el-option label="禁用" value="DISABLED" />
          </el-select>
        </el-form-item>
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
const cityOptions = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const dialogVisible = ref(false)
const editingId = ref(null)

const searchForm = reactive({
  cityId: '',
  airportType: '',
  status: '',
  keyword: ''
})

const form = reactive({
  airportName: '',
  iataCode: '',
  cityId: '',
  provinceName: '',
  airportCityName: '',
  airportType: '民用机场',
  status: 'ENABLED',
  remark: ''
})

function onSearch() {
  page.value = 1
  void loadData()
}

async function onFormCityChange() {
  const cid = parsePositiveIntId(form.cityId)
  if (cid == null) return
  try {
    const res = await adminApi.getCityDetail(cid)
    const d = res?.data || {}
    if (!(form.provinceName || '').trim()) form.provinceName = d.provinceName != null ? String(d.provinceName) : ''
    if (!(form.airportCityName || '').trim()) form.airportCityName = d.cityName != null ? String(d.cityName) : ''
  } catch (_) {
    /* 忽略：无权限或城市已删 */
  }
}

async function loadCities() {
  const res = await adminApi.getCities({ page: 1, size: 500 })
  const payload = res?.data
  cityOptions.value = Array.isArray(payload) ? payload : (payload?.list ?? [])
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const params = {
      page: p,
      size: s,
      cityId: optionalPositiveIntParam(searchForm.cityId),
      airportType: searchForm.airportType || undefined,
      status: searchForm.status || undefined,
      keyword: searchForm.keyword || undefined
    }
    const res = await adminApi.getAirports(params)
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.error(e.message || '机场数据加载失败')
  } finally {
    loading.value = false
  }
}

function resetSearch() {
  searchForm.cityId = ''
  searchForm.airportType = ''
  searchForm.status = ''
  searchForm.keyword = ''
  page.value = 1
  loadData()
}

function resetForm() {
  form.airportName = ''
  form.iataCode = ''
  form.cityId = ''
  form.provinceName = ''
  form.airportCityName = ''
  form.airportType = '民用机场'
  form.status = 'ENABLED'
  form.remark = ''
}

function openCreate() {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  form.airportName = row.airportName || ''
  form.iataCode = row.iataCode || ''
  form.cityId = row.cityId || ''
  form.provinceName = row.provinceName != null ? String(row.provinceName) : ''
  form.airportCityName = row.cityName != null ? String(row.cityName) : ''
  form.airportType = row.airportType || '民用机场'
  form.status = row.status || 'ENABLED'
  form.remark = row.remark || ''
  dialogVisible.value = true
}

async function submitForm() {
  if (!form.airportName || !form.iataCode || !form.cityId) {
    ElMessage.warning('请完整填写机场名称、IATA三字码、所属城市')
    return
  }
  const cid = parsePositiveIntId(form.cityId)
  if (cid == null) {
    ElMessage.warning('请选择有效的所属城市')
    return
  }
  saving.value = true
  try {
    const payload = {
      airportName: form.airportName,
      iataCode: form.iataCode,
      cityId: cid,
      airportType: form.airportType,
      status: form.status,
      remark: form.remark,
      provinceName: (form.provinceName || '').trim(),
      airportCityName: (form.airportCityName || '').trim()
    }
    if (editingId.value) {
      const aid = parsePositiveIntId(editingId.value)
      if (aid == null) {
        ElMessage.error('机场ID无效')
        return
      }
      await adminApi.updateAirport(aid, payload)
      ElMessage.success('机场信息已更新')
    } else {
      await adminApi.createAirport(payload)
      ElMessage.success('机场信息已创建')
    }
    dialogVisible.value = false
    await loadData()
  } catch (e) {
    ElMessage.error(e.message || '保存失败')
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const aid = parsePositiveIntId(row.id)
  if (aid == null) {
    ElMessage.error('机场ID无效')
    return
  }
  const toStatus = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  const tip = toStatus === 'DISABLED' ? '确认禁用该机场？禁用后无法关联新航班。' : '确认启用该机场？'
  try {
    await ElMessageBox.confirm(tip, '提示', { type: 'warning' })
    await adminApi.toggleAirportStatus(aid, toStatus)
    ElMessage.success('状态更新成功')
    await loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e.message || '状态更新失败')
  }
}

async function removeRow(row) {
  const aid = parsePositiveIntId(row.id)
  if (aid == null) {
    ElMessage.error('机场ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(`确认删除机场 ${row.airportName}？`, '删除确认', { type: 'warning' })
    await adminApi.deleteAirport(aid)
    ElMessage.success('删除成功')
    await loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error(e.message || '删除失败')
  }
}

onMounted(async () => {
  await loadCities()
  await loadData()
})
</script>

<style scoped>
.admin-page { max-width: 100%; }
.page-header { margin-bottom: 20px; display: flex; align-items: center; justify-content: space-between; }
.page-title { display: flex; align-items: center; gap: 8px; margin: 0; }
.filter-card { margin-bottom: 20px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
