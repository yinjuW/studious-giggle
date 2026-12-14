<template>
  <div class="notice-detail-page">
    <div class="page-card" v-loading="loading">
      <el-button text type="primary" @click="void routerPushSafe(router, '/notices')">← 返回公告列表</el-button>
      <h1 class="page-title">{{ detail.title || '公告详情' }}</h1>
      <p class="meta">{{ detail.createTime || '' }}</p>
      <div class="body">
        <p v-if="detail.summary">{{ detail.summary }}</p>
        <p v-else class="muted">暂无正文，请以航司最新通知为准。</p>
        <div v-if="detail.linkHref" class="actions">
          <el-button type="danger" @click="go(detail.linkHref)">查看关联服务</el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { adApi } from '@/api'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'

const route = useRoute()
const router = useRouter()
const loading = ref(true)
const list = ref([])

const id = computed(() => parsePositiveIntId(route.params.id))

const detail = computed(() => {
  if (id.value == null) {
    return { title: '', createTime: '', summary: '', linkHref: '' }
  }
  const row = list.value.find(x => Number(x.id) === id.value)
  if (!row) return { title: '', createTime: '', summary: '', linkHref: '' }
  const title = row.title || ''
  const linkRaw = row.linkUrl || ''
  const parts = String(linkRaw).split('|')
  const linkHref = parts.length > 1 ? parts[1] : parts[0] || ''
  const sub = String(title).includes('|') ? String(title).split('|').slice(1).join('|').trim() : ''
  return {
    title: String(title).split('|')[0].trim() || title,
    createTime: row.createTime || row.create_time || '',
    summary: sub || '请通过下方入口前往相关服务页面查看细则。',
    linkHref
  }
})

function go(href) {
  if (!href) return
  if (href.startsWith('/')) {
    void routerPushSafe(router, href)
    return
  }
  window.open(href, '_blank', 'noopener,noreferrer')
}

async function load() {
  loading.value = true
  try {
    const res = await adApi.getAds('NOTICE')
    list.value = Array.isArray(res.data) ? res.data : []
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(() => route.params.id, load)
</script>

<style scoped>
.notice-detail-page {
  max-width: 800px;
}
.page-card {
  background: #fff;
  border-radius: 10px;
  padding: 22px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.page-title {
  margin: 12px 0 6px;
  font-size: 22px;
  font-weight: 800;
  color: #111827;
}
.meta {
  margin: 0 0 16px;
  font-size: 13px;
  color: #9ca3af;
}
.body {
  line-height: 1.75;
  color: #374151;
  font-size: 14px;
}
.muted {
  color: #9ca3af;
}
.actions {
  margin-top: 18px;
}
</style>
