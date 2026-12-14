<template>
  <div class="page-card">
    <h2 class="title">预选座位</h2>
    <el-form :model="form" inline>
      <el-form-item label="订单ID">
        <el-input v-model="form.orderId" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="loadSeatMap">查询座位图</el-button>
      </el-form-item>
    </el-form>

    <div class="seat-map" v-if="seats.length">
      <div
        v-for="seat in seats"
        :key="seat.seatNo"
        class="seat-item"
        :class="[seat.status === 'OCCUPIED' ? 'occupied' : seat.status === 'CURRENT' ? 'current' : 'available', selectedSeat === seat.seatNo ? 'selected' : '']"
        @click="pick(seat)"
      >
        {{ seat.seatNo }}
      </div>
    </div>

    <div class="actions" v-if="seats.length">
      <el-input v-model="selectedSeat" placeholder="请选择座位" style="width: 180px" />
      <el-button type="danger" :loading="submitLoading" @click="submit">确认预选</el-button>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { checkinApi, orderApi } from '@/api'
import { ElMessage } from 'element-plus'
import { parsePositiveIntId } from '@/utils/parseIds'

const form = reactive({ orderId: '' })
const loading = ref(false)
const submitLoading = ref(false)
const seats = ref([])
const selectedSeat = ref('')

async function loadSeatMap() {
  if (!form.orderId) return ElMessage.warning('请输入订单ID')
  const oid = parsePositiveIntId(form.orderId)
  if (oid == null) return ElMessage.warning('订单ID格式不正确')
  loading.value = true
  try {
    const res = await checkinApi.seatMap(oid)
    const d = res.data
    const list = Array.isArray(d) ? d : d?.seats
    seats.value = Array.isArray(list) ? list : []
  } finally {
    loading.value = false
  }
}

function pick(seat) {
  if (seat.status === 'OCCUPIED') return
  selectedSeat.value = seat.seatNo
}

async function submit() {
  if (!form.orderId || !selectedSeat.value) return ElMessage.warning('请先选择座位')
  const oid = parsePositiveIntId(form.orderId)
  if (oid == null) return ElMessage.warning('订单ID格式不正确')
  submitLoading.value = true
  try {
    await orderApi.preSeat(oid, selectedSeat.value)
    ElMessage.success('预选座位成功')
    await loadSeatMap()
  } finally {
    submitLoading.value = false
  }
}
</script>

<style scoped>
.page-card { background: #fff; border-radius: 10px; padding: 20px; box-shadow: 0 2px 12px rgba(0,0,0,.05); }
.title { margin: 0 0 16px; }
.seat-map { margin-top: 14px; display: grid; grid-template-columns: repeat(6, 1fr); gap: 8px; max-width: 480px; }
.seat-item { border: 1px solid #d1d5db; border-radius: 6px; text-align: center; line-height: 34px; height: 34px; cursor: pointer; font-size: 12px; }
.available { background: #ecfdf5; color: #065f46; }
.occupied { background: #e5e7eb; color: #6b7280; cursor: not-allowed; }
.current { background: #dbeafe; color: #1d4ed8; }
.selected { outline: 2px solid #e31837; }
.actions { margin-top: 14px; display: flex; gap: 10px; align-items: center; }
</style>
