<template>
  <section class="detail-page">
    <div class="detail-header">
      <el-button text class="back-btn" @click="goBack">
        <el-icon><ArrowLeft /></el-icon>
        返回攻略列表
      </el-button>
      <h1 class="detail-title">{{ detail.title || '攻略详情' }}</h1>
    </div>

    <div v-loading="loading" class="detail-card">
      <template v-if="detail.id">
        <div class="detail-cover">
          <img
            v-if="detail.coverImageUrl && !coverLoadFailed"
            :src="coverUrl"
            :alt="detail.title || '攻略封面'"
            @error="handleImgError"
          />
          <div v-else class="cover-fallback">{{ (detail.title || '').slice(0, 1) }}</div>
        </div>

        <div class="detail-meta">
          <div class="meta-item"><el-icon><Location /></el-icon>{{ detail.cityName || '未知城市' }}</div>
          <div class="meta-item"><el-icon><CollectionTag /></el-icon>{{ typeLabel(detail.type) }}</div>
          <div class="meta-item"><el-icon><View /></el-icon>{{ detail.viewCount ?? 0 }}</div>
          <div class="meta-item"><el-icon><Star /></el-icon>{{ likeCount }}</div>
          <div class="meta-item"><el-icon><Collection /></el-icon>{{ collectCount }}</div>
        </div>

        <article class="detail-content">
          <p v-for="(p, idx) in paragraphs" :key="idx">{{ p }}</p>
        </article>

        <div class="action-bar">
          <el-button type="danger" plain :loading="actingLike" @click="handleLike">
            {{ liked ? '取消点赞' : '点赞' }}
          </el-button>
          <el-button type="danger" :loading="actingCollect" @click="handleCollect">
            {{ collected ? '取消收藏' : '收藏攻略' }}
          </el-button>
        </div>
      </template>
      <el-empty v-else-if="!loading" description="未找到该攻略内容" />
    </div>
  </section>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'
import { ElMessage } from 'element-plus'
import { strategyApi } from '@/api'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const coverLoadFailed = ref(false)
const actingLike = ref(false)
const actingCollect = ref(false)
const liked = ref(false)
const collected = ref(false)
const detail = reactive({})

const likeCount = computed(() => Number(detail.likeCount || 0))
const collectCount = computed(() => Number(detail.collectCount || 0))
const paragraphs = computed(() => {
  const text = String(detail.content || '').trim()
  if (!text) return ['暂无详细内容。']
  return text.split(/\n+/).filter(Boolean)
})
const coverUrl = computed(() => {
  const raw = String(detail.coverImageUrl || '').trim()
  if (!raw) return ''
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  if (raw.startsWith('/jpg/')) return raw
  return raw.startsWith('/') ? raw : `/${raw}`
})

function typeLabel(type) {
  if (type === 'CITY') return '城市观光'
  if (type === 'FOOD') return '美食攻略'
  if (type === 'HOTEL') return '酒店住宿'
  if (type === 'GUIDE') return '其他'
  return type || '综合攻略'
}

function strategyId() {
  return parsePositiveIntId(route.params.id)
}

function goBack() {
  void routerPushSafe(router, '/strategies')
}

function handleImgError(event) {
  const el = event?.target
  if (!el) {
    coverLoadFailed.value = true
    return
  }
  if (el.dataset.fallbackStage === 'ad3') {
    coverLoadFailed.value = true
    return
  }
  el.dataset.fallbackStage = 'ad3'
  el.src = '/jpg/ad3.jpg'
}

function syncDetail(data) {
  coverLoadFailed.value = false
  Object.keys(detail).forEach(key => delete detail[key])
  Object.assign(detail, data || {})
}

async function loadDetail() {
  const sid = strategyId()
  if (sid == null) {
    syncDetail({})
    liked.value = false
    ElMessage.warning('攻略ID无效')
    return
  }
  loading.value = true
  try {
    const res = await strategyApi.detail(sid)
    const data = res?.data ?? res
    syncDetail(data || {})
  } catch (error) {
    ElMessage.error(error?.message || '加载攻略详情失败')
    syncDetail({})
  } finally {
    loading.value = false
  }
}

async function loadCollectedState() {
  const sid = strategyId()
  if (sid == null) {
    collected.value = false
    return
  }
  try {
    const res = await strategyApi.myCollections()
    const data = Array.isArray(res.data) ? res.data : []
    collected.value = data.some(item => Number(item.id) === sid)
  } catch (error) {
    collected.value = false
  }
}

async function handleLike() {
  if (!detail.id) return
  actingLike.value = true
  try {
    if (liked.value) {
      await strategyApi.unlike(detail.id)
      detail.likeCount = Math.max(0, Number(detail.likeCount || 1) - 1)
      liked.value = false
      ElMessage.success('已取消点赞')
    } else {
      await strategyApi.like(detail.id)
      detail.likeCount = Number(detail.likeCount || 0) + 1
      liked.value = true
      ElMessage.success('点赞成功')
    }
  } catch (error) {
    ElMessage.error(error?.message || '操作失败')
  } finally {
    actingLike.value = false
  }
}

async function handleCollect() {
  if (!detail.id) return
  actingCollect.value = true
  try {
    if (collected.value) {
      await strategyApi.uncollect(detail.id)
      detail.collectCount = Math.max(0, Number(detail.collectCount || 1) - 1)
      collected.value = false
      ElMessage.success('已取消收藏')
    } else {
      await strategyApi.collect(detail.id)
      detail.collectCount = Number(detail.collectCount || 0) + 1
      collected.value = true
      ElMessage.success('收藏成功')
    }
  } catch (error) {
    ElMessage.error(error?.message || '操作失败')
  } finally {
    actingCollect.value = false
  }
}

onMounted(async () => {
  await loadDetail()
  await loadCollectedState()
})

watch(
  () => route.params.id,
  async () => {
    await loadDetail()
    await loadCollectedState()
  }
)
</script>

<style scoped>
.detail-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding-bottom: 8px;
}

.detail-header {
  display: flex;
  align-items: center;
  gap: 12px;
}

.back-btn {
  color: #18589f;
}

.detail-title {
  margin: 0;
  color: #111827;
  font-size: 28px;
  font-weight: 700;
  line-height: 1.3;
}

.detail-card {
  background: #fff;
  border-radius: 14px;
  border: 1px solid #e9edf3;
  overflow: hidden;
  box-shadow: 0 12px 28px rgba(15, 23, 42, 0.06);
}

.detail-cover {
  width: 100%;
  height: 320px;
  background: #f3f4f6;
}

.detail-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cover-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #e31c3d;
  font-size: 54px;
  font-weight: 700;
}

.detail-meta {
  padding: 14px 20px;
  border-bottom: 1px solid #eef2f7;
  background: #f8fafc;
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
}

.meta-item {
  font-size: 13px;
  color: #4b5563;
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.detail-content {
  padding: 20px;
  color: #1f2937;
  line-height: 1.85;
  font-size: 15px;
}

.detail-content p + p {
  margin-top: 12px;
}

.action-bar {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  align-items: center;
  gap: 12px;
  padding: 16px 20px 20px;
  border-top: 1px solid #eef2f7;
  background: #fafbfc;
}

@media (max-width: 768px) {
  .detail-title {
    font-size: 22px;
  }

  .detail-cover {
    height: 220px;
  }
}
</style>
