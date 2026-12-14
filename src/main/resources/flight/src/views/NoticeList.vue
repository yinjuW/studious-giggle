<template>
  <div class="notice-list-page">
    <div class="page-card">
      <h1 class="page-title">航司公告</h1>
      <p class="page-desc">以下为运营配置的公告信息（数据来自后台公告板块 NOTICE）。</p>
      <p v-if="!loading && usingFallback" class="page-hint">
        当前暂无已发布的后台公告，以下为通用乘机提示；管理员可在「后台 → 公告位管理」发布 NOTICE 板块内容。
      </p>
      <el-skeleton v-if="loading" :rows="6" animated />
      <ul v-else class="notice-ul">
        <li v-for="(item, idx) in items" :key="item.id != null ? item.id : `fb-${idx}`" class="notice-li">
          <a
            v-if="item.id != null && isNoticeExternal(item)"
            class="notice-link"
            :href="resolveNoticeLink(item.linkUrl)"
            target="_blank"
            rel="noopener noreferrer"
          >
            <span class="notice-title">{{ item.title }}</span>
            <span class="notice-time">{{ item.createTime || '' }}</span>
          </a>
          <router-link
            v-else-if="item.id != null && isNoticeInternalJump(item)"
            class="notice-link"
            :to="noticeInternalTo(item)"
          >
            <span class="notice-title">{{ item.title }}</span>
            <span class="notice-time">{{ item.createTime || '' }}</span>
          </router-link>
          <router-link v-else-if="item.id != null" :to="`/notices/${item.id}`" class="notice-link">
            <span class="notice-title">{{ item.title }}</span>
            <span class="notice-time">{{ item.createTime || '' }}</span>
          </router-link>
          <div v-else class="notice-static">
            <span class="notice-title">{{ item.title }}</span>
            <span class="notice-time muted-label">提示</span>
          </div>
        </li>
      </ul>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { adApi } from '@/api'
import { NOTICE_FALLBACK_ROWS } from '@/constants/defaultNotices'

const loading = ref(true)
const items = ref([])
const usingFallback = ref(false)

function resolveNoticeLink(raw) {
  const parts = String(raw ?? '').split('|')
  return (parts.length > 1 ? parts[1] : parts[0] || '').trim()
}

function isNoticeExternal(item) {
  const h = resolveNoticeLink(item?.linkUrl)
  return !!h && /^https?:\/\//i.test(h)
}

function isNoticeInternalJump(item) {
  const h = resolveNoticeLink(item?.linkUrl)
  return !!h && !/^https?:\/\//i.test(h)
}

function noticeInternalTo(item) {
  const h = resolveNoticeLink(item?.linkUrl)
  if (!h) return '/notices'
  return h.startsWith('/') ? h : `/${h}`
}

const fallbackRows = () =>
  NOTICE_FALLBACK_ROWS.map((r) => ({
    id: r.id,
    title: r.title,
    createTime: r.createTime || '',
    linkUrl: ''
  }))

onMounted(async () => {
  loading.value = true
  usingFallback.value = false
  try {
    const res = await adApi.getAds('NOTICE')
    const raw = Array.isArray(res?.data) ? res.data : []
    const mapped = raw
      .map((row) => ({
        id: row.id,
        title: (row.title || '公告').trim() || '公告',
        createTime: row.createTime || row.create_time || '',
        linkUrl: row.linkUrl || ''
      }))
      .filter((x) => x.title)
    if (mapped.length) {
      items.value = mapped
    } else {
      items.value = fallbackRows()
      usingFallback.value = true
    }
  } catch {
    items.value = fallbackRows()
    usingFallback.value = true
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.notice-list-page {
  max-width: 1200px;
}
.page-card {
  background: #fff;
  border-radius: 10px;
  padding: 22px;
  box-shadow: 0 2px 12px rgba(0, 0, 0, 0.05);
}
.page-title {
  margin: 0 0 8px;
  font-size: 22px;
  font-weight: 800;
  color: #111827;
}
.page-desc {
  margin: 0 0 18px;
  color: #6b7280;
  font-size: 13px;
}
.page-hint {
  margin: 0 0 14px;
  padding: 10px 12px;
  font-size: 13px;
  line-height: 1.55;
  color: #92400e;
  background: #fffbeb;
  border: 1px solid #fde68a;
  border-radius: 8px;
}
.notice-ul {
  list-style: none;
  margin: 0;
  padding: 0;
}
.notice-li {
  border-bottom: 1px solid #f3f4f6;
}
.notice-link {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 14px 4px;
  text-decoration: none;
  color: #374151;
  transition: color 0.2s ease;
}
.notice-link:hover {
  color: #e31837;
}
.notice-static {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  padding: 14px 4px;
  color: #4b5563;
  font-size: 14px;
}
.muted-label {
  font-size: 12px;
  color: #9ca3af;
  white-space: nowrap;
}
.notice-title {
  font-weight: 600;
  flex: 1;
}
.notice-time {
  font-size: 12px;
  color: #9ca3af;
  white-space: nowrap;
}
</style>
