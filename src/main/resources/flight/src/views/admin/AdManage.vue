<template>
  <div class="ad-manage-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><Bell /></el-icon>
        公告位管理
      </h2>
      <el-button type="primary" @click="openCreateDialog">
        <el-icon><Plus /></el-icon>
        新增公告
      </el-button>
    </div>

    <el-alert
      title="首页轮播请选择板块「首页轮播（MAIN）」：上传图片或粘贴图片 URL 后发布即可生效。板块「航司公告（NOTICE）」的「跳转链接」请用下拉选常用页面，或选「自定义」填外链/详情路径；不设置则点击进本条公告详情。"
      type="info"
      :closable="false"
      show-icon
      style="margin-bottom: 16px"
    />

    <el-card class="table-card">
      <el-table :data="adList" stripe v-loading="loading">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="title" label="标题" min-width="220" />
        <el-table-column prop="adType" label="板块" width="140">
          <template #default="{ row }">
            <el-tag :type="tagTypeByAdType(row.adType)">
              {{ adTypeLabel(row.adType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="图片" width="130">
          <template #default="{ row }">
            <el-image
              v-if="row.imageUrl"
              :src="toPreviewUrl(row.imageUrl)"
              fit="cover"
              class="thumb"
              :preview-src-list="[toPreviewUrl(row.imageUrl)]"
              preview-teleported
            />
            <span v-else class="muted">未设置</span>
          </template>
        </el-table-column>
        <el-table-column prop="imageUrl" label="图片地址" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="line-ellipsis">{{ row.imageUrl || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="linkUrl" label="跳转链接" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="line-ellipsis">{{ row.linkUrl || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="90" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status ? 'success' : 'info'">
              {{ row.status ? '已发布' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openEditDialog(row)">编辑</el-button>
            <el-button type="success" link @click="togglePublish(row)">
              {{ row.status ? '下线' : '发布' }}
            </el-button>
            <el-button type="danger" link @click="removeAd(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑公告' : '新增公告'" width="620px">
      <el-form :model="formData" label-width="90px">
        <el-form-item label="标题">
          <el-input v-model="formData.title" maxlength="100" show-word-limit placeholder="请输入标题" />
        </el-form-item>
        <el-form-item label="展示板块">
          <el-select v-model="formData.adType" style="width: 100%">
            <el-option label="首页轮播（MAIN）" value="MAIN" />
            <el-option label="侧栏展示（RIGHT）" value="RIGHT" />
            <el-option label="航司公告（NOTICE）" value="NOTICE" />
          </el-select>
        </el-form-item>
        <el-form-item label="配图">
          <div class="image-field">
            <el-upload
              class="ad-image-upload"
              :show-file-list="false"
              accept="image/jpeg,image/png,image/webp,image/gif"
              :http-request="handleImageUpload"
            >
              <el-button type="primary" :loading="uploading">
                <el-icon><Upload /></el-icon>
                上传图片
              </el-button>
            </el-upload>
            <span class="upload-hint">将保存到服务器并自动填入下方地址；也可直接粘贴外链。</span>
          </div>
          <el-input
            v-model="formData.imageUrl"
            class="image-url-input"
            placeholder="上传后自动填入，或粘贴 /uploads/images/... 、/jpg/... 、https://..."
          />
          <div v-if="formData.imageUrl.trim()" class="image-preview-wrap">
            <el-image
              :src="toPreviewUrl(formData.imageUrl)"
              fit="contain"
              class="form-preview"
              :preview-src-list="[toPreviewUrl(formData.imageUrl)]"
              preview-teleported
            />
          </div>
        </el-form-item>
        <el-form-item label="跳转链接">
          <el-select
            v-model="linkPreset"
            placeholder="选择常用页面，或选最后一项自定义"
            style="width: 100%"
            @change="onLinkPresetSelect"
          >
            <el-option
              v-for="opt in linkPresetOptions"
              :key="opt.value === '' ? '__empty__' : opt.value"
              :label="opt.label"
              :value="opt.value"
            />
          </el-select>
          <div v-if="linkPreset === LINK_PRESET_CUSTOM" class="link-custom-wrap">
            <el-input
              v-model="formData.linkUrl"
              type="textarea"
              :rows="2"
              maxlength="500"
              show-word-limit
              placeholder="例：https://example.com；站内带参数 /flights?tripType=ONEWAY；或 展示文案|https://..."
            />
          </div>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="formData.sort" :min="0" :max="9999" controls-position="right" />
        </el-form-item>
        <el-form-item label="内容">
          <el-input
            v-model="formData.content"
            type="textarea"
            :rows="4"
            maxlength="500"
            show-word-limit
            placeholder="可填写副标题/备注；首页轮播主要读取标题和图片"
          />
        </el-form-item>
        <el-form-item label="发布状态">
          <el-switch v-model="formData.status" active-text="已发布" inactive-text="草稿" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveAd">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adApi, userApi } from '@/api'
import { parsePositiveIntId } from '@/utils/parseIds'

/** 与 router 中 MainLayout 子路由一致（用户端前台），非仅三个页面 */
const LINK_PRESET_CUSTOM = '__custom__'
const linkPresetOptions = Object.freeze([
  { label: '不设置（NOTICE：点击进本条公告详情）', value: '' },
  { label: '首页', value: '/home' },
  { label: '航班查询', value: '/flights' },
  { label: '旅游攻略（乘客端列表 /strategies）', value: '/strategies' },
  { label: '航司公告列表', value: '/notices' },
  { label: '航班动态', value: '/flight-status' },
  { label: '特价地图', value: '/map' },
  { label: '出行须知', value: '/travel-tips' },
  { label: '退改签服务', value: '/refund-change' },
  { label: '额外行李托运', value: '/extra-baggage' },
  { label: '特殊旅客服务', value: '/special-passenger' },
  { label: '自定义（外链、带参数路径、攻略/公告详情 ID 等）', value: LINK_PRESET_CUSTOM }
])

const presetPathSet = new Set(
  linkPresetOptions.map((o) => o.value).filter((v) => v && v !== LINK_PRESET_CUSTOM)
)

const BACKEND_ORIGIN = 'http://localhost:8080'
const loading = ref(false)
const uploading = ref(false)
const dialogVisible = ref(false)
const editingId = ref(null)
const adList = ref([])
/** 跳转：下拉预设值；自定义时与 formData.linkUrl 一致 */
const linkPreset = ref('')

const formData = reactive({
  title: '',
  content: '',
  adType: 'MAIN',
  imageUrl: '',
  linkUrl: '',
  sort: 10,
  status: true
})

function adTypeLabel(type) {
  if (type === 'MAIN') return '首页轮播'
  if (type === 'RIGHT') return '侧栏展示'
  if (type === 'NOTICE') return '航司公告'
  return type || '-'
}

function tagTypeByAdType(type) {
  if (type === 'MAIN') return 'primary'
  if (type === 'RIGHT') return 'success'
  if (type === 'NOTICE') return 'warning'
  return 'info'
}

function linkUrlToPreset(url) {
  const raw = String(url ?? '').trim()
  if (!raw) return ''
  if (raw.includes('|')) return LINK_PRESET_CUSTOM
  if (presetPathSet.has(raw)) return raw
  return LINK_PRESET_CUSTOM
}

function onLinkPresetSelect(val) {
  if (val === LINK_PRESET_CUSTOM) return
  formData.linkUrl = val
}

function toPreviewUrl(url) {
  if (!url) return ''
  const raw = String(url).trim()
  if (!raw) return ''
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  return raw.startsWith('/') ? `${BACKEND_ORIGIN}${raw}` : `${BACKEND_ORIGIN}/${raw}`
}

async function handleImageUpload(request) {
  const file = request?.file
  if (!file) return
  uploading.value = true
  try {
    const res = await userApi.uploadImage(file)
    const url = String(res?.url || res?.data?.url || '').trim()
    if (!url) throw new Error('返回 URL 为空')
    formData.imageUrl = url
    ElMessage.success('上传成功')
    request.onSuccess?.(res)
  } catch (e) {
    ElMessage.error(e?.message || '上传失败')
    request.onError?.(e)
  } finally {
    uploading.value = false
  }
}

async function loadAds() {
  loading.value = true
  try {
    const res = await adApi.adminList()
    const list = Array.isArray(res.data) ? res.data : []
    adList.value = list.map(item => ({
      id: item.id,
      title: item.title || '未命名',
      content: item.content || '',
      adType: item.adType || 'MAIN',
      imageUrl: item.imageUrl || '',
      linkUrl: item.linkUrl || '',
      sort: Number(item.sort) || 0,
      status: item.status === undefined ? true : !!item.status,
      createTime: item.createTime || '-'
    }))
  } catch (error) {
    console.error('加载公告位数据失败:', error)
    ElMessage.error(error?.message || '加载失败')
    adList.value = []
  } finally {
    loading.value = false
  }
}

function openCreateDialog() {
  editingId.value = null
  Object.assign(formData, {
    title: '',
    content: '',
    adType: 'MAIN',
    imageUrl: '',
    linkUrl: '',
    sort: 10,
    status: true
  })
  linkPreset.value = ''
  dialogVisible.value = true
}

function openEditDialog(row) {
  editingId.value = row.id
  Object.assign(formData, {
    title: row.title,
    content: row.content,
    adType: row.adType,
    imageUrl: row.imageUrl || '',
    linkUrl: row.linkUrl || '',
    sort: Number(row.sort) || 0,
    status: row.status
  })
  linkPreset.value = linkUrlToPreset(row.linkUrl || '')
  dialogVisible.value = true
}

async function saveAd() {
  if (!formData.title.trim()) {
    ElMessage.warning('请输入标题')
    return
  }
  if (!formData.imageUrl.trim() && formData.adType === 'MAIN') {
    ElMessage.warning('首页轮播（MAIN）请上传图片或填写图片地址')
    return
  }

  const payload = {
    title: formData.title.trim(),
    content: formData.content?.trim() || '',
    adType: formData.adType,
    imageUrl: formData.imageUrl?.trim() || '',
    linkUrl: formData.linkUrl?.trim() || '',
    sort: Number(formData.sort) || 0,
    status: !!formData.status
  }
  try {
    if (editingId.value) {
      const aid = parsePositiveIntId(editingId.value)
      if (aid == null) {
        ElMessage.error('记录 ID 无效')
        return
      }
      await adApi.update(aid, payload)
      ElMessage.success('已更新')
    } else {
      await adApi.create(payload)
      ElMessage.success('已创建')
    }
    dialogVisible.value = false
    await loadAds()
  } catch (error) {
    ElMessage.error(error?.message || '保存失败')
  }
}

async function togglePublish(row) {
  const aid = parsePositiveIntId(row.id)
  if (aid == null) {
    ElMessage.error('记录 ID 无效')
    return
  }
  try {
    await adApi.update(aid, {
      title: row.title,
      content: row.content || '',
      adType: row.adType,
      imageUrl: row.imageUrl || '',
      linkUrl: row.linkUrl || '',
      sort: Number(row.sort) || 0,
      status: !row.status
    })
    ElMessage.success(!row.status ? '已发布' : '已下线')
    await loadAds()
  } catch (error) {
    ElMessage.error(error?.message || '状态更新失败')
  }
}

async function removeAd(row) {
  const aid = parsePositiveIntId(row.id)
  if (aid == null) {
    ElMessage.error('记录 ID 无效')
    return
  }
  try {
    await ElMessageBox.confirm(`确定删除「${row.title}」吗？`, '删除确认', { type: 'warning' })
    await adApi.remove(aid)
    ElMessage.success('删除成功')
    await loadAds()
  } catch (error) {
    if (error !== 'cancel') ElMessage.error('删除失败')
  }
}

onMounted(() => {
  loadAds()
})
</script>

<style scoped>
.ad-manage-page {
  min-width: 920px;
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

.table-card {
  margin-bottom: 16px;
}

.thumb {
  width: 96px;
  height: 54px;
  border-radius: 6px;
  border: 1px solid #e5e7eb;
}

.line-ellipsis {
  display: inline-block;
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.muted {
  color: #9ca3af;
  font-size: 12px;
}

.image-field {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.ad-image-upload {
  display: inline-flex;
}

.upload-hint {
  font-size: 12px;
  color: #6b7280;
  line-height: 1.4;
}

.image-url-input {
  width: 100%;
}

.image-preview-wrap {
  margin-top: 10px;
}

.form-preview {
  max-width: 100%;
  max-height: 160px;
  border-radius: 8px;
  border: 1px solid #e5e7eb;
  background: #f9fafb;
}

.link-custom-wrap {
  margin-top: 10px;
}
</style>
