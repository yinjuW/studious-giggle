<template>
  <div class="page-card">
    <h2 class="title">我的收藏</h2>
    <el-table :data="pagedRows" v-loading="loading" stripe>
      <el-table-column prop="title" label="攻略标题" min-width="220" />
      <el-table-column prop="cityName" label="城市" width="140" />
      <el-table-column prop="type" label="类型" width="140" />
      <el-table-column prop="collectTime" label="收藏时间" width="180" />
      <el-table-column label="操作" width="250">
        <template #default="{ row }">
          <el-button size="small" @click="preview(row)">详情预览</el-button>
          <el-button size="small" type="primary" plain @click="goStrategies">前往攻略页</el-button>
          <el-button size="small" type="danger" plain @click="remove(row)">取消收藏</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="total > 0" class="pager">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        layout="total, sizes, prev, pager, next"
        :page-sizes="[10, 20, 50, 100, 200]"
      />
    </div>

    <el-drawer v-model="previewVisible" title="攻略预览" size="40%">
      <div v-if="previewLoading" class="loading-wrap">加载中...</div>
      <template v-else-if="previewData">
        <h3 class="preview-title">{{ previewData.title }}</h3>
        <div class="preview-meta">
          <span>{{ previewData.cityName || '-' }}</span>
          <span>·</span>
          <span>类型 {{ previewData.type || '-' }}</span>
          <span>·</span>
          <span>浏览 {{ previewData.viewCount || 0 }}</span>
          <span>·</span>
          <span>点赞 {{ previewData.likeCount || 0 }}</span>
        </div>
        <p class="preview-content">{{ previewData.content || previewData.summary || '暂无内容' }}</p>
      </template>
      <template #footer>
        <el-button @click="previewVisible = false">关闭</el-button>
        <el-button type="danger" @click="goStrategies">去攻略页查看</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { strategyApi } from '@/api'
import { ElMessage } from 'element-plus'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'

const router = useRouter()
const rows = ref([])
const page = ref(1)
const size = ref(20)
const loading = ref(false)
const previewVisible = ref(false)
const previewData = ref(null)
const previewLoading = ref(false)

const total = computed(() => rows.value.length)

const pagedRows = computed(() => {
  const start = (page.value - 1) * size.value
  return rows.value.slice(start, start + size.value)
})

watch(total, (n) => {
  if (n > 0 && (page.value - 1) * size.value >= n) page.value = 1
})

async function load() {
  loading.value = true
  try {
    const res = await strategyApi.myCollections()
    rows.value = Array.isArray(res.data) ? res.data : []
    if ((page.value - 1) * size.value >= rows.value.length) page.value = 1
  } finally {
    loading.value = false
  }
}

async function remove(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('数据异常，无法取消收藏')
    return
  }
  await strategyApi.uncollect(sid)
  ElMessage.success('已取消收藏')
  await load()
}

async function preview(row) {
  const sid = parsePositiveIntId(row.id)
  if (sid == null) {
    ElMessage.error('数据异常，无法加载预览')
    return
  }
  previewVisible.value = true
  previewLoading.value = true
  try {
    const res = await strategyApi.detail(sid)
    previewData.value = res.data || row
  } finally {
    previewLoading.value = false
  }
}

function goStrategies() {
  void routerPushSafe(router, '/strategies')
}

load()
</script>

<style scoped>
.page-card { background: #fff; border-radius: 10px; padding: 20px; box-shadow: 0 2px 12px rgba(0,0,0,.05); }
.title { margin: 0 0 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
.loading-wrap { color: #6b7280; }
.preview-title { margin: 0 0 8px; font-size: 20px; color: #111827; }
.preview-meta { color: #6b7280; display: flex; gap: 8px; margin-bottom: 12px; font-size: 13px; }
.preview-content { margin: 0; color: #374151; white-space: pre-wrap; line-height: 1.8; }
</style>
