<template>
  <div class="message-center-page">
    <div class="page-card">
      <div class="header-row">
        <h2>消息中心</h2>
        <el-tag type="danger" effect="light">未读 {{ unreadCount }}</el-tag>
      </div>

      <div class="toolbar">
        <el-tabs v-model="readStatus" @tab-change="loadMessages">
          <el-tab-pane label="全部" name="ALL" />
          <el-tab-pane label="未读" name="UNREAD" />
          <el-tab-pane label="已读" name="READ" />
        </el-tabs>
        <el-select v-model="messageType" clearable placeholder="消息类型" style="width: 180px" @change="loadMessages">
          <el-option label="航班动态" value="FLIGHT_DYNAMIC" />
          <el-option label="订单通知" value="ORDER" />
          <el-option label="系统通知" value="SYSTEM" />
        </el-select>
      </div>

      <el-table :data="messages" v-loading="loading" empty-text="暂无消息">
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.isRead ? 'info' : 'danger'" size="small">{{ row.isRead ? '已读' : '未读' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="title" label="标题" min-width="160">
          <template #default="{ row }">
            <span :class="{ unread: !row.isRead }">{{ row.title }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="messageType" label="类型" width="120" />
        <el-table-column prop="createTime" label="时间" width="180" />
        <el-table-column label="操作" width="220">
          <template #default="{ row }">
            <el-button size="small" @click="openDetail(row)">查看详情</el-button>
            <el-button
              v-if="!row.isRead"
              size="small"
              type="primary"
              plain
              @click="markRead(row)"
            >
              标记已读
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="detailVisible" title="消息详情" width="680px">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="标题" :span="2">{{ current.title || '-' }}</el-descriptions-item>
        <el-descriptions-item label="类型">{{ current.messageType || '-' }}</el-descriptions-item>
        <el-descriptions-item label="时间">{{ current.createTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="内容" :span="2">{{ current.content || '-' }}</el-descriptions-item>
        <el-descriptions-item label="关联类型">{{ current.relatedType || '-' }}</el-descriptions-item>
        <el-descriptions-item label="关联ID">{{ current.relatedId || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-alert
        v-if="parsedDynamic"
        class="parsed-alert"
        type="warning"
        :closable="false"
        show-icon
      >
        <template #title>动态变更摘要（便于快速查看）</template>
        <div class="parsed-row">
          状态：<b>{{ parsedDynamic.oldStatus }}</b> -> <b>{{ parsedDynamic.newStatus }}</b>
        </div>
        <div class="parsed-row">
          起飞：<b>{{ parsedDynamic.oldDepart }}</b> -> <b>{{ parsedDynamic.newDepart }}</b>
        </div>
        <div class="parsed-row">
          到达：<b>{{ parsedDynamic.oldArrive }}</b> -> <b>{{ parsedDynamic.newArrive }}</b>
        </div>
        <div class="parsed-row">原因：{{ parsedDynamic.reason }}</div>
      </el-alert>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
        <el-button
          v-if="current.relatedType === 'ORDER' && current.relatedId"
          type="danger"
          @click="goOrderById(current.relatedId)"
        >
          查看订单
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'
import { ElMessage } from 'element-plus'
import { userApi } from '@/api'

const router = useRouter()
const loading = ref(false)
const detailVisible = ref(false)
const readStatus = ref('ALL')
const messageType = ref('')
const messages = ref([])
const unreadCount = ref(0)
const current = ref({})
let pollTimer = null

const parsedDynamic = computed(() => {
  const text = String(current.value?.content || '')
  if (!text.includes('已调整：状态')) return null
  const m = text.match(/状态\s(.+?)\s->\s(.+?)，起飞时间\s(.+?)\s->\s(.+?)，到达时间\s(.+?)\s->\s(.+?)。原因：(.+?)(（订单号：.*）)?$/)
  if (!m) return null
  return {
    oldStatus: m[1],
    newStatus: m[2],
    oldDepart: m[3],
    newDepart: m[4],
    oldArrive: m[5],
    newArrive: m[6],
    reason: m[7]
  }
})

async function loadUnreadCount() {
  const res = await userApi.messageUnreadCount()
  const raw = res?.data?.count ?? res?.count
  unreadCount.value = Number(raw) > 0 ? Number(raw) : 0
}

async function loadMessages() {
  loading.value = true
  try {
    const params = {}
    if (readStatus.value !== 'ALL') params.readStatus = readStatus.value
    if (messageType.value) params.messageType = messageType.value
    const res = await userApi.messageList(params)
    messages.value = Array.isArray(res.data) ? res.data : []
    await loadUnreadCount()
  } catch (e) {
    ElMessage.error(e.message || '加载消息失败')
  } finally {
    loading.value = false
  }
}

async function markRead(row) {
  const mid = parsePositiveIntId(row.id)
  if (mid == null) {
    ElMessage.error('消息数据异常')
    return
  }
  await userApi.markMessageRead(mid)
  row.isRead = 1
  await loadUnreadCount()
}

async function openDetail(row) {
  const mid = parsePositiveIntId(row.id)
  if (mid == null) {
    ElMessage.error('消息数据异常')
    return
  }
  try {
    const res = await userApi.messageDetail(mid)
    current.value = res.data || row
    detailVisible.value = true
    if (!row.isRead) {
      await markRead(row)
    }
  } catch (e) {
    ElMessage.error(e.message || '加载消息详情失败')
  }
}

function goOrderById(orderId) {
  const oid = parsePositiveIntId(orderId)
  if (oid == null) {
    ElMessage.warning('关联订单号无效')
    return
  }
  detailVisible.value = false
  void routerPushSafe(router, { path: '/my-orders', query: { orderId: String(oid) } })
}

onMounted(() => {
  loadMessages()
  pollTimer = setInterval(() => {
    loadUnreadCount()
  }, 15000)
})

onUnmounted(() => {
  if (pollTimer) clearInterval(pollTimer)
})
</script>

<style scoped>
.message-center-page { max-width: 1100px; }
.page-card { background: #fff; border-radius: 8px; padding: 20px; box-shadow: 0 2px 12px rgba(0,0,0,0.05); }
.header-row { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.toolbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; gap: 12px; }
.unread { font-weight: 700; color: #111827; }
.parsed-alert { margin-top: 12px; }
.parsed-row { margin: 4px 0; font-size: 13px; color: #5c3d02; }
</style>
