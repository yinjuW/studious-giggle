<template>
  <div class="admin-page">
    <div class="page-header">
      <h2 class="page-title"><el-icon><Reading /></el-icon>攻略管理</h2>
      <el-button type="primary" @click="openCreate">新增攻略</el-button>
    </div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="标题"><el-input v-model="searchForm.title" clearable /></el-form-item>
        <el-form-item label="城市ID"><el-input v-model="searchForm.cityId" clearable /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="searchForm.type" clearable placeholder="全部" style="width: 160px">
            <el-option label="城市观光" value="CITY" />
            <el-option label="美食攻略" value="FOOD" />
            <el-option label="酒店住宿" value="HOTEL" />
            <el-option label="其他" value="GUIDE" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadData">查询</el-button>
          <el-button @click="resetSearch">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="90" />
        <el-table-column label="封面" width="100">
          <template #default="{ row }">
            <el-image
              v-if="row.coverImageUrl"
              :src="thumb(row.coverImageUrl)"
              fit="cover"
              class="cover-thumb"
              :preview-src-list="[thumb(row.coverImageUrl)]"
              preview-teleported
            />
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="200" />
        <el-table-column prop="cityName" label="城市" width="120" />
        <el-table-column prop="type" label="类型" width="120">
          <template #default="{ row }">
            {{ strategyTypeLabel(row.type) }}
          </template>
        </el-table-column>
        <el-table-column prop="cityHotelIds" label="关联酒店ID" min-width="140" show-overflow-tooltip />
        <el-table-column prop="viewCount" label="浏览量" width="100" />
        <el-table-column prop="collectCount" label="收藏数" width="100" />
        <el-table-column prop="likeCount" label="点赞数" width="100" />
        <el-table-column prop="status" label="状态" width="100" />
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="warning" @click="toggleStatus(row)">
              {{ row.status === 'ONLINE' ? '下线' : '上线' }}
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑攻略' : '新增攻略'"
      width="640px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="100px">
        <el-form-item label="攻略标题" prop="title">
          <el-input v-model="form.title" placeholder="请输入攻略标题" />
        </el-form-item>
        <el-form-item label="所属城市ID" prop="cityId">
          <el-input v-model="form.cityId" placeholder="请输入城市ID" />
        </el-form-item>
        <el-form-item label="攻略类型" prop="type">
          <el-select v-model="form.type" placeholder="请选择" style="width: 100%">
            <el-option
              v-for="opt in strategyTypeOptions"
              :key="opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="关联酒店">
          <el-input
            v-model="form.cityHotelIds"
            type="textarea"
            :autosize="{ minRows: 2, maxRows: 5 }"
            placeholder="可多选，留空表示不关联"
          />
        </el-form-item>
        <el-form-item label="封面图URL">
          <el-input
            v-model="form.coverImageUrl"
            placeholder="/jpg/xxx.jpg 或 https://...（可选，用于用户端攻略与特价地图）"
          />
          <div style="margin-top: 8px">
            <el-upload :show-file-list="false" :http-request="handleUpload" accept="image/*">
              <el-button size="small" :loading="uploading">上传封面并自动填入</el-button>
            </el-upload>
          </div>
        </el-form-item>
        <el-form-item label="攻略内容" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :autosize="{ minRows: 4, maxRows: 10 }"
            placeholder="请输入攻略内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeDialog">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi, userApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, optionalPositiveIntParam, parsePositiveIntId } from '@/utils/parseIds'

const loading = ref(false)
const list = ref([])
const page = ref(1)
const size = ref(20)
const total = ref(0)
const searchForm = reactive({ title: '', cityId: '', type: '' })

/** 与用户端 /strategies 筛选一致；「其他」落库为 GUIDE */
const STRATEGY_TYPE_VALUES = ['CITY', 'FOOD', 'HOTEL', 'GUIDE']
const strategyTypeOptions = [
  { label: '城市观光', value: 'CITY' },
  { label: '美食攻略', value: 'FOOD' },
  { label: '酒店住宿', value: 'HOTEL' },
  { label: '其他', value: 'GUIDE' }
]

function normalizeTypeForForm(raw) {
  const t = String(raw ?? '')
    .trim()
    .toUpperCase()
  if (STRATEGY_TYPE_VALUES.includes(t)) return t
  return 'GUIDE'
}

function strategyTypeLabel(type) {
  const t = String(type ?? '')
    .trim()
    .toUpperCase()
  if (t === 'CITY') return '城市观光'
  if (t === 'FOOD') return '美食攻略'
  if (t === 'HOTEL') return '酒店住宿'
  if (t === 'GUIDE') return '其他'
  return String(type || '-')
}

