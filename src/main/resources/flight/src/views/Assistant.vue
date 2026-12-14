<template>
  <div class="placeholder-page">
    <el-card class="placeholder-card">
      <h2 class="page-title">行程助手</h2>
      <el-empty description="行程助手页面暂未实现（后续接入 AI/行程规划逻辑）" />
      <el-button type="primary" @click="goBack" style="margin-top: 12px">返回酒店预订</el-button>
    </el-card>
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()

function goBack() {
  void routerPushSafe(router, '/strategies?type=HOTEL')
}
</script>

<style scoped>
.placeholder-page {
  padding: 20px 0;
}

.placeholder-card {
  max-width: 900px;
  margin: 0 auto;
}

.page-title {
  margin: 0 0 12px;
  font-size: 20px;
  font-weight: 800;
  color: #303133;
}
</style>

