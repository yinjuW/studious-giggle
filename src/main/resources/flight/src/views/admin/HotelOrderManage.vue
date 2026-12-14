<template>
  <div class="admin-page">
    <div class="page-header"><h2 class="page-title"><el-icon><Document /></el-icon>酒店订单管理</h2></div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="订单号"><el-input v-model="searchForm.orderNo" clearable /></el-form-item>
        <el-form-item label="用户"><el-input v-model="searchForm.userId" clearable /></el-form-item>
        <el-form-item label="酒店"><el-input v-model="searchForm.hotelId" clearable /></el-form-item>
        <el-form-item label="状态"><el-input v-model="searchForm.status" clearable /></el-form-item>
        <el-form-item><el-button type="primary" @click="loadData">查询</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="90" />
        <el-table-column prop="orderNo" label="订单号" min-width="160" />
        <el-table-column prop="userId" label="用户ID" width="100" />
        <el-table-column prop="hotelName" label="酒店" min-width="140" />
        <el-table-column prop="checkInDate" label="入住" width="120" />
        <el-table-column prop="checkOutDate" label="离店" width="120" />
        <el-table-column prop="totalAmount" label="金额" width="120" />
        <el-table-column prop="status" label="状态" width="100" />
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, optionalPositiveIntParam } from '@/utils/parseIds'
const loading = ref(false), list = ref([]), page = ref(1), size = ref(20), total = ref(0)
const searchForm = reactive({ orderNo: '', userId: '', hotelId: '', status: '' })
async function loadData(){
  loading.value=true
  try{
    const { page: p, size: s } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getHotelOrders({
      page: p,
      size: s,
      orderNo: searchForm.orderNo?.trim() || undefined,
      userId: optionalPositiveIntParam(searchForm.userId),
      hotelId: optionalPositiveIntParam(searchForm.hotelId),
      status: searchForm.status || undefined
    })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, s)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '酒店订单数据暂不可用')
  } finally{
    loading.value=false
  }
}
onMounted(loadData)
</script>

<style scoped>.admin-page{max-width:100%}.page-header{margin-bottom:20px}.page-title{display:flex;align-items:center;gap:8px;margin:0}.filter-card{margin-bottom:20px}.pager{margin-top:16px;display:flex;justify-content:flex-end}</style>