const dialogVisible = ref(false)
const submitting = ref(false)
const editingId = ref(null)
const formRef = ref(null)
const form = reactive({
  cityId: '',
  title: '',
  type: 'GUIDE',
  cityHotelIds: '',
  coverImageUrl: '',
  content: ''
})
const uploading = ref(false)

const formRules = {
  title: [{ required: true, message: '请输入攻略标题', trigger: 'blur' }],
  cityId: [{ required: true, message: '请输入所属城市ID', trigger: 'blur' }],
  type: [{ required: true, message: '请选择攻略类型', trigger: 'change' }],
  content: [{ required: true, message: '请输入攻略内容', trigger: 'blur' }]
}

function thumb(url) {
  const raw = String(url || '').trim()
  if (!raw) return ''
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  if (raw.startsWith('/jpg/')) return raw
  return raw.startsWith('/') ? raw : `/${raw}`
}

function resetSearch() {
  Object.assign(searchForm, { title: '', cityId: '', type: '' })
  page.value = 1
  loadData()
}

function resetForm() {
  Object.assign(form, {
    cityId: '',
    title: '',
    type: 'GUIDE',
    cityHotelIds: '',
    coverImageUrl: '',
    content: ''
  })
}

function openCreate() {
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function closeDialog() {
  dialogVisible.value = false
  editingId.value = null
}

async function openEdit(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('攻略ID无效')
    return
  }
  editingId.value = sid
  try {
    const res = await adminApi.getStrategyDetail(sid)
    const d = res.data || {}
    Object.assign(form, {
      cityId: String(d.cityId ?? ''),
      title: d.title || '',
      type: normalizeTypeForForm(d.type),
      cityHotelIds: d.cityHotelIds != null && d.cityHotelIds !== '' ? String(d.cityHotelIds) : '',
      coverImageUrl: d.coverImageUrl || '',
      content: d.content || ''
    })
    dialogVisible.value = true
  } catch (e) {
    ElMessage.error(e?.message || '加载攻略失败')
    editingId.value = null
  }
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getStrategies({
      page: p,
      size: s,
      title: searchForm.title || undefined,
      cityId: optionalPositiveIntParam(searchForm.cityId),
      type: searchForm.type || undefined
    })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } finally {
    loading.value = false
  }
}

async function submitForm() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  submitting.value = true
  try {
    const cityId = parsePositiveIntId(form.cityId)
    if (cityId == null) {
      ElMessage.warning('所属城市ID须为正整数')
      return
    }
    const payload = {
      cityId,
      title: form.title.trim(),
      content: form.content,
      type: form.type,
      coverImageUrl: (form.coverImageUrl || '').trim(),
      cityHotelIds: (form.cityHotelIds || '').trim()
    }
    if (editingId.value) {
      const sid = parsePositiveIntId(editingId.value)
      if (sid == null) {
        ElMessage.error('攻略ID无效')
        return
      }
      await adminApi.updateStrategy(sid, payload)
      ElMessage.success('已保存')
    } else {
      await adminApi.createStrategy(payload)
      ElMessage.success('创建成功')
    }
    closeDialog()
    await loadData()
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

async function handleUpload(request) {
  const file = request?.file
  if (!file) return
  uploading.value = true
  try {
    const res = await userApi.uploadImage(file)
    form.coverImageUrl = String(res?.url || res?.data?.url || '').trim()
    if (!form.coverImageUrl) throw new Error('返回URL为空')
    ElMessage.success('上传成功，已自动填入封面地址')
    request.onSuccess?.(res)
  } catch (e) {
    ElMessage.error(e?.message || '上传失败')
    request.onError?.(e)
  } finally {
    uploading.value = false
  }
}

async function toggleStatus(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('攻略ID无效')
    return
  }
  const next = row.status === 'ONLINE' ? 'OFFLINE' : 'ONLINE'
  try {
    await adminApi.toggleStrategyStatus(sid, next)
    ElMessage.success(next === 'ONLINE' ? '已上线' : '已下线')
    await loadData()
  } catch (e) {
    ElMessage.error(e?.message || '操作失败')
  }
}

async function handleDelete(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('攻略ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(`确定删除（下线）攻略「${row.title}」吗？`, '确认', { type: 'warning' })
    await adminApi.deleteStrategy(sid)
    ElMessage.success('已删除')
    await loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error('删除失败')
  }
}

onMounted(loadData)
</script>

<style scoped>
.admin-page {
  max-width: 100%;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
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
.cover-thumb {
  width: 64px;
  height: 40px;
  border-radius: 6px;
}
.muted {
  color: #9ca3af;
  font-size: 12px;
}
</style>
