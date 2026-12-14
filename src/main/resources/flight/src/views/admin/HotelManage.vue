<template>
  <div class="admin-page">
    <div class="page-header">
      <h2 class="page-title"><el-icon><OfficeBuilding /></el-icon>酒店管理</h2>
      <el-button type="primary" @click="openCreate">新增酒店</el-button>
    </div>
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="酒店名称"><el-input v-model="searchForm.hotelName" clearable /></el-form-item>
        <el-form-item label="城市"><el-input v-model="searchForm.city" clearable /></el-form-item>
        <el-form-item label="星级"><el-select v-model="searchForm.starLevel" clearable style="width:120px"><el-option v-for="n in 5" :key="n" :label="`${n}星`" :value="n" /></el-select></el-form-item>
        <el-form-item><el-button type="primary" @click="loadData">查询</el-button><el-button @click="resetSearch">重置</el-button></el-form-item>
      </el-form>
    </el-card>
    <el-card>
      <el-table :data="list" v-loading="loading" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="hotelName" label="酒店名称" />
        <el-table-column prop="cityName" label="城市" width="120" />
        <el-table-column prop="address" label="地址" min-width="220" />
        <el-table-column prop="price" label="基础房价" width="120" />
        <el-table-column prop="starLevel" label="星级" width="80" />
        <el-table-column prop="score" label="评分" width="80" />
        <el-table-column prop="commentCount" label="点评数" width="90" />
        <el-table-column prop="status" label="状态" width="90" />
      </el-table>
      <div class="pager"><el-pagination v-model:current-page="page" v-model:page-size="size" :total="total" layout="total, sizes, prev, pager, next" :page-sizes="[10, 20, 50, 100, 200]" @current-change="loadData" @size-change="loadData" /></div>
    </el-card>

    <!-- 新增酒店弹窗 -->
    <el-dialog v-model="dialogVisible" title="新增酒店" width="520px" :close-on-click-modal="false">
      <el-form
        ref="formRef"
        :model="form"
        :rules="formRules"
        label-width="90px"
      >
        <el-form-item label="酒店名称" prop="hotelName">
          <el-input v-model="form.hotelName" placeholder="请输入酒店名称" />
        </el-form-item>

        <el-form-item label="所属城市" prop="cityId">
          <el-input v-model="form.cityId" placeholder="请输入城市ID" />
        </el-form-item>

        <el-form-item label="酒店地址" prop="address">
          <el-input v-model="form.address" placeholder="请输入酒店地址" />
        </el-form-item>

        <el-form-item label="基础房价" prop="price">
          <el-input-number
            v-model="form.price"
            :min="0"
            :precision="2"
            style="width: 100%"
          />
        </el-form-item>

        <el-form-item label="酒店星级" prop="starLevel">
          <el-select v-model="form.starLevel" placeholder="请选择星级" style="width: 100%">
            <el-option
              v-for="n in 5"
              :key="n"
              :label="`${n}星`"
              :value="n"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="评分" prop="score">
          <el-input-number v-model="form.score" :min="0" :max="9.99" :precision="2" :step="0.1" style="width: 100%" />
        </el-form-item>
        <el-form-item label="点评数" prop="commentCount">
          <el-input-number v-model="form.commentCount" :min="0" :max="9999999" :step="1" style="width: 100%" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCreate" :loading="submitting">
          确定
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { adminApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, parsePositiveIntId } from '@/utils/parseIds'
const loading = ref(false), list = ref([]), page = ref(1), size = ref(20), total = ref(0)
const searchForm = reactive({ hotelName: '', city: '', starLevel: '' })

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref(null)
const form = reactive({
  hotelName: '',
  cityId: '',
  address: '',
  price: 0,
  starLevel: 1,
  score: 0,
  commentCount: 0
})

const formRules = {
  hotelName: [{ required: true, message: '请输入酒店名称', trigger: 'blur' }],
  cityId: [{ required: true, message: '请输入城市ID', trigger: 'blur' }],
  address: [{ required: true, message: '请输入酒店地址', trigger: 'blur' }],
  price: [{ required: true, message: '请输入基础房价', trigger: 'change' }],
  starLevel: [{ required: true, message: '请选择酒店星级', trigger: 'change' }]
}

function resetSearch(){ Object.assign(searchForm,{ hotelName:'', city:'', starLevel:'' }); page.value=1; loadData() }
function resetHotelForm(){
  Object.assign(form, {
    hotelName: '',
    cityId: '',
    address: '',
    price: 0,
    starLevel: 1,
    score: 0,
    commentCount: 0
  })
}
function openCreate(){
  resetHotelForm()
  dialogVisible.value = true
}

async function loadData(){
  loading.value=true
  try{
    const { page: p, size: sz } = adminListPageSize(page.value, size.value)
    const res = await adminApi.getHotels({ page: p, size: sz, ...searchForm })
    const { rows, total: t } = parseAdminPagedPayload(res?.data, p, sz)
    list.value = rows
    total.value = t
  } catch (e) {
    list.value = []
    total.value = 0
    ElMessage.warning(e.message || '酒店数据暂不可用')
  } finally{
    loading.value=false
  }
}

async function submitCreate(){
  if (!formRef.value) return
  try{
    await formRef.value.validate()
    submitting.value = true
    const cityId = parsePositiveIntId(form.cityId)
    if (cityId == null) {
      ElMessage.warning('城市ID须为正整数')
      return
    }
    await adminApi.createHotel({
      hotelName: form.hotelName,
      cityId,
      address: form.address,
      price: form.price,
      starLevel: form.starLevel,
      score: form.score,
      commentCount: form.commentCount
    })
    ElMessage.success('创建成功')
    dialogVisible.value = false
    await loadData()
  } catch (e) {
    ElMessage.error(e?.message || '创建酒店失败')
  } finally {
    submitting.value = false
  }
}
onMounted(loadData)
</script>

<style scoped>
.admin-page { max-width: 100%; }.page-header { display:flex; justify-content:space-between; align-items:center; margin-bottom:20px; }.page-title { display:flex; align-items:center; gap:8px; margin:0; }.filter-card { margin-bottom:20px; }.pager { margin-top:16px; display:flex; justify-content:flex-end; }
</style>

