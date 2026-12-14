<template>
  <div class="admin-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><Picture /></el-icon>
        城市图片管理
      </h2>
      <el-button type="primary" @click="openCreate">新增图片</el-button>
    </div>

    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="城市">
          <el-select
            v-model="searchForm.cityId"
            clearable
            filterable
            placeholder="全部城市"
            style="width: 220px"
            @clear="onSearch"
          >
            <el-option
              v-for="c in cityOptions"
              :key="c.id"
              :label="c.cityName"
              :value="Number(c.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="resetFilter">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="cityName" label="城市" width="120" />
        <el-table-column label="缩略图" width="120">
          <template #default="{ row }">
            <el-image
              v-if="row.imageUrl"
              :src="thumbSrcForTable(row.imageUrl)"
              :preview-src-list="[normalizeImageUrl(row.imageUrl)]"
              fit="cover"
              lazy
              class="thumb"
              preview-teleported
            >
              <template #placeholder>
                <div class="thumb-placeholder" />
              </template>
            </el-image>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="140" />
        <el-table-column prop="imageUrl" label="图片地址" min-width="220" show-overflow-tooltip />
        <el-table-column prop="sourceType" label="来源" width="100" />
        <el-table-column label="主图" width="80">
          <template #default="{ row }">
            <el-tag :type="row.isMain ? 'success' : 'info'">{{ row.isMain ? '是' : '否' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="80" />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status ? 'success' : 'danger'">{{ row.status ? '启用' : '禁用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="170" />
        <el-table-column prop="updateTime" label="更新时间" width="170" />
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="success" @click="setMain(row)" :disabled="row.isMain">设为主图</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          layout="total, sizes, prev, pager, next"
          :page-sizes="[10, 20, 50, 100]"
          @current-change="loadData"
          @size-change="loadData"
        />
      </div>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑城市图片' : '新增城市图片'" width="560px">
      <el-form :model="form" label-width="100px">
        <el-form-item label="城市" required>
          <el-select v-model="form.cityId" filterable placeholder="请选择城市" style="width: 100%" :disabled="!!editingId">
            <el-option v-for="c in cityOptions" :key="c.id" :label="c.cityName" :value="Number(c.id)" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.title" maxlength="100" show-word-limit placeholder="如：城市夜景" />
        </el-form-item>
        <el-form-item label="图片地址" required>
          <el-input v-model="form.imageUrl" placeholder="/jpg/xxx.jpg 或 https://..." />
          <div style="margin-top: 8px">
            <el-upload :show-file-list="false" :http-request="handleUpload" accept="image/*">
              <el-button size="small" :loading="uploading">上传图片并自动填入</el-button>
            </el-upload>
          </div>
        </el-form-item>
        <el-form-item label="来源类型">
          <el-select v-model="form.sourceType" style="width: 100%">
            <el-option label="CITY" value="CITY" />
            <el-option label="STRATEGY" value="STRATEGY" />
            <el-option label="HOTEL" value="HOTEL" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" :max="9999" controls-position="right" />
        </el-form-item>
        <el-form-item label="主图">
          <el-switch v-model="form.isMain" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.status" />
        </el-form-item>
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
import { adminApi, userApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, optionalPositiveIntParam, parsePositiveIntId } from '@/utils/parseIds'

const loading = ref(false)
const list = ref([])
const cityOptions = ref([])
const dialogVisible = ref(false)
const editingId = ref(null)
const page = ref(1)
const size = ref(20)
const total = ref(0)

const searchForm = reactive({ cityId: null })

const form = reactive({
  cityId: null,
  title: '',
  imageUrl: '',
  sourceType: 'CITY',
  sort: 10,
  isMain: false,
  status: true
})
const uploading = ref(false)

/** 列表与预览用的原始可访问 URL（补全相对路径） */
function normalizeImageUrl(url) {
  const raw = String(url || '').trim()
  if (!raw) return ''
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  if (raw.startsWith('/jpg/')) return raw
  return raw.startsWith('/') ? raw : `/${raw}`
}

/**
 * 表格缩略图专用：对外链占位图（如 picsum）改用较小宽高，避免整表拉 800×450 原图导致卡顿。
 */
function thumbSrcForTable(url) {
  const u = normalizeImageUrl(url)
  if (!u) return ''
  if (/picsum\.photos/i.test(u)) {
    return u.replace(/\/\d{2,4}\/\d{2,4}(?=[?#]|$)/, '/160/100')
  }
  return u
}

function onSearch() {
  page.value = 1
  void loadData()
}

function resetFilter() {
  searchForm.cityId = null
  page.value = 1
  void loadData()
}

async function loadCities() {
  try {
    const res = await adminApi.getCities({ page: 1, size: 500 })
    const d = res?.data
    cityOptions.value = Array.isArray(d) ? d : (d?.list ?? [])
  } catch (e) {
    cityOptions.value = []
  }
}

async function loadData() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const params = { page: p, size: s }
    const cid = optionalPositiveIntParam(searchForm.cityId)
    if (cid !== undefined) params.cityId = cid
    const res = await adminApi.getCityImages(params)
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.error(e?.message || '加载失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, {
    cityId: searchForm.cityId || null,
    title: '',
    imageUrl: '',
    sourceType: 'CITY',
    sort: 10,
    isMain: false,
    status: true
  })
  dialogVisible.value = true
}

function openEdit(row) {
  editingId.value = row.id
  Object.assign(form, {
    cityId: parsePositiveIntId(row.cityId),
    title: row.title || '',
    imageUrl: row.imageUrl || '',
    sourceType: row.sourceType || 'CITY',
    sort: Number(row.sort) || 0,
    isMain: !!row.isMain,
    status: row.status !== 0 && row.status !== false
  })
  dialogVisible.value = true
}

async function submit() {
  const cid = parsePositiveIntId(form.cityId)
  if (cid == null) {
    ElMessage.warning('请选择城市')
    return
  }
  if (!form.imageUrl.trim()) {
    ElMessage.warning('请填写图片地址')
    return
  }
  const payload = {
    cityId: cid,
    title: form.title.trim(),
    imageUrl: form.imageUrl.trim(),
    sourceType: form.sourceType,
    sort: form.sort,
    isMain: form.isMain,
    status: form.status
  }
  try {
    if (editingId.value) {
      const iid = parsePositiveIntId(editingId.value)
      if (iid == null) {
        ElMessage.error('图片ID无效')
        return
      }
      await adminApi.updateCityImage(iid, payload)
      ElMessage.success('已更新')
    } else {
      await adminApi.createCityImage(payload)
      ElMessage.success('已创建')
    }
    dialogVisible.value = false
    await loadData()
  } catch (e) {
    ElMessage.error(e?.message || '保存失败')
  }
}

async function handleUpload(request) {
  const file = request?.file
  if (!file) return
  uploading.value = true
  try {
    const res = await userApi.uploadImage(file)
    form.imageUrl = String(res?.url || res?.data?.url || '').trim()
    if (!form.imageUrl) throw new Error('返回URL为空')
    ElMessage.success('上传成功，已自动填入图片地址')
    request.onSuccess?.(res)
  } catch (e) {
    ElMessage.error(e?.message || '上传失败')
    request.onError?.(e)
  } finally {
    uploading.value = false
  }
}

async function setMain(row) {
  const iid = parsePositiveIntId(row.id)
  if (iid == null) {
    ElMessage.error('图片ID无效')
    return
  }
  try {
    await adminApi.setCityImageMain(iid)
    ElMessage.success('已设为主图')
    await loadData()
  } catch (e) {
    ElMessage.error(e?.message || '操作失败')
  }
}

async function remove(row) {
  const iid = parsePositiveIntId(row.id)
  if (iid == null) {
    ElMessage.error('图片ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(`确定删除图片 ID ${iid} 吗？`, '删除确认', { type: 'warning' })
    await adminApi.deleteCityImage(iid)
    ElMessage.success('已删除')
    await loadData()
  } catch (e) {
    if (e !== 'cancel') ElMessage.error('删除失败')
  }
}

onMounted(async () => {
  await loadCities()
  await loadData()
})
</script>

<style scoped>
.admin-page {
  padding: 0 0 24px;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}
.page-title {
  margin: 0;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 20px;
  font-weight: 700;
}
.filter-card {
  margin-bottom: 16px;
}
.thumb {
  width: 72px;
  height: 48px;
  border-radius: 6px;
}
.thumb-placeholder {
  width: 72px;
  height: 48px;
  border-radius: 6px;
  background: linear-gradient(90deg, #f3f4f6 0%, #e5e7eb 50%, #f3f4f6 100%);
  background-size: 200% 100%;
  animation: shimmer 1.1s ease-in-out infinite;
}
@keyframes shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: -100% 0;
  }
}
.pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
.muted {
  color: #9ca3af;
  font-size: 12px;
}
</style>
