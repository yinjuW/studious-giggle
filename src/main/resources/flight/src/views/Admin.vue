<template>
  <div class="admin-page">
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><Setting /></el-icon>
        管理员专区
        <el-tag type="danger" size="small" style="margin-left: auto;">仅管理员可见</el-tag>
      </h2>
      
      <el-alert 
        title="此页面仅管理员可访问，用于管理候补队列和进行候补晋升操作"
        type="warning"
        show-icon
        :closable="false"
        style="margin-bottom: 20px"
      />
      
      <!-- 航班候补队列查询 -->
      <div class="section">
        <h3 class="section-title">
          <el-icon><List /></el-icon>
          航班候补队列
        </h3>
        
        <el-form inline style="margin-bottom: 15px">
          <el-form-item label="航班ID">
            <el-input 
              v-model="flightId" 
              placeholder="请输入航班ID"
              style="width: 180px"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="queryWaitlist" :loading="queryLoading">
              <el-icon><Search /></el-icon>
              查询候补
            </el-button>
          </el-form-item>
        </el-form>
        
        <el-table :data="waitlistData" stripe v-loading="queryLoading">
          <el-table-column prop="id" label="候补ID" width="100" />
          <el-table-column prop="userId" label="用户ID" width="100" />
          <el-table-column prop="username" label="用户名" width="120">
            <template #default="{ row }">
              {{ row.username || `用户${row.userId}` }}
            </template>
          </el-table-column>
          <el-table-column prop="flightId" label="航班ID" width="100" />
          <el-table-column prop="priority" label="优先级" width="100">
            <template #default="{ row }">
              <el-tag :type="getPriorityType(row.priority)">
                {{ row.priority || 0 }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="getWaitlistStatusType(row.status)">
                {{ getWaitlistStatusText(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="申请时间" width="180" />
        </el-table>
        
        <el-empty v-if="waitlistData.length === 0 && !queryLoading" description="暂无候补数据" />
      </div>
      
      <el-divider />
      
      <!-- 候补晋升操作 -->
      <div class="section">
        <h3 class="section-title">
          <el-icon><Top /></el-icon>
          候补晋升
        </h3>
        
        <el-form inline>
          <el-form-item label="航班ID">
            <el-input 
              v-model="promoteFlightId" 
              placeholder="请输入航班ID"
              style="width: 180px"
            />
          </el-form-item>
          <el-form-item>
            <el-button 
              type="success" 
              @click="handlePromote" 
              :loading="promoteLoading"
            >
              <el-icon><Top /></el-icon>
              晋升下一个候补
            </el-button>
          </el-form-item>
        </el-form>
        
        <div v-if="promoteResult" class="promote-result">
          <el-alert 
            :title="promoteResult.success ? '晋升成功' : '晋升失败'"
            :type="promoteResult.success ? 'success' : 'error'"
            :description="promoteResult.msg"
            show-icon
          />
        </div>
      </div>
      
      <el-divider />
      
      <!-- 候补统计 -->
      <div class="section">
        <h3 class="section-title">
          <el-icon><DataAnalysis /></el-icon>
          候补统计
        </h3>
        
        <el-row :gutter="20">
          <el-col :span="8">
            <div class="stat-card">
              <div class="stat-value">{{ stats.total }}</div>
              <div class="stat-label">总候补数</div>
            </div>
          </el-col>
          <el-col :span="8">
            <div class="stat-card stat-waiting">
              <div class="stat-value">{{ stats.waiting }}</div>
              <div class="stat-label">等待中</div>
            </div>
          </el-col>
          <el-col :span="8">
            <div class="stat-card stat-promoted">
              <div class="stat-value">{{ stats.promoted }}</div>
              <div class="stat-label">已晋升</div>
            </div>
          </el-col>
        </el-row>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed } from 'vue'
import { ElMessage } from 'element-plus'
// 图标已在 main.js 全局注册，无需局部导入
import { adminApi } from '@/api'

const flightId = ref('1')
const promoteFlightId = ref('1')
const queryLoading = ref(false)
const promoteLoading = ref(false)
const waitlistData = ref([])
const promoteResult = ref(null)

const stats = computed(() => {
  const total = waitlistData.value.length
  const waiting = waitlistData.value.filter(w => w.status === 'WAITING' || w.status === 'PENDING').length
  const promoted = waitlistData.value.filter(w => w.status === 'PROMOTED').length
  return { total, waiting, promoted }
})

function getPriorityType(priority) {
  if (priority >= 20) return 'danger'
  if (priority >= 10) return 'warning'
  return 'info'
}

function getWaitlistStatusType(status) {
  const map = {
    'WAITING': 'warning',
    'PENDING': 'warning',
    'PROMOTED': 'success',
    'CANCELLED': 'info'
  }
  return map[status] || 'info'
}

function getWaitlistStatusText(status) {
  const map = {
    'WAITING': '等待中',
    'PENDING': '等待中',
    'PROMOTED': '已晋升',
    'CANCELLED': '已取消'
  }
  return map[status] || status
}

// 查询候补队列
async function queryWaitlist() {
  if (!flightId.value) {
    ElMessage.warning('请输入航班ID')
    return
  }
  
  queryLoading.value = true
  try {
    const res = await adminApi.getWaitlistByFlight(flightId.value)
    waitlistData.value = Array.isArray(res.data) ? res.data : []
    
    if (waitlistData.value.length === 0) {
      ElMessage.info('该航班暂无候补记录')
    } else {
      ElMessage.success(`查询到 ${waitlistData.value.length} 条候补记录`)
    }
  } catch (error) {
    console.error('查询候补队列失败:', error)
    waitlistData.value = []
  } finally {
    queryLoading.value = false
  }
}

// 候补晋升
async function handlePromote() {
  if (!promoteFlightId.value) {
    ElMessage.warning('请输入航班ID')
    return
  }
  
  promoteLoading.value = true
  promoteResult.value = null
  
  try {
    const res = await adminApi.promoteNext(promoteFlightId.value)
    
    promoteResult.value = {
      success: true,
      msg: res.msg || '候补晋升成功'
    }
    
    ElMessage.success('候补晋升成功')
    
    // 如果查询的航班ID相同，刷新列表
    if (flightId.value === promoteFlightId.value) {
      await queryWaitlist()
    }
  } catch (error) {
    console.error('候补晋升失败:', error)
    promoteResult.value = {
      success: false,
      msg: error.message || '候补晋升失败'
    }
  } finally {
    promoteLoading.value = false
  }
}
</script>

<style scoped>
.admin-page {
  max-width: 1000px;
}

.page-card {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.05);
}

.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 20px;
  padding-bottom: 15px;
  border-bottom: 1px solid #ebeef5;
}

.section-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 16px;
  font-weight: 500;
  color: #303133;
  margin-bottom: 15px;
}

.promote-result {
  margin-top: 15px;
  max-width: 400px;
}

.stat-card {
  background: linear-gradient(135deg, #409eff, #337ecc);
  color: #fff;
  border-radius: 8px;
  padding: 20px;
  text-align: center;
}

.stat-card.stat-waiting {
  background: linear-gradient(135deg, #e6a23c, #cf9236);
}

.stat-card.stat-promoted {
  background: linear-gradient(135deg, #67c23a, #5daf34);
}

.stat-value {
  font-size: 32px;
  font-weight: 700;
}

.stat-label {
  font-size: 14px;
  margin-top: 5px;
  opacity: 0.9;
}
</style>
