<template>
  <div class="flight-search">
    <!-- 搜索表单 -->
    <!-- 搜索表单 -->
    <div class="page-card search-card">
      <h2 class="page-title">
        <el-icon><Search /></el-icon>
        航班查询
      </h2>

      <el-alert
        v-if="route.query.tripType === 'ROUND'"
        type="info"
        :closable="false"
        show-icon
        class="trip-hint"
        title="往返行程：第二程航班查询与联程预订能力可在后续迭代中接入，当前页将按去程条件搜索航班。"
      />
      <el-alert
        v-if="route.query.tripType === 'MULTI'"
        type="info"
        :closable="false"
        show-icon
        class="trip-hint"
        title="多程行程：当前页按首段行程条件搜索，完整多程联订可在后续版本扩展。"
      />
      <el-alert
        v-if="route.query.rebookFromOrderId"
        type="success"
        :closable="false"
        show-icon
        class="trip-hint"
        title="改签订新票：原订单已办理退票。请在下列表中选定新航班并点击「预订」，按正常流程锁座、填写乘机人、下单与支付。"
      />
      <p v-if="!searchForm.departureAirportId || !searchForm.arriveAirportId" class="search-hint">
        仅按<strong>城市</strong>搜索时，列表会包含<strong>直飞</strong>与<strong>中转一次</strong>（同日衔接、枢纽城市中转）；指定起降<strong>机场</strong>后仅匹配直飞。所选<strong>出发日</strong>若直飞与上述联程均无结果，会自动展示<strong>相同航线</strong>下<strong>前后各 30 天</strong>内的<strong>直飞</strong>（不含已起飞航班）。
      </p>
      <p v-else class="search-hint">
        所选<strong>出发日</strong>若无直飞，会在相同起降机场下展示<strong>前后各 30 天</strong>内的邻近日期直飞（不含已起飞航班）。
      </p>

      <el-form
        :model="searchForm"
        :rules="rules"
        ref="formRef"
        inline
        class="search-form"
      >
        <el-form-item label="出发机场" prop="departureAirportId">
          <el-select
            v-model="searchForm.departureAirportId"
            placeholder="输入关键字搜索机场"
            style="width: 260px"
            filterable
            remote
            reserve-keyword
            :remote-method="remoteDepAirport"
            :loading="depAirLoading"
            clearable
            @change="onDepAirportChange"
          >
            <el-option
              v-for="a in depAirportHits"
              :key="'d-' + a.id"
              :label="airportOptionLabel(a)"
              :value="String(a.id)"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="到达机场" prop="arriveAirportId">
          <el-select
            v-model="searchForm.arriveAirportId"
            placeholder="输入关键字搜索机场"
            style="width: 260px"
            filterable
            remote
            reserve-keyword
            :remote-method="remoteArrAirport"
            :loading="arrAirLoading"
            clearable
            @change="onArrAirportChange"
          >
            <el-option
              v-for="a in arrAirportHits"
              :key="'a-' + a.id"
              :label="airportOptionLabel(a)"
              :value="String(a.id)"
            />
          </el-select>
        </el-form-item>
        
        <el-form-item label="出发日期" prop="departDate">
          <el-date-picker
            v-model="searchForm.departDate"
            type="date"
            placeholder="选择出发日期"
            format="YYYY-MM-DD"
            value-format="YYYY-MM-DD"
            style="width: 180px"
          />
        </el-form-item>

        <el-form-item label="舱位等级">
          <el-select
            v-model="searchForm.cabinType"
            placeholder="全部舱位"
            clearable
            style="width: 140px"
          >
            <el-option label="经济舱" value="ECONOMY" />
            <el-option label="商务舱" value="BUSINESS" />
            <el-option label="头等舱" value="FIRST" />
          </el-select>
        </el-form-item>
        
        <el-form-item>
          <el-button 
            type="primary" 
            :loading="loading"
            @click="handleSearch"
          >
            <el-icon><Search /></el-icon>
            搜索航班
          </el-button>
          <el-button @click="resetForm">
            <el-icon><Refresh /></el-icon>
            重置
          </el-button>
        </el-form-item>
      </el-form>
    </div>
    
    <!-- 航班列表 -->
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><Tickets /></el-icon>
        航班列表
        <span v-if="flights.length > 0" class="flight-count">
          共 {{ flights.length }} 个航班
        </span>
      </h2>
      
      <el-alert
        v-if="dateFallbackUsed"
        type="warning"
        :closable="false"
        show-icon
        class="date-fallback-alert"
        title="所选出发日暂无严格匹配的直飞/（城市模式下）联程方案，下列为相同航线在邻近日期的直飞，请以「出发时间」列实际日期为准。"
      />

      <div class="sort-bar">
        <span class="sort-label">排序：</span>
        <el-radio-group v-model="sortType" size="small">
          <el-radio-button value="default">默认</el-radio-button>
          <el-radio-button value="priceAsc">价格升序</el-radio-button>
          <el-radio-button value="departAsc">起飞时间升序</el-radio-button>
        </el-radio-group>
      </div>

      <el-table
        :data="sortedFlights"
        :row-key="flightRowKey"
        v-loading="loading"
        stripe
        style="width: 100%"
        empty-text="未找到符合条件的航班，请修改查询条件"
      >
        <el-table-column prop="id" label="航班/行程" width="120" align="center">
          <template #default="{ row }">
            <span v-if="row.itineraryType === 'ONE_STOP'">联程</span>
            <span v-else>{{ row.id }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="flightNo" label="航班号" min-width="160" align="center">
          <template #default="{ row }">
            <div class="flight-no-cell">
              <el-tag v-if="row.itineraryType === 'ONE_STOP'" size="small" type="warning" class="itinerary-tag">转1次</el-tag>
              <el-link
                type="primary"
                :underline="false"
                @click="handleFlightDetail(row)"
              >
                {{ row.flightNo || (row.id != null ? `FL${row.id}` : '-') }}
              </el-link>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="fromCity" label="出发/中转/到达" min-width="200" align="center">
          <template #default="{ row }">
            <template v-if="row.itineraryType === 'ONE_STOP'">
              <div class="route-line">{{ row.fromCity }} → {{ row.transferCity }} → {{ row.toCity }}</div>
            </template>
            <template v-else>
              {{ row.fromCity || `城市${row.fromId || searchForm.departureCityId}` }}
            </template>
          </template>
        </el-table-column>
        <el-table-column prop="toCity" label="到达城市" width="120" align="center">
          <template #default="{ row }">
            <template v-if="row.itineraryType === 'ONE_STOP'">—</template>
            <template v-else>
              {{ row.toCity || `城市${row.toId || searchForm.arriveCityId}` }}
            </template>
          </template>
        </el-table-column>
        <el-table-column prop="departTime" label="出发时间" width="200" align="center">
          <template #default="{ row }">
            <div class="depart-cell">
              <span>{{ row.departTime || row.departureTime || '-' }}</span>
              <el-tag
                v-if="row.requestedDepartDateMatched === false"
                size="small"
                type="warning"
                class="flex-date-tag"
              >邻近日期</el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="arriveTime" label="到达时间" width="160" align="center">
          <template #default="{ row }">
            {{ row.arriveTime || row.arrivalTime || '-' }}
          </template>
        </el-table-column>
        <el-table-column prop="price" label="票价(元)" width="120" align="center">
          <template #default="{ row }">
            <span class="price">¥{{ row.price || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="seats" label="剩余座位" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="getSeatTagType(row.seats || row.availableSeats || 0)">
              {{ row.seats || row.availableSeats || 0 }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="240" align="center" fixed="right">
          <template #default="{ row }">
            <el-button
              size="small"
              @click="handleAvailability(row)"
            >
              余票票价
            </el-button>
            <el-button
              type="primary"
              size="small"
              :disabled="(row.seats || row.availableSeats || 0) <= 0 || row.itineraryType === 'ONE_STOP'"
              @click="handleBook(row)"
            >
              预订
            </el-button>
            <el-button
              type="warning"
              plain
              size="small"
              @click="handleFavorite(row)"
            >
              收藏
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="availabilityVisible" title="票价与余票查询结果" width="480px">
      <template v-if="selectedFlight">
        <el-descriptions v-if="selectedFlight.itineraryType !== 'ONE_STOP'" :column="1" border>
          <el-descriptions-item label="航班号">{{ selectedFlight.flightNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="当前票价">¥{{ selectedFlight.price ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="当前余票">{{ selectedFlight.seats ?? '-' }}</el-descriptions-item>
        </el-descriptions>
        <div v-else class="one-stop-avail">
          <p class="os-sum">联程合计价：<strong>¥{{ selectedFlight.price ?? '-' }}</strong>，全程余票估算：<strong>{{ selectedFlight.seats ?? '-' }}</strong></p>
          <p class="os-leg-title">第一程</p>
          <el-descriptions v-if="selectedFlight.leg1Avail" :column="1" border>
            <el-descriptions-item label="票价">¥{{ selectedFlight.leg1Avail.price ?? '-' }}</el-descriptions-item>
            <el-descriptions-item label="余票">{{ selectedFlight.leg1Avail.seats ?? '-' }}</el-descriptions-item>
          </el-descriptions>
          <p class="os-leg-title leg2">第二程</p>
          <el-descriptions v-if="selectedFlight.leg2Avail" :column="1" border>
            <el-descriptions-item label="票价">¥{{ selectedFlight.leg2Avail.price ?? '-' }}</el-descriptions-item>
            <el-descriptions-item label="余票">{{ selectedFlight.leg2Avail.seats ?? '-' }}</el-descriptions-item>
          </el-descriptions>
        </div>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="航班详情" width="560px">
      <el-descriptions v-if="detailFlight && detailFlight.itineraryType !== 'ONE_STOP'" :column="1" border>
        <el-descriptions-item label="航班号">{{ detailFlight.flightNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="出发城市">{{ detailFlight.fromCity || '-' }}</el-descriptions-item>
        <el-descriptions-item label="到达城市">{{ detailFlight.toCity || '-' }}</el-descriptions-item>
        <el-descriptions-item label="起飞时间">{{ detailFlight.departTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="到达时间">{{ detailFlight.arriveTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="准点率">{{ detailFlight.punctuality ? `${detailFlight.punctuality}%` : '-' }}</el-descriptions-item>
        <el-descriptions-item label="舱位说明">经济舱/商务舱/头等舱（按航班支持情况展示）</el-descriptions-item>
        <el-descriptions-item label="退改规则">起飞前可申请退改，具体以订单页退改签规则为准。</el-descriptions-item>
      </el-descriptions>
      <div v-else-if="detailFlight" class="one-stop-detail">
        <p><strong>中转一次</strong>：{{ detailFlight.fromCity }} → {{ detailFlight.transferCity }} → {{ detailFlight.toCity }}</p>
        <p>航班号：{{ detailFlight.flightNo }}</p>
        <p>首段起飞：{{ detailFlight.departTime }}，末段到达：{{ detailFlight.arriveTime }}</p>
        <p class="hint-muted">预订需分别锁定两段座位；当前「预订」按钮对联程方案暂不可用。</p>
      </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
// 图标已在 main.js 全局注册，无需局部导入
import { flightApi, cityApi, airportApi } from '@/api'
import { useOrderStore } from '@/stores/order'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId, routeQuerySingle } from '@/utils/parseIds'

const router = useRouter()
const route = useRoute()
const orderStore = useOrderStore()

const loading = ref(false)
const flights = ref([])
const cityOptions = ref([])
const depAirportHits = ref([])
const arrAirportHits = ref([])
const depAirLoading = ref(false)
const arrAirLoading = ref(false)
const availabilityVisible = ref(false)
const selectedFlight = ref(null)
const detailVisible = ref(false)
const detailFlight = ref(null)
const sortType = ref('default')
/** 后端在「所选日无结果」时返回的邻近日期直飞兜底 */
const dateFallbackUsed = ref(false)

function isoToday() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${m}-${day}`
}

const DEFAULT_FORM = {
  departureAirportId: '',
  arriveAirportId: '',
  /** 由所选机场带出，用于兼容旧链接仅带城市 ID 的场景 */
  departureCityId: '',
  arriveCityId: '',
  departDate: isoToday(),
  cabinType: ''
}

const formRef = ref(null)

const searchForm = reactive({ ...DEFAULT_FORM })

const rules = {
  departDate: [{ required: true, message: '请选择出发日期', trigger: 'change' }]
}

const sortedFlights = computed(() => {
  const list = [...flights.value]
  if (sortType.value === 'priceAsc') {
    return list.sort((a, b) => Number(a.price || 0) - Number(b.price || 0))
  }
  if (sortType.value === 'departAsc') {
    return list.sort((a, b) => new Date(a.departTime || 0).getTime() - new Date(b.departTime || 0).getTime())
  }
  return list
})

function flightRowKey(row) {
  if (row.itineraryType === 'ONE_STOP' && row.itineraryId) {
    return `c-${row.itineraryId}`
  }
  return `d-${row.id}`
}

function airportOptionLabel(a) {
  const name = a.airportName || ''
  const code = a.iataCode || ''
  const city = a.cityName || ''
  const tail = [code, city].filter(Boolean).join(' · ')
  return tail ? `${name} ${tail}` : name || code || String(a.id)
}

async function remoteDepAirport(query) {
  depAirLoading.value = true
  try {
    const res = await airportApi.search(query?.trim() || '', 40)
    depAirportHits.value = Array.isArray(res.data) ? res.data : []
  } catch (e) {
    console.error(e)
    depAirportHits.value = []
  } finally {
    depAirLoading.value = false
  }
}

async function remoteArrAirport(query) {
  arrAirLoading.value = true
  try {
    const res = await airportApi.search(query?.trim() || '', 40)
    arrAirportHits.value = Array.isArray(res.data) ? res.data : []
  } catch (e) {
    console.error(e)
    arrAirportHits.value = []
  } finally {
    arrAirLoading.value = false
  }
}

function onDepAirportChange(val) {
  const id = val != null ? String(val) : ''
  if (!id) {
    searchForm.departureCityId = ''
    return
  }
  const hit = depAirportHits.value.find((x) => String(x.id) === id)
  if (hit && hit.cityId != null) {
    searchForm.departureCityId = String(hit.cityId)
  }
}

function onArrAirportChange(val) {
  const id = val != null ? String(val) : ''
  if (!id) {
    searchForm.arriveCityId = ''
    return
  }
  const hit = arrAirportHits.value.find((x) => String(x.id) === id)
  if (hit && hit.cityId != null) {
    searchForm.arriveCityId = String(hit.cityId)
  }
}

function getSeatTagType(seats) {
  if (seats <= 0) return 'danger'
  if (seats <= 10) return 'warning'
  return 'success'
}

async function handleSearch() {
  if (!formRef.value) return
  const hasBothAirport = searchForm.departureAirportId && searchForm.arriveAirportId
  const hasBothCity = searchForm.departureCityId && searchForm.arriveCityId
  if (!hasBothAirport && !hasBothCity) {
    ElMessage.warning('请选择出发与到达机场（或从首页传入城市后再选机场）')
    return
  }
  try {
    await formRef.value.validate()
  } catch (e) {
    ElMessage.warning('请填写完整的搜索条件')
    return
  }

  loading.value = true
  try {
    const extra = { cabinType: searchForm.cabinType || undefined }
    if (hasBothAirport) {
      extra.departureAirportId = searchForm.departureAirportId
      extra.arriveAirportId = searchForm.arriveAirportId
    }
    const res = await flightApi.search(
      hasBothAirport ? undefined : searchForm.departureCityId,
      hasBothAirport ? undefined : searchForm.arriveCityId,
      searchForm.departDate,
      extra
    )
    dateFallbackUsed.value = !!res.dateFallbackUsed
    flights.value = res.data || []

    // 与表单一致更新地址栏，避免「URL 仍是旧 departDate、界面已改日期」导致误会
    const nextQuery = { ...route.query }
    if (searchForm.departureCityId) nextQuery.departureCityId = String(searchForm.departureCityId)
    else delete nextQuery.departureCityId
    if (searchForm.arriveCityId) nextQuery.arriveCityId = String(searchForm.arriveCityId)
    else delete nextQuery.arriveCityId
    if (searchForm.departureAirportId) nextQuery.departureAirportId = String(searchForm.departureAirportId)
    else delete nextQuery.departureAirportId
    if (searchForm.arriveAirportId) nextQuery.arriveAirportId = String(searchForm.arriveAirportId)
    else delete nextQuery.arriveAirportId
    nextQuery.departDate = searchForm.departDate
    if (searchForm.cabinType) nextQuery.cabinType = searchForm.cabinType
    else delete nextQuery.cabinType
    void router.replace({ path: route.path, query: nextQuery })

    if (flights.value.length === 0) {
      ElMessage.info('未找到符合条件的航班')
    } else if (dateFallbackUsed.value) {
      ElMessage.success(`所选日无严格匹配，已展示邻近日期 ${flights.value.length} 个直飞`)
    } else {
      ElMessage.success(`找到 ${flights.value.length} 个航班`)
    }
  } catch (error) {
    console.error('搜索航班失败:', error)
  } finally {
    loading.value = false
  }
}

async function handleAvailability(row) {
  try {
    if (row.itineraryType === 'ONE_STOP' && row.leg1Id != null && row.leg2Id != null) {
      const leg1 = parsePositiveIntId(row.leg1Id)
      const leg2 = parsePositiveIntId(row.leg2Id)
      if (leg1 == null || leg2 == null) {
        ElMessage.warning('联程航段数据无效')
        return
      }
      const [r1, r2] = await Promise.all([
        flightApi.availability(leg1),
        flightApi.availability(leg2)
      ])
      selectedFlight.value = {
        ...row,
        leg1Avail: r1.data || {},
        leg2Avail: r2.data || {}
      }
      availabilityVisible.value = true
      return
    }
    const fid = parsePositiveIntId(row.id)
    if (fid == null) {
      ElMessage.warning('航班数据无效')
      return
    }
    const res = await flightApi.availability(fid)
    selectedFlight.value = {
      ...row,
      ...(res.data || {})
    }
    availabilityVisible.value = true
  } catch (error) {
    console.error('查询余票票价失败:', error)
  }
}

function resetForm() {
  Object.assign(searchForm, { ...DEFAULT_FORM, departDate: isoToday() })
  flights.value = []
  dateFallbackUsed.value = false
}

function handleBook(flight) {
  if (flight.itineraryType === 'ONE_STOP') {
    ElMessage.info('联程方案需分两段预订：请先为第一程下单，再为第二程下单。')
    return
  }
  orderStore.setSelectedFlight(flight)
  void routerPushSafe(router, '/booking')
}

function handleFavorite(flight) {
  orderStore.addFavorite(flight)
  ElMessage.success('已加入收藏')
}

function handleFlightDetail(row) {
  detailFlight.value = row
  detailVisible.value = true
}

async function hydrateFromRoute() {
  const depAirQ = parsePositiveIntId(routeQuerySingle(route.query.departureAirportId))
  if (depAirQ != null) {
    try {
      const res = await airportApi.getById(depAirQ)
      if (res?.data) {
        const row = res.data
        searchForm.departureAirportId = String(row.id)
        depAirportHits.value = [row]
        onDepAirportChange(searchForm.departureAirportId)
      }
    } catch (_) {
      /* 忽略 */
    }
  } else {
    const depCity = routeQuerySingle(route.query.departureCityId)
    if (depCity) searchForm.departureCityId = depCity
  }

  const arrAirQ = parsePositiveIntId(routeQuerySingle(route.query.arriveAirportId))
  if (arrAirQ != null) {
    try {
      const res = await airportApi.getById(arrAirQ)
      if (res?.data) {
        const row = res.data
        searchForm.arriveAirportId = String(row.id)
        arrAirportHits.value = [row]
        onArrAirportChange(searchForm.arriveAirportId)
      }
    } catch (_) {
      /* 忽略 */
    }
  } else {
    const arrCity = routeQuerySingle(route.query.arriveCityId)
    if (arrCity) searchForm.arriveCityId = arrCity
  }
}

onMounted(() => {
  ;(async () => {
    try {
      const res = await cityApi.list()
      cityOptions.value = Array.isArray(res.data) ? res.data : []
      if (route.query.departDate) {
        searchForm.departDate = String(route.query.departDate)
      }
      if (route.query.cabinType) {
        searchForm.cabinType = String(route.query.cabinType)
      }
      if (route.query.returnDate) {
        // 预留：返程日期展示与第二程查询
      }
      await hydrateFromRoute()
    } catch (error) {
      cityOptions.value = []
    } finally {
      const canSearch =
        (searchForm.departureAirportId && searchForm.arriveAirportId) ||
        (searchForm.departureCityId && searchForm.arriveCityId)
      if (canSearch) {
        await handleSearch()
      }
    }
  })()
})
</script>

<style scoped>
.flight-search {
  max-width: 1200px;
}

.search-card {
  margin-bottom: 20px;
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

.flight-count {
  font-size: 14px;
  font-weight: normal;
  color: #909399;
  margin-left: auto;
}

.search-form {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}
.trip-hint {
  margin-bottom: 14px;
}
.search-hint {
  font-size: 13px;
  color: #606266;
  line-height: 1.5;
  margin: 0 0 12px;
}
.flight-no-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}
.itinerary-tag {
  margin: 0;
}
.route-line {
  font-size: 13px;
  line-height: 1.4;
  color: #303133;
}
.one-stop-avail .os-sum {
  margin: 0 0 12px;
  font-size: 14px;
}
.os-leg-title {
  margin: 10px 0 6px;
  font-weight: 600;
  font-size: 13px;
  color: #606266;
}
.os-leg-title.leg2 {
  margin-top: 14px;
}
.one-stop-detail .hint-muted {
  margin-top: 12px;
  font-size: 13px;
  color: #909399;
}
.sort-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 12px;
}
.sort-label {
  color: #6b7280;
  font-size: 13px;
}

.date-fallback-alert {
  margin-bottom: 12px;
}

.depart-cell {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
}
.flex-date-tag {
  margin: 0;
}

.price {
  color: #f56c6c;
  font-weight: 600;
  font-size: 16px;
}

.page-card {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.05);
}
</style>
