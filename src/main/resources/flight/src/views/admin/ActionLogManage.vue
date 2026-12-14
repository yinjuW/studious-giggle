<template>
  <div class="action-log-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><DocumentCopy /></el-icon>
        管理员操作日志
      </h2>
      <el-button type="primary" @click="loadLogs" :loading="loading">
        <el-icon><Refresh /></el-icon>
        刷新
      </el-button>
    </div>

    <el-card class="filter-card">
      <el-form inline>
        <el-form-item label="管理员">
          <el-input v-model="searchForm.username" clearable placeholder="请输入管理员用户名" style="width: 180px" />
        </el-form-item>
        <el-form-item label="模块">
          <el-input
            v-model="searchForm.moduleKey"
            clearable
            placeholder="英文 key，如 flight_manage"
            style="width: 200px"
          />
        </el-form-item>
        <el-form-item label="条数">
          <el-input-number v-model="searchForm.limit" :min="20" :max="500" :step="20" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadLogs">查询</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card>
      <el-table :data="logs" stripe v-loading="loading">
        <el-table-column prop="id" label="ID" width="90" />
        <el-table-column prop="username" label="管理员" width="120" />
        <el-table-column prop="adminRole" label="角色" width="130" />
        <el-table-column label="模块（中文）" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">
            <span :title="row.moduleKey || ''">{{ row.moduleName || row.moduleKey || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="moduleKey" label="模块Key" width="150" show-overflow-tooltip />
        <el-table-column label="操作说明" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.actionSummaryZh || '—' }}
          </template>
        </el-table-column>
        <el-table-column prop="requestMethod" label="方法" width="80" />
        <el-table-column prop="requestPath" label="请求路径" min-width="220" show-overflow-tooltip />
        <el-table-column prop="ipAddress" label="IP" width="140" />
        <el-table-column prop="createTime" label="时间" width="180" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { adminApi } from '@/api'
import { parsePositiveIntId } from '@/utils/parseIds'

const loading = ref(false)
const logs = ref([])
const searchForm = reactive({
  username: '',
  moduleKey: '',
  limit: 100
})

async function loadLogs() {
  loading.value = true
  try {
    let lim = parsePositiveIntId(searchForm.limit) ?? 100
    lim = Math.min(500, Math.max(20, lim))
    const res = await adminApi.getActionLogs({
      username: searchForm.username || undefined,
      moduleKey: searchForm.moduleKey || undefined,
      limit: lim
    })
    logs.value = Array.isArray(res.data) ? res.data : []
  } catch (error) {
    console.error('加载操作日志失败:', error)
    ElMessage.error(error.message || '加载操作日志失败')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadLogs()
})
</script>

<style scoped>
.action-log-page {
  min-width: 980px;
}

.page-header {
  margin-bottom: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.page-title {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-card {
  margin-bottom: 16px;
}
</style>
