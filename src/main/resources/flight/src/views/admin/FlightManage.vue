<template>
  <div class="flight-manage-page">
    <div class="page-header">
      <h2 class="page-title">
        <el-icon><Airplane /></el-icon>
        航班管理
      </h2>
      <el-button type="primary" @click="openCreateDialog">
        <el-icon><Plus /></el-icon>
        新增航班
      </el-button>
    </div>

    <!-- 搜索筛选 -->
    <el-card class="filter-card">
      <el-form :model="searchForm" inline>
        <el-form-item label="航班号">
          <el-input v-model="searchForm.flightNo" placeholder="请输入航班号" clearable style="width: 150px" />
        </el-form-item>
        <el-form-item label="出发地">
          <el-input v-model="searchForm.departureCity" placeholder="出发城市" clearable style="width: 120px" />
        </el-form-item>
        <el-form-item label="目的地">
          <el-input v-model="searchForm.arrivalCity" placeholder="到达城市" clearable style="width: 120px" />
        </el-form-item>
        <el-form-item label="日期">
          <el-date-picker
            v-model="searchForm.date"
            type="date"
            placeholder="选择日期"
            format="YYYY-MM-DD"
            value-format="YYYY-MM-DD"
            style="width: 150px"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="searchForm.status" placeholder="全部" clearable style="width: 120px">
            <el-option label="正常" value="NORMAL" />
            <el-option label="延误" value="DELAYED" />
            <el-option label="取消" value="CANCELLED" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">
            <el-icon><Search /></el-icon>
            搜索
          </el-button>
          <el-button @click="resetSearch">
            <el-icon><Refresh /></el-icon>
            重置
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <!-- 航班列表 -->
    <el-card class="table-card">
      <el-table :data="flightList" stripe v-loading="loading" row-key="id">
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="flightNo" label="航班号" width="100">
          <template #default="{ row }">
            <span class="flight-no">{{ row.flightNo || `FL${row.id}` }}</span>
          </template>
        </el-table-column>
        <el-table-column label="航司" min-width="200">
          <template #default="{ row }">
            <div class="airline-cell">
              <template v-if="airlineLogoSrc(row)">
                <el-image
                  :src="airlineLogoSrc(row)"
                  fit="contain"
                  class="airline-logo-thumb"
                  :preview-src-list="[airlineLogoSrc(row)]"
                  preview-teleported
                >
                  <template #error>
                    <div class="airline-logo-fallback">{{ airlineInitial(row) }}</div>
                  </template>
                </el-image>
              </template>
              <el-avatar v-else :size="36" shape="square" class="airline-avatar-fallback">
                {{ airlineInitial(row) }}
              </el-avatar>
              <span class="airline-name" :title="row.airlineName || ''">
                {{ row.airlineName || '—' }}
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="flightDuration" label="时长" width="90" show-overflow-tooltip />
        <el-table-column label="航线" min-width="220">
          <template #default="{ row }">
            <div class="route-cell">
              <span>
                <template v-if="row.departureAirportCode">
                  {{ row.departureAirportName }} {{ row.departureAirportCode }}
                </template>
                <template v-else>{{ row.departureCity || row.fromCity || `城市${row.departureId || row.from}` }}</template>
              </span>
              <el-icon><Right /></el-icon>
              <span>
                <template v-if="row.arrivalAirportCode">
                  {{ row.arrivalAirportName }} {{ row.arrivalAirportCode }}
                </template>
                <template v-else>{{ row.arrivalCity || row.toCity || `城市${row.arrivalId || row.to}` }}</template>
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="departureTime" label="起飞时间" min-width="178" show-overflow-tooltip />
        <el-table-column prop="arrivalTime" label="到达时间" min-width="178" show-overflow-tooltip />
        <el-table-column label="座位" width="120">
          <template #default="{ row }">
            <span>{{ row.soldSeats || 0 }} / {{ row.totalSeats || row.capacity || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="price" label="票价" width="100">
          <template #default="{ row }">
            <span class="price">¥{{ row.price || 0 }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)">
              {{ getStatusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="值机（策略/当前）" min-width="210">
          <template #default="{ row }">
            <div class="checkin-cell">
              <el-select
                :model-value="row.checkinOverride || 'AUTO'"
                size="small"
                style="width: 148px"
                :disabled="!!row.checkinOverrideToggling"
                @change="(v) => handleCheckinOverrideChange(row, v)"
              >
                <el-option label="系统自动" value="AUTO" />
                <el-option label="强制开放" value="FORCE_OPEN" />
                <el-option label="强制关闭" value="FORCE_CLOSED" />
              </el-select>
              <div class="checkin-effective" :class="row.checkinOpen ? 'on' : 'off'">
                当前{{ row.checkinOpen ? '可' : '不可' }}值机
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="340" fixed="right" align="left">
          <template #default="{ row }">
            <el-button type="primary" link size="small" @click="goDetail(row)">
              <el-icon><View /></el-icon>
              详情
            </el-button>
            <el-button type="warning" link size="small" @click="handleDynamicUpdate(row)">
              动态通知
            </el-button>
            <el-button type="primary" link size="small" @click="openEditDialog(row)">
              <el-icon><Edit /></el-icon>
              编辑
            </el-button>
            <el-button type="danger" link size="small" @click="handleDelete(row)">
              <el-icon><Delete /></el-icon>
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrapper">
        <el-pagination
          v-model:current-page="pagination.page"
          v-model:page-size="pagination.size"
          :page-sizes="[10, 20, 50, 100, 200]"
          :total="pagination.total"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="handleSizeChange"
          @current-change="handlePageChange"
        />
      </div>
    </el-card>

    <!-- 新增/编辑航班弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑航班' : '新增航班'"
      width="680px"
      :close-on-click-modal="false"
      @opened="onFlightDialogOpened"
    >
      <el-form 
        ref="formRef" 
        :model="formData" 
        :rules="formRules" 
        label-width="100px"
      >
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="航班号" prop="flightNo">
              <el-input v-model="formData.flightNo" placeholder="如: CA1234" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="航司名称">
              <el-input v-model="formData.airlineName" placeholder="空则保存为「未命名航司」" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="20">
          <el-col :span="24">
            <el-form-item label="航司 Logo">
              <div class="airline-logo-field">
                <div class="logo-actions">
                  <el-upload
                    :show-file-list="false"
                    accept="image/jpeg,image/png,image/webp,image/gif"
                    :http-request="handleAirlineLogoUpload"
                  >
                    <el-button type="primary" :loading="logoUploading" size="small">
                      <el-icon><Upload /></el-icon>
                      上传 Logo
                    </el-button>
                  </el-upload>
                  <span class="upload-hint">上传到服务器后自动填入地址；也可在下方粘贴外链或站内路径。</span>
                </div>
                <el-input
                  v-model="formData.airlineLogo"
                  clearable
                  placeholder="/uploads/images/... 或 https://..."
                />
                <div v-if="String(formData.airlineLogo || '').trim()" class="airline-logo-preview-wrap">
                  <el-image
                    :src="toPreviewUrl(formData.airlineLogo)"
                    fit="contain"
                    class="airline-logo-preview"
                    :preview-src-list="[toPreviewUrl(formData.airlineLogo)]"
                    preview-teleported
                  />
                </div>
              </div>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="飞行时长">
              <el-input v-model="formData.flightDuration" placeholder="如 2h30m，可空" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="基础票价" prop="basePrice">
              <el-input-number v-model="formData.basePrice" :min="0" :precision="2" style="width: 100%" controls-position="right" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="燃油附加费" prop="fuelFee">
              <el-input-number v-model="formData.fuelFee" :min="0" :precision="2" style="width: 100%" controls-position="right" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="机场建设费" prop="airportFee">
              <el-input-number v-model="formData.airportFee" :min="0" :precision="2" style="width: 100%" controls-position="right" />
            </el-form-item>
          </el-col>
        </el-row>
        <p class="form-hint fare-total-hint">含税合计（与用户端总价一致）：¥{{ fareTotalDisplay }}</p>

        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="出发城市" prop="departureCityId">
              <el-select
                v-model="formData.departureCityId"
                filterable
                remote
                reserve-keyword
                :remote-method="remoteSearchCities"
                :loading="citySearchLoading"
                placeholder="输入关键字搜索并选择"
                clearable
                style="width: 100%"
                @change="onDepartureCityChange"
              >
                <el-option v-for="c in cityOptions" :key="'d-' + c.id" :label="c.label" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="到达城市" prop="arrivalCityId">
              <el-select
                v-model="formData.arrivalCityId"
                filterable
                remote
                reserve-keyword
                :remote-method="remoteSearchCities"
                :loading="citySearchLoading"
                placeholder="输入关键字搜索并选择"
                clearable
                style="width: 100%"
                @change="onArrivalCityChange"
              >
                <el-option v-for="c in cityOptions" :key="'a-' + c.id" :label="c.label" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="起飞机场">
              <el-select
                v-model="formData.departureAirportId"
                filterable
                clearable
                placeholder="可选，不选表示该城市任意机场"
                style="width: 100%"
                :disabled="!formData.departureCityId"
                @visible-change="(v) => v && loadDepAirports()"
              >
                <el-option
                  v-for="a in depAirportOptions"
                  :key="'da-' + a.id"
                  :label="`${a.airportName || ''} ${a.iataCode || ''}`.trim()"
                  :value="parsePositiveIntId(a.id)"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="到达机场">
              <el-select
                v-model="formData.arriveAirportId"
                filterable
                clearable
                placeholder="可选，不选表示该城市任意机场"
                style="width: 100%"
                :disabled="!formData.arrivalCityId"
                @visible-change="(v) => v && loadArrAirports()"
              >
                <el-option
                  v-for="a in arrAirportOptions"
                  :key="'aa-' + a.id"
                  :label="`${a.airportName || ''} ${a.iataCode || ''}`.trim()"
                  :value="parsePositiveIntId(a.id)"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <p class="form-hint city-airport-hint">
          起降机场为可选：保存为 ID，库表不设外键；服务端会校验机场属于所选城市。用户端按机场搜索时，未填机场的航班仍视为该城市整体航线。
        </p>

        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="起飞时间" prop="departureTime">
              <el-date-picker
                v-model="formData.departureTime"
                type="datetime"
                placeholder="选择起飞时间"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm:ss"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="到达时间" prop="arrivalTime">
              <el-date-picker
                v-model="formData.arrivalTime"
                type="datetime"
                placeholder="选择到达时间"
                format="YYYY-MM-DD HH:mm"
                value-format="YYYY-MM-DD HH:mm:ss"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="20">
          <el-col :span="12">
            <el-form-item label="总座位数" prop="totalSeats">
              <el-input-number v-model="formData.totalSeats" :min="1" :max="500" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-select v-model="formData.status" style="width: 100%">
                <el-option label="正常" value="NORMAL" />
                <el-option label="延误" value="DELAYED" />
                <el-option label="取消" value="CANCELLED" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="20">
          <el-col :span="24">
            <el-form-item label="值机策略" prop="checkinOverride">
              <el-select v-model="formData.checkinOverride" style="width: 100%">
                <el-option label="系统自动（起飞前48小时开放，前1小时关闭）" value="AUTO" />
                <el-option label="强制开放（保底，如延误恢复）" value="FORCE_OPEN" />
                <el-option label="强制关闭（保底，如临时停办）" value="FORCE_CLOSED" />
              </el-select>
              <p class="form-hint">与列表中「值机」列一致；选「系统自动」时由服务端按起飞时间接管。航班为「取消」时一律不可值机。</p>
            </el-form-item>
          </el-col>
        </el-row>

      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit" :loading="submitting">
          {{ isEdit ? '保存修改' : '创建航班' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, computed } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi, userApi } from '@/api'
import { parseAdminPagedPayload } from '@/utils/adminPagedPayload'
import { adminListPageSize, parsePositiveIntId } from '@/utils/parseIds'
import { routerPushSafe } from '@/utils/safeRouter'

/** 与 AdManage 等页一致：列表/预览拼接后端静态资源根路径 */
const BACKEND_ORIGIN = 'http://localhost:8080'

const loading = ref(false)
const logoUploading = ref(false)
const router = useRouter()
const submitting = ref(false)
const dialogVisible = ref(false)
const isEdit = ref(false)
const formRef = ref(null)

const searchForm = reactive({
  flightNo: '',
  departureCity: '',
  arrivalCity: '',
  date: '',
  status: ''
})

const pagination = reactive({
  page: 1,
  size: 20,
  total: 0
})

const flightList = ref([])

/** 城市下拉选项（与管理端 /api/admin/cities 一致） */
const cityOptions = ref([])
const citySearchLoading = ref(false)
const CITY_PAGE_SIZE = 200

const depAirportOptions = ref([])
const arrAirportOptions = ref([])

const formData = reactive({
  id: null,
  flightNo: '',
  departureCity: '',
  arrivalCity: '',
  departureCityId: null,
  arrivalCityId: null,
  departureAirportId: null,
  arriveAirportId: null,
  departureTime: '',
  arrivalTime: '',
  airlineName: '',
  airlineLogo: '',
  flightDuration: '',
  totalSeats: 180,
  basePrice: 0,
  fuelFee: 0,
  airportFee: 0,
  status: 'NORMAL',
  checkinOverride: 'AUTO'
})

const fareTotalDisplay = computed(() => {
  const t =
    (Number(formData.basePrice) || 0) +
    (Number(formData.fuelFee) || 0) +
    (Number(formData.airportFee) || 0)
  return t.toFixed(2)
})

const formRules = {
  flightNo: [{ required: true, message: '请输入航班号', trigger: 'blur' }],
  departureCityId: [{ required: true, message: '请选择出发城市', trigger: 'change' }],
  arrivalCityId: [{ required: true, message: '请选择到达城市', trigger: 'change' }],
  departureTime: [{ required: true, message: '请选择起飞时间', trigger: 'change' }],
  arrivalTime: [{ required: true, message: '请选择到达时间', trigger: 'change' }],
  totalSeats: [{ required: true, message: '请输入座位数', trigger: 'blur' }]
}

function toPreviewUrl(url) {
  const raw = String(url ?? '').trim()
  if (!raw) return ''
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  return raw.startsWith('/') ? `${BACKEND_ORIGIN}${raw}` : `${BACKEND_ORIGIN}/${raw}`
}

function airlineLogoSrc(row) {
  const u = String(row?.airlineLogo ?? '').trim()
  return u ? toPreviewUrl(u) : ''
}

function airlineInitial(row) {
  const n = String(row?.airlineName ?? '').trim()
  return n ? n.slice(0, 1) : '航'
}

async function handleAirlineLogoUpload(request) {
  const file = request?.file
  if (!file) return
  logoUploading.value = true
  try {
    const res = await userApi.uploadImage(file)
    const url = String(res?.url || res?.data?.url || '').trim()
    if (!url) throw new Error('返回 URL 为空')
    formData.airlineLogo = url
    ElMessage.success('Logo 上传成功')
    request.onSuccess?.(res)
  } catch (e) {
    ElMessage.error(e?.message || '上传失败')
    request.onError?.(e)
  } finally {
    logoUploading.value = false
  }
}

function getStatusType(status) {
  const map = { 'NORMAL': 'success', 'DELAYED': 'warning', 'CANCELLED': 'danger' }
  return map[status] || 'info'
}

function getStatusText(status) {
  const map = { 'NORMAL': '正常', 'DELAYED': '延误', 'CANCELLED': '取消' }
  return map[status] || status || '正常'
}

async function remoteSearchCities(query) {
  citySearchLoading.value = true
  try {
    const res = await adminApi.getCities({
      cityName: query?.trim() || undefined,
      page: 1,
      size: CITY_PAGE_SIZE
    })
    const inner = res?.data
    const list = Array.isArray(inner) ? inner : (inner?.list ?? [])
    cityOptions.value = list
      .map((r) => {
        const id = parsePositiveIntId(r.id)
        if (id == null) return null
        return {
          id,
          value: r.cityName,
          label: `${r.cityName}（${r.cityCode || '-'}）`
        }
      })
      .filter(Boolean)
  } catch (e) {
    console.error('加载城市列表失败:', e)
    cityOptions.value = []
  } finally {
    citySearchLoading.value = false
  }
}

async function ensureCityOptionById(cityId) {
  const id = parsePositiveIntId(cityId)
  if (id == null) return
  if (cityOptions.value.some((c) => c.id === id)) return
  try {
    const res = await adminApi.getCityDetail(id)
    const r = res?.data
    const rid = r && parsePositiveIntId(r.id)
    if (rid != null) {
      cityOptions.value = [
        ...cityOptions.value,
        {
          id: rid,
          value: r.cityName,
          label: `${r.cityName}（${r.cityCode || '-'}）`
        }
      ]
    }
  } catch (_) {
    /* 忽略：城市可能已删 */
  }
}

async function onFlightDialogOpened() {
  await remoteSearchCities('')
  await ensureCityOptionById(formData.departureCityId)
  await ensureCityOptionById(formData.arrivalCityId)
  await loadDepAirports()
  await loadArrAirports()
}

async function loadDepAirports() {
  const cid = formData.departureCityId
  if (!cid) {
    depAirportOptions.value = []
    return
  }
  try {
    const res = await adminApi.getAirports({ cityId: cid, page: 1, size: 200, status: 'ENABLED' })
    const inner = res?.data
    const list = Array.isArray(inner) ? inner : inner?.list ?? []
    depAirportOptions.value = list.filter((a) => parsePositiveIntId(a.id) != null)
  } catch (e) {
    console.error('加载起飞机场失败:', e)
    depAirportOptions.value = []
  }
}

async function loadArrAirports() {
  const cid = formData.arrivalCityId
  if (!cid) {
    arrAirportOptions.value = []
    return
  }
  try {
    const res = await adminApi.getAirports({ cityId: cid, page: 1, size: 200, status: 'ENABLED' })
    const inner = res?.data
    const list = Array.isArray(inner) ? inner : inner?.list ?? []
    arrAirportOptions.value = list.filter((a) => parsePositiveIntId(a.id) != null)
  } catch (e) {
    console.error('加载到达机场失败:', e)
    arrAirportOptions.value = []
  }
}

function onDepartureCityChange(id) {
  const c = cityOptions.value.find((x) => x.id === id)
  formData.departureCity = c?.value ?? ''
  formData.departureAirportId = null
  void loadDepAirports()
}

function onArrivalCityChange(id) {
  const c = cityOptions.value.find((x) => x.id === id)
  formData.arrivalCity = c?.value ?? ''
  formData.arriveAirportId = null
  void loadArrAirports()
}

async function loadFlights() {
  loading.value = true
  try {
    const { page: p, size: s } = adminListPageSize(pagination.page, pagination.size)
    const params = {
      page: p,
      size: s,
      ...searchForm
    }
    const res = await adminApi.getFlights(params)
    const { rows, total } = parseAdminPagedPayload(res?.data, p, s)
    flightList.value = rows
    pagination.total = total
  } catch (error) {
    console.error('加载航班列表失败:', error)
    // 模拟数据
    flightList.value = [
      { id: 1, flightNo: 'CA1234', departureCityId: 1, arrivalCityId: 3, departureCity: '北京', arrivalCity: '上海', departureTime: '2024-01-20 08:00:00', arrivalTime: '2024-01-20 10:30:00', totalSeats: 180, availableSeats: 45, basePrice: 1180, fuelFee: 50, airportFee: 50, price: 1280, status: 'NORMAL', checkinOverride: 'AUTO', checkinOpen: false },
      { id: 2, flightNo: 'MU5678', departureCityId: 3, arrivalCityId: 4, departureCity: '上海', arrivalCity: '广州', departureTime: '2024-01-20 14:00:00', arrivalTime: '2024-01-20 16:30:00', totalSeats: 150, availableSeats: 20, basePrice: 880, fuelFee: 50, airportFee: 50, price: 980, status: 'NORMAL', checkinOverride: 'AUTO', checkinOpen: false },
      { id: 3, flightNo: 'CZ9012', departureCityId: 4, arrivalCityId: 5, departureCity: '深圳', arrivalCity: '成都', departureTime: '2024-01-21 09:00:00', arrivalTime: '2024-01-21 12:00:00', totalSeats: 200, availableSeats: 100, basePrice: 1480, fuelFee: 50, airportFee: 50, price: 1580, status: 'DELAYED', checkinOverride: 'FORCE_CLOSED', checkinOpen: false }
    ]
    pagination.total = 3
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  pagination.page = 1
  loadFlights()
}

function resetSearch() {
  Object.assign(searchForm, {
    flightNo: '',
    departureCity: '',
    arrivalCity: '',
    date: '',
    status: ''
  })
  handleSearch()
}

function handleSizeChange(size) {
  pagination.size = size
  loadFlights()
}

function handlePageChange(page) {
  pagination.page = page
  loadFlights()
}

function resetForm() {
  Object.assign(formData, {
    id: null,
    flightNo: '',
    departureCity: '',
    arrivalCity: '',
    departureCityId: null,
    arrivalCityId: null,
    departureAirportId: null,
    arriveAirportId: null,
    departureTime: '',
    arrivalTime: '',
    airlineName: '',
    airlineLogo: '',
    flightDuration: '',
    totalSeats: 180,
    basePrice: 0,
    fuelFee: 0,
    airportFee: 0,
    status: 'NORMAL',
    checkinOverride: 'AUTO'
  })
}

function openCreateDialog() {
  isEdit.value = false
  resetForm()
  dialogVisible.value = true
}

async function openEditDialog(row) {
  isEdit.value = true
  Object.assign(formData, {
    id: row.id,
    flightNo: row.flightNo,
    departureCity: row.departureCity || row.fromCity,
    arrivalCity: row.arrivalCity || row.toCity,
    departureCityId:
      row.departureCityId != null && row.departureCityId !== ''
        ? parsePositiveIntId(row.departureCityId)
        : null,
    arrivalCityId:
      row.arrivalCityId != null && row.arrivalCityId !== '' ? parsePositiveIntId(row.arrivalCityId) : null,
    departureAirportId:
      row.departureAirportId != null && row.departureAirportId !== ''
        ? parsePositiveIntId(row.departureAirportId)
        : null,
    arriveAirportId:
      row.arriveAirportId != null && row.arriveAirportId !== '' ? parsePositiveIntId(row.arriveAirportId) : null,
    departureTime: row.departureTime,
    arrivalTime: row.arrivalTime,
    airlineName: row.airlineName ?? '',
    airlineLogo: row.airlineLogo ?? '',
    flightDuration: row.flightDuration ?? '',
    totalSeats: row.totalSeats || row.capacity,
    basePrice:
      row.basePrice != null && row.basePrice !== ''
        ? Number(row.basePrice)
        : Number(row.price || 0),
    fuelFee: row.fuelFee != null && row.fuelFee !== '' ? Number(row.fuelFee) : 0,
    airportFee: row.airportFee != null && row.airportFee !== '' ? Number(row.airportFee) : 0,
    status: row.status || 'NORMAL',
    checkinOverride: row.checkinOverride || 'AUTO'
  })
  dialogVisible.value = true
  await remoteSearchCities('')
  await ensureCityOptionById(formData.departureCityId)
  await ensureCityOptionById(formData.arrivalCityId)
  await loadDepAirports()
  await loadArrAirports()
}

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }

  onDepartureCityChange(formData.departureCityId)
  onArrivalCityChange(formData.arrivalCityId)

  const sum =
    (Number(formData.basePrice) || 0) +
    (Number(formData.fuelFee) || 0) +
    (Number(formData.airportFee) || 0)
  if (sum <= 0) {
    ElMessage.warning('基础票价与燃油附加费、机场建设费之和须大于 0')
    return
  }

  submitting.value = true
  try {
    if (isEdit.value) {
      const fid = parsePositiveIntId(formData.id)
      if (fid == null) {
        ElMessage.error('航班ID无效')
        return
      }
      await adminApi.updateFlight(fid, formData)
      ElMessage.success('修改成功')
    } else {
      await adminApi.createFlight(formData)
      ElMessage.success('创建成功')
    }
    dialogVisible.value = false
    loadFlights()
  } catch (error) {
    console.error('保存航班失败:', error)
    ElMessage.error(error.message || '保存失败')
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  const fid = parsePositiveIntId(row.id)
  if (fid == null) {
    ElMessage.error('航班ID无效')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定要删除航班 ${row.flightNo || row.id} 吗？此操作不可恢复。`,
      '删除确认',
      { type: 'warning' }
    )
    await adminApi.deleteFlight(fid)
    ElMessage.success('删除成功')
    loadFlights()
  } catch (error) {
    if (error !== 'cancel') {
      console.error('删除航班失败:', error)
      ElMessage.error(error.message || '删除失败')
    }
  }
}

async function handleCheckinOverrideChange(row, newVal) {
  const fid = parsePositiveIntId(row.id)
  if (fid == null) {
    ElMessage.error('航班ID无效')
    return
  }
  const prev = row.checkinOverride || 'AUTO'
  if (newVal === prev) return
  row.checkinOverrideToggling = true
  try {
    const res = await adminApi.toggleCheckin(fid, { override: newVal })
    row.checkinOverride = res.checkinOverride || newVal
    row.checkinOpen = !!res.checkinOpen
    const tip = {
      AUTO: '已恢复为系统自动值机',
      FORCE_OPEN: '已强制开放值机',
      FORCE_CLOSED: '已强制关闭值机'
    }
    ElMessage.success(tip[row.checkinOverride] || '已更新')
  } catch (error) {
    row.checkinOverride = prev
    console.error('更新值机策略失败:', error)
    ElMessage.error(error.message || '操作失败')
  } finally {
    row.checkinOverrideToggling = false
  }
}

function goDetail(row) {
  const fid = parsePositiveIntId(row.id)
  if (fid == null) {
    ElMessage.error('航班ID无效')
    return
  }
  void routerPushSafe(router, `/admin/flights/${fid}`)
}

async function handleDynamicUpdate(row) {
  const fid = parsePositiveIntId(row.id)
  if (fid == null) {
    ElMessage.error('航班ID无效')
    return
  }
  try {
    const { value } = await ElMessageBox.prompt(
      `请输入本次动态调整原因（航班 ${row.flightNo || row.id}）`,
      '动态通知',
      {
        confirmButtonText: '提交并通知',
        cancelButtonText: '取消',
        inputPlaceholder: '如：天气原因延误、流控调整',
        inputValue: '运行计划调整'
      }
    )
    await adminApi.dynamicUpdateFlight(fid, {
      ...row,
      departureCity: row.departureCity || row.fromCity,
      arrivalCity: row.arrivalCity || row.toCity,
      departureCityId:
        row.departureCityId != null && row.departureCityId !== ''
          ? parsePositiveIntId(row.departureCityId)
          : null,
      arrivalCityId:
        row.arrivalCityId != null && row.arrivalCityId !== '' ? parsePositiveIntId(row.arrivalCityId) : null,
      airlineName: row.airlineName ?? null,
      airlineLogo: row.airlineLogo ?? null,
      flightDuration: row.flightDuration ?? null,
      totalSeats: row.totalSeats || row.capacity,
      basePrice:
        row.basePrice != null && row.basePrice !== ''
          ? Number(row.basePrice)
          : Number(row.price || 0),
      fuelFee: row.fuelFee != null && row.fuelFee !== '' ? Number(row.fuelFee) : 0,
      airportFee: row.airportFee != null && row.airportFee !== '' ? Number(row.airportFee) : 0,
      checkinOverride: row.checkinOverride || 'AUTO',
      reason: value
    })
    ElMessage.success('已完成动态更新并通知关联乘客')
    loadFlights()
  } catch (error) {
    if (error !== 'cancel') {
      ElMessage.error(error.message || '动态通知失败')
    }
  }
}

onMounted(() => {
  loadFlights()
})
</script>

<style scoped>
.flight-manage-page {
  max-width: 100%;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}

.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 20px;
  font-weight: 600;
  color: #303133;
  margin: 0;
}

.filter-card {
  margin-bottom: 20px;
}

.table-card {
  margin-bottom: 20px;
}

.flight-no {
  font-weight: 600;
  color: #409eff;
}

.route-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.price {
  color: #f56c6c;
  font-weight: 500;
}

.pagination-wrapper {
  margin-top: 20px;
  display: flex;
  justify-content: flex-end;
}

.checkin-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 4px 0;
}

.checkin-effective {
  font-size: 12px;
  line-height: 1.2;
}

.checkin-effective.on {
  color: #67c23a;
}

.checkin-effective.off {
  color: #909399;
}

.form-hint {
  margin: 6px 0 0;
  font-size: 12px;
  line-height: 1.45;
  color: #909399;
}

.fare-total-hint {
  margin: 0 0 12px;
  font-weight: 500;
  color: #606266;
}

.city-airport-hint {
  margin: -4px 0 12px;
}

.airline-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.airline-logo-thumb {
  width: 36px;
  height: 36px;
  flex-shrink: 0;
  border-radius: 6px;
  border: 1px solid #ebeef5;
  background: #fafafa;
}

.airline-logo-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #909399;
  background: #f4f4f5;
}

.airline-avatar-fallback {
  flex-shrink: 0;
  background: #ecf5ff;
  color: #409eff;
  font-weight: 600;
}

.airline-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.airline-logo-field {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.logo-actions {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.upload-hint {
  font-size: 12px;
  color: #909399;
  line-height: 1.4;
}

.airline-logo-preview-wrap {
  margin-top: 2px;
}

.airline-logo-preview {
  width: 140px;
  height: 64px;
  border-radius: 6px;
  border: 1px solid #ebeef5;
  background: #fafafa;
}
</style>
