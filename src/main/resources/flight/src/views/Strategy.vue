<template>
  <section class="strategy-page">
    <div class="hero-banner">
      <div class="hero-mask">
        <p class="hero-en">AIR CHINA DESTINATION GUIDE</p>
        <h1 class="hero-title">目的地出行指南</h1>
        <p class="hero-desc">精选城市出行攻略，助你轻松规划旅途。</p>
      </div>
    </div>

    <div class="filter-panel">
      <div class="filter-row">
        <span class="filter-label">城市筛选</span>
        <div class="filter-tags">
          <button
            v-for="city in cityQuickTags"
            :key="city"
            class="filter-tag"
            :class="{ active: city === selectedCityName }"
            @click="handleCityTagClick(city)"
          >
            {{ city }}
          </button>
        </div>
      </div>
      <div class="filter-row">
        <span class="filter-label">类型筛选</span>
        <div class="filter-tags">
          <button
            v-for="item in typeQuickTags"
            :key="item.value"
            class="filter-tag"
            :class="{ active: selectedType === item.value }"
            @click="handleTypeTagClick(item.value)"
          >
            {{ item.label }}
          </button>
        </div>
      </div>
    </div>

    <p v-if="isHotelMode" class="hotel-mode-tip">
      当前为「酒店住宿」分类：展示酒店主数据与合作图片（仅展示；预订能力已下线，请以攻略与线下渠道为准）。
    </p>

    <div v-if="loading" class="card-grid">
      <div v-for="idx in skeletonRows" :key="idx" class="strategy-card">
        <el-skeleton animated>
          <template #template>
            <el-skeleton-item variant="image" style="width: 100%; height: 190px" />
            <div class="skeleton-body">
              <el-skeleton-item variant="p" style="width: 70%; height: 18px; margin-bottom: 10px" />
              <el-skeleton-item variant="p" style="width: 100%; margin-bottom: 8px" />
              <el-skeleton-item variant="p" style="width: 85%" />
            </div>
          </template>
        </el-skeleton>
      </div>
    </div>

    <template v-else>
      <div v-if="isHotelMode && pagedHotels.length > 0" class="card-grid">
        <article
          v-for="item in pagedHotels"
          :key="'hotel-' + item.id"
          class="strategy-card hotel-card"
          @click="openHotel(item.id)"
        >
          <div class="card-cover">
            <img
              v-if="hotelCoverOf(item)"
              :src="hotelCoverOf(item)"
              :alt="item.hotelName || '酒店'"
              :data-hotel-id="String(item.id)"
              @error="handleHotelImgError"
            />
            <div v-else class="cover-fallback">{{ (item.hotelName || '店').slice(0, 1) }}</div>
          </div>
          <div class="card-body">
            <h3 class="card-title">{{ item.hotelName || '-' }}</h3>
            <p class="card-summary">
              {{ item.address || '地址信息见详情' }}
            </p>
            <div class="card-meta">
              <el-tag size="small" effect="plain">{{ item.cityName || '未知城市' }}</el-tag>
              <el-tag size="small" type="warning">{{ (item.starLevel ?? '-') + ' 星' }}</el-tag>
              <span class="meta-hotel-price">¥{{ item.price ?? '-' }}</span>
            </div>
          </div>
        </article>
      </div>
      <div v-else-if="!isHotelMode && pagedStrategies.length > 0" class="card-grid">
        <article
          v-for="item in pagedStrategies"
          :key="item.id"
          class="strategy-card"
          @click="openDetail(item.id)"
        >
          <div class="card-cover">
            <img
              v-if="item.coverImageUrl"
              :src="coverOf(item)"
              :alt="item.title || '攻略封面'"
              @error="handleStrategyImgError"
            />
            <div v-else class="cover-fallback">{{ (item.title || '').slice(0, 1) }}</div>
          </div>
          <div class="card-body">
            <h3 class="card-title">{{ item.title || '-' }}</h3>
            <p class="card-summary">{{ item.summary || '精选出行内容正在完善中。' }}</p>
            <div class="card-meta">
              <el-tag size="small" effect="plain">{{ item.cityName || '未知城市' }}</el-tag>
              <el-tag size="small" type="danger">{{ typeLabel(item.type) }}</el-tag>
              <span class="meta-view"><el-icon><View /></el-icon>{{ item.viewCount ?? 0 }}</span>
            </div>
          </div>
        </article>
      </div>
      <el-empty
        v-else
        :description="isHotelMode ? '暂无符合条件的酒店，可更换城市筛选' : '暂无攻略内容，敬请期待'"
        class="empty-wrap"
      />
    </template>

    <el-dialog v-model="hotelDialogVisible" :title="hotelDetail?.hotelName || '酒店详情'" width="520px" destroy-on-close>
      <el-descriptions v-if="hotelDetail" :column="1" border>
        <el-descriptions-item label="城市">{{ hotelDetail.cityName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="地址">{{ hotelDetail.address || '-' }}</el-descriptions-item>
        <el-descriptions-item label="参考价">¥{{ hotelDetail.price ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="星级">{{ hotelDetail.starLevel ?? '-' }} 星</el-descriptions-item>
        <el-descriptions-item label="评分">{{ hotelDetail.score ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="点评数">{{ hotelDetail.commentCount ?? 0 }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <div class="pager-wrap" v-if="total > 0">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="size"
        :total="total"
        layout="total, sizes, prev, pager, next"
        :page-sizes="[12, 18, 24, 36]"
      />
    </div>
  </section>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'
import { ElMessage } from 'element-plus'
import { cityApi, hotelApi, strategyApi } from '@/api'

const router = useRouter()
const route = useRoute()
const loading = ref(false)
const strategies = ref([])
const hotels = ref([])
const cityQuickTags = ref([])
const selectedCityName = ref('')
const selectedCityId = ref(null)
const selectedType = ref('')
const cityIdMap = new Map()
const page = ref(1)
const size = ref(18)
const skeletonRows = [1, 2, 3, 4, 5, 6]
const typeQuickTags = [
  { label: '全部', value: '' },
  { label: '城市观光', value: 'CITY' },
  { label: '美食攻略', value: 'FOOD' },
  { label: '酒店住宿', value: 'HOTEL' }
]

const isHotelMode = computed(() => selectedType.value === 'HOTEL')

const total = computed(() => (isHotelMode.value ? hotels.value.length : strategies.value.length))

const pagedStrategies = computed(() => {
  const start = (page.value - 1) * size.value
  return strategies.value.slice(start, start + size.value)
})

const pagedHotels = computed(() => {
  const start = (page.value - 1) * size.value
  return hotels.value.slice(start, start + size.value)
})

const hotelDialogVisible = ref(false)
const hotelDetail = ref(null)

function typeLabel(type) {
  if (type === 'CITY') return '城市观光'
  if (type === 'FOOD') return '美食攻略'
  if (type === 'HOTEL') return '酒店住宿'
  return type || '综合攻略'
}

function coverOf(item) {
  const raw = String(item?.coverImageUrl || '').trim()
  if (!raw) return '/jpg/ad1.jpg'
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  if (raw.startsWith('/jpg/')) return raw
  return raw.startsWith('/') ? raw : `/${raw}`
}

function handleStrategyImgError(event) {
  const el = event?.target
  if (!el || el.dataset.fallbackApplied === '1') return
  el.dataset.fallbackApplied = '1'
  el.src = '/jpg/ad2.jpg'
}

function hotelCoverOf(item) {
  const u = String(item?.mainImageUrl || item?.imageUrl || '').trim()
  return u || ''
}

function handleHotelImgError(event) {
  const target = event?.target
  if (!target || target.dataset.fallbackApplied === '1') return
  target.dataset.fallbackApplied = '1'
  const id = target.getAttribute('data-hotel-id') || 'x'
  target.src = '/jpg/hotel1.jpg'
}

async function loadCities() {
  try {
    const res = await cityApi.list()
    const data = Array.isArray(res.data) ? res.data : (res.data?.data || [])
    cityIdMap.clear()
    data.forEach(item => {
      if (item?.cityName && item?.id) cityIdMap.set(item.cityName, item.id)
    })
    const baseCities = ['北京', '上海', '广州', '大连']
    const dynamicCities = data.map(item => item.cityName).filter(Boolean).slice(0, 8)
    const merged = [...baseCities, ...dynamicCities]
    cityQuickTags.value = [...new Set(merged)].slice(0, 8)
  } catch (error) {
    cityQuickTags.value = ['北京', '上海', '广州', '大连']
  }
}

async function loadData() {
  loading.value = true
  try {
    if (isHotelMode.value) {
      const params = {}
      if (selectedCityId.value != null) {
        params.cityId = selectedCityId.value
      } else if (selectedCityName.value) {
        params.city = selectedCityName.value
      }
      const res = await hotelApi.search(params)
      const data = res?.data ?? res
      hotels.value = Array.isArray(data) ? data : (data?.data || [])
      strategies.value = []
    } else {
      hotels.value = []
      const params = {}
      if (selectedCityId.value != null) params.cityId = selectedCityId.value
      if (selectedType.value) params.type = selectedType.value
      const res = await strategyApi.list(params)
      const data = res?.data ?? res
      strategies.value = Array.isArray(data) ? data : (data?.data || [])
    }
    page.value = 1
  } catch (error) {
    ElMessage.error(error?.message || (isHotelMode.value ? '加载酒店失败' : '加载攻略失败'))
    strategies.value = []
    hotels.value = []
  } finally {
    loading.value = false
  }
}

function handleTypeTagClick(type) {
  selectedType.value = type
  const q = { ...route.query }
  if (type === 'HOTEL') {
    q.type = 'HOTEL'
  } else {
    delete q.type
  }
  void router.replace({ path: route.path, query: q })
}

function handleCityTagClick(cityName) {
  if (cityName === selectedCityName.value) {
    selectedCityName.value = ''
    selectedCityId.value = null
  } else {
    selectedCityName.value = cityName
    selectedCityId.value = cityIdMap.get(cityName) ?? null
  }
  loadData()
}

function openDetail(strategyId) {
  void routerPushSafe(router, `/strategies/${strategyId}`)
}

function syncTypeFromRoute() {
  const t = String(route.query.type || '').toUpperCase()
  if (t === 'HOTEL') {
    selectedType.value = 'HOTEL'
  }
}

async function openHotel(hotelId) {
  const hid = parsePositiveIntId(hotelId)
  if (hid == null) {
    ElMessage.warning('酒店数据无效')
    return
  }
  try {
    const res = await hotelApi.detail(hid)
    hotelDetail.value = res?.data != null && typeof res.data === 'object' ? res.data : null
    hotelDialogVisible.value = true
  } catch (e) {
    ElMessage.error(e?.message || '加载酒店详情失败')
  }
}

onMounted(async () => {
  await loadCities()
  syncTypeFromRoute()
  await loadData()
})

watch(
  () => route.query.type,
  () => {
    syncTypeFromRoute()
    void loadData()
  }
)
</script>

<style scoped>
.strategy-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
  padding-bottom: 16px;
}

.hero-banner {
  width: 100%;
  border-radius: 16px;
  overflow: hidden;
  background: linear-gradient(130deg, #0f4c96 0%, #18589f 50%, #e31c3d 120%);
  min-height: 210px;
  position: relative;
}

.hero-mask {
  min-height: 210px;
  padding: 34px 32px;
  color: #fff;
  background: linear-gradient(to right, rgba(6, 28, 59, 0.55), rgba(6, 28, 59, 0.18));
}

.hero-en {
  margin: 0 0 8px;
  font-size: 12px;
  letter-spacing: 1.5px;
  opacity: 0.9;
}

.hero-title {
  margin: 0 0 12px;
  font-size: 34px;
  line-height: 1.2;
  font-weight: 700;
}

.hero-desc {
  margin: 0;
  font-size: 15px;
  opacity: 0.95;
}

.filter-panel {
  background: #fff;
  border: 1px solid #ebedf0;
  border-radius: 14px;
  padding: 14px 18px;
  box-shadow: 0 8px 22px rgba(15, 23, 42, 0.04);
}

.filter-row {
  display: flex;
  gap: 14px;
  align-items: flex-start;
}

.filter-row + .filter-row {
  margin-top: 10px;
}

.filter-label {
  width: 70px;
  color: #4b5563;
  font-size: 13px;
  line-height: 34px;
  flex-shrink: 0;
}

.filter-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.filter-tag {
  border: 1px solid #d7dbe2;
  background: #fff;
  color: #4b5563;
  border-radius: 999px;
  padding: 7px 14px;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s ease;
}

.filter-tag:hover {
  transform: translateY(-1px) scale(1.02);
  border-color: #e31c3d;
  color: #e31c3d;
}

.filter-tag.active {
  background: #e31c3d;
  border-color: #e31c3d;
  color: #fff;
  box-shadow: 0 8px 16px rgba(227, 28, 61, 0.24);
}

.hotel-mode-tip {
  margin: 0;
  padding: 10px 14px;
  font-size: 13px;
  color: #4b5563;
  background: #f9fafb;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
}

.meta-hotel-price {
  margin-left: auto;
  font-size: 15px;
  font-weight: 700;
  color: #e31c3d;
}

.card-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.strategy-card {
  background: #fff;
  border-radius: 14px;
  overflow: hidden;
  border: 1px solid #eceff3;
  box-shadow: 0 8px 22px rgba(15, 23, 42, 0.06);
  transition: transform 0.2s ease, box-shadow 0.2s ease;
  cursor: pointer;
}

.strategy-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 14px 28px rgba(15, 23, 42, 0.1);
}

.card-cover {
  height: 190px;
  overflow: hidden;
  background: #f3f4f6;
}

.card-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.25s ease;
}

.strategy-card:hover .card-cover img {
  transform: scale(1.04);
}

.cover-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #e31c3d;
  font-size: 36px;
  font-weight: 700;
  background: linear-gradient(135deg, rgba(227, 28, 61, 0.08), rgba(30, 136, 229, 0.08));
}

.card-body {
  padding: 14px 14px 16px;
}

.card-title {
  margin: 0;
  color: #111827;
  font-size: 17px;
  font-weight: 700;
  line-height: 1.35;
}

.card-summary {
  margin: 10px 0 0;
  color: #6b7280;
  font-size: 13px;
  line-height: 1.65;
  min-height: 43px;
}

.card-meta {
  margin-top: 12px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.meta-view {
  margin-left: auto;
  color: #6b7280;
  font-size: 13px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.empty-wrap {
  background: #fff;
  border-radius: 14px;
  border: 1px dashed #d9dde4;
  padding: 24px;
}

.pager-wrap {
  display: flex;
  justify-content: flex-end;
}

.skeleton-body {
  padding: 12px;
}

@media (max-width: 1024px) {
  .card-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .hero-mask {
    padding: 26px 20px;
  }

  .hero-title {
    font-size: 28px;
  }

  .filter-row {
    flex-direction: column;
    gap: 8px;
  }

  .filter-label {
    width: auto;
    line-height: 1.4;
  }

  .card-grid {
    grid-template-columns: 1fr;
  }
}
</style>

