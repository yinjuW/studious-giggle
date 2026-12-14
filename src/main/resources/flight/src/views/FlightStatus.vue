<template>
  <div class="page-card">
    <h2 class="title">航班动态</h2>
    <el-form :model="form" inline>
      <el-form-item label="航班号">
        <el-input v-model="form.flightNo" placeholder="如 CA1501" />
      </el-form-item>
      <el-form-item label="日期">
        <el-date-picker v-model="form.date" value-format="YYYY-MM-DD" type="date" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="query">查询</el-button>
      </el-form-item>
    </el-form>
    <el-table :data="rows" v-loading="loading" stripe>
      <el-table-column prop="flightNo" label="航班号" width="120" />
      <el-table-column prop="fromCity" label="出发地" />
      <el-table-column prop="toCity" label="目的地" />
      <el-table-column prop="departTime" label="起飞时间" width="180" />
      <el-table-column prop="arriveTime" label="到达时间" width="180" />
      <el-table-column prop="punctuality" label="准点率(%)" width="110" />
      <el-table-column prop="status" label="状态" width="120">
        <template #default="{ row }">
          <el-tag :type="row.status === '准点' ? 'success' : 'warning'">{{ row.status }}</el-tag>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { flightApi } from '@/api'

const loading = ref(false)
const rows = ref([])
const form = reactive({ flightNo: '', date: '' })

async function query() {
  loading.value = true
  try {
    const res = await flightApi.status({ flightNo: form.flightNo || undefined, date: form.date || undefined })
    rows.value = Array.isArray(res.data) ? res.data : []
  } finally {
    loading.value = false
  }
}

query()
</script>

<style scoped>
.page-card { background: #fff; border-radius: 10px; padding: 20px; box-shadow: 0 2px 12px rgba(0,0,0,.05); }
.title { margin: 0 0 16px; }
</style>
