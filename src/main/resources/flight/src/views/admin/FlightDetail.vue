<template>
  <div class="flight-detail-page" v-loading="loading">
    <div class="page-header">
      <el-button @click="router.back()">返回</el-button>
      <h2>航班详情与座位图管理</h2>
    </div>

    <el-row :gutter="16">
      <el-col :span="10">
        <el-card>
          <template #header>航班信息</template>
          <el-descriptions :column="1" border>
            <el-descriptions-item label="航班号">{{ detail.flight?.flightNo || '-' }}</el-descriptions-item>
            <el-descriptions-item label="航司">{{ detail.flight?.airlineName || '-' }}</el-descriptions-item>
            <el-descriptions-item label="航司 Logo">
              <template v-if="detail.flight?.airlineLogo">
                <el-image :src="detail.flight.airlineLogo" style="max-width: 120px; max-height: 48px" fit="contain" />
              </template>
              <span v-else class="muted">-</span>
            </el-descriptions-item>
            <el-descriptions-item label="飞行时长">{{ detail.flight?.flightDuration || '-' }}</el-descriptions-item>
            <el-descriptions-item label="航线">{{ detail.flight?.departureCity }} - {{ detail.flight?.arrivalCity }}</el-descriptions-item>
            <el-descriptions-item label="总座位">{{ detail.flight?.totalSeats ?? '-' }}</el-descriptions-item>
            <el-descriptions-item label="起飞时间">{{ detail.flight?.departureTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="到达时间">{{ detail.flight?.arrivalTime || '-' }}</el-descriptions-item>
          </el-descriptions>
          <div class="summary">
            <el-tag type="danger">已售 {{ detail.summary?.soldSeats || 0 }}</el-tag>
            <el-tag type="warning">锁座 {{ detail.summary?.heldSeats || 0 }}</el-tag>
            <el-tag type="success">可用 {{ detail.summary?.availableSeats || 0 }}</el-tag>
          </div>
        </el-card>
      </el-col>

      <el-col :span="14">
        <el-card>
          <template #header>座位图</template>
          <div class="seat-grid">
            <div
              v-for="seat in detail.seats || []"
              :key="seat.seatNo"
              class="seat-item"
              :class="seatClass(seat.status)"
            >
              {{ seat.seatNo }}
            </div>
          </div>
          <div class="legend">
            <span><i class="dot sold" /> 已售</span>
            <span><i class="dot held" /> 锁座</span>
            <span><i class="dot available" /> 可用</span>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { adminApi } from '@/api'
import { parsePositiveIntId } from '@/utils/parseIds'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const detail = ref({})

function seatClass(status) {
  if (status === 'SOLD') return 'sold'
  if (status === 'HELD') return 'held'
  return 'available'
}

async function loadDetail() {
  const fid = parsePositiveIntId(route.params.flightId)
  if (fid == null) {
    detail.value = {}
    ElMessage.warning('航班ID无效')
    return
  }
  loading.value = true
  try {
    const res = await adminApi.getFlightSeatOverview(fid)
    detail.value = res.data || {}
  } catch (e) {
    ElMessage.error(e.message || '加载航班座位图失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadDetail)
watch(() => route.params.flightId, loadDetail)
</script>

<style scoped>
.page-header { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; }
.summary { margin-top: 12px; display: flex; gap: 8px; }
.seat-grid { display: grid; grid-template-columns: repeat(6, minmax(42px, 1fr)); gap: 8px; }
.seat-item { text-align: center; padding: 8px 0; border-radius: 6px; font-size: 12px; border: 1px solid #e4e7ed; }
.seat-item.sold { background: #fef0f0; color: #f56c6c; border-color: #fbc4c4; }
.seat-item.held { background: #fdf6ec; color: #e6a23c; border-color: #f3d19e; }
.seat-item.available { background: #f0f9eb; color: #67c23a; border-color: #c2e7b0; }
.legend { display: flex; gap: 16px; margin-top: 12px; color: #606266; }
.dot { width: 10px; height: 10px; border-radius: 50%; display: inline-block; margin-right: 4px; }
.dot.sold { background: #f56c6c; }
.dot.held { background: #e6a23c; }
.dot.available { background: #67c23a; }
.muted { color: #909399; }
</style>
