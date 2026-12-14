<template>
  <div class="order-detail-page" v-loading="loading">
    <div class="page-header">
      <el-button @click="router.back()">返回</el-button>
      <h2>订单全链路详情</h2>
    </div>

    <el-row :gutter="16">
      <el-col :span="12">
        <el-card>
          <template #header>订单信息</template>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="订单ID">{{ data.order?.id }}</el-descriptions-item>
            <el-descriptions-item label="订单号">{{ data.order?.orderNo || '-' }}</el-descriptions-item>
            <el-descriptions-item label="用户">{{ data.order?.username || '-' }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{ flightOrderStatusText(data.order?.status) }}</el-descriptions-item>
            <el-descriptions-item label="金额">¥{{ data.order?.totalAmount || 0 }}</el-descriptions-item>
            <el-descriptions-item label="下单时间">{{ data.order?.createTime || '-' }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card>
          <template #header>航班信息</template>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="航班号">{{ data.flight?.flightNo || '-' }}</el-descriptions-item>
            <el-descriptions-item label="航线">{{ data.flight?.departureCity }} - {{ data.flight?.arrivalCity }}</el-descriptions-item>
            <el-descriptions-item label="起飞">{{ data.flight?.departureTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="到达">{{ data.flight?.arrivalTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="座位总数">{{ data.flight?.totalSeats || '-' }}</el-descriptions-item>
            <el-descriptions-item label="已售座位">{{ data.flight?.soldSeats || '-' }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="mt16">
      <el-col :span="12">
        <el-card>
          <template #header>乘客信息</template>
          <el-table :data="data.passengers || []" size="small">
            <el-table-column prop="id" label="ID" width="70" />
            <el-table-column prop="passengerName" label="姓名" />
            <el-table-column prop="certType" label="证件类型" />
            <el-table-column prop="certNo" label="证件号" />
          </el-table>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card>
          <template #header>支付记录</template>
          <el-table :data="data.payments || []" size="small">
            <el-table-column prop="payNo" label="支付单号" min-width="130" />
            <el-table-column prop="payType" label="支付方式" width="90" />
            <el-table-column prop="payStatus" label="状态" width="90" />
            <el-table-column prop="payAmount" label="金额" width="90" />
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16" class="mt16">
      <el-col :span="12">
        <el-card>
          <template #header>值机记录</template>
          <el-table :data="data.checkins || []" size="small">
            <el-table-column prop="passengerName" label="乘客" />
            <el-table-column prop="seatNo" label="座位号" width="90" />
            <el-table-column prop="status" label="状态" width="120" />
            <el-table-column prop="checkinTime" label="值机时间" min-width="140" />
          </el-table>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card>
          <template #header>行李托运</template>
          <el-table :data="data.baggageServices || []" size="small">
            <el-table-column prop="applyNo" label="申请单号" min-width="130" />
            <el-table-column prop="weightKg" label="重量(kg)" width="90" />
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column prop="price" label="价格" width="90" />
          </el-table>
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
import { flightOrderStatusText } from '@/utils/flightOrderStatus'

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const data = ref({})

async function loadDetail() {
  const oid = parsePositiveIntId(route.params.orderId)
  if (oid == null) {
    data.value = {}
    ElMessage.warning('订单ID无效')
    return
  }
  loading.value = true
  try {
    const res = await adminApi.getOrderFullDetail(oid)
    data.value = res.data || {}
  } catch (e) {
    ElMessage.error(e.message || '加载订单详情失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadDetail)
watch(() => route.params.orderId, loadDetail)
</script>

<style scoped>
.page-header { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; }
.mt16 { margin-top: 16px; }
</style>
