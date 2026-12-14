<template>
  <div class="low-price-map-page" :class="{ transitioning: isTransitioning }">
    <section class="left-panel">
      <div class="panel-header">
        <h2>特价地图</h2>
        <p>价格越低颜色越深，点击城市查看推荐航班</p>
      </div>

      <div class="panel-controls">
        <el-form label-position="top" size="small">
          <el-form-item label="出发地">
            <el-select v-model="departureCityId" filterable @change="reloadDestinations">
              <el-option
                v-for="city in cityOptions"
                :key="city.id"
                :label="city.cityName"
                :value="Number(city.id)"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="价格区间">
            <el-slider
              v-model="priceRange"
              range
              :min="sliderMin"
              :max="sliderMax"
              :step="10"
              @change="reloadDestinations"
            />
            <div class="range-text">¥{{ priceRange[0] }} - ¥{{ priceRange[1] }}</div>
          </el-form-item>
        </el-form>
      </div>

      <div class="low-list-rebuild">
        <div class="low-list-title">30天特价目的地</div>
        <div class="low-list-body">
          <div
            class="low-list-item"
            v-for="item in destinationList"
            :key="item.cityId"
            :class="{ active: Number(activeCity?.cityId) === Number(item.cityId) }"
            @click="focusCity(item)"
          >
            <span>{{ item.cityName }}</span>
            <span class="price">¥{{ item.minPrice }}</span>
          </div>
          <el-empty v-if="!mapLoading && !destinationList.length" description="暂无特价目的地" />
        </div>
      </div>

      <div class="gallery-wrap">
        <div class="gallery-title">城市风景 / 攻略图</div>
        <div class="gallery-grid" v-loading="galleryLoading">
          <div class="gallery-item" v-for="item in cityGallery" :key="item.id">
            <img :src="previewUrl(item.imageUrl)" :alt="item.title || '城市图'" />
            <span>{{ item.title || '城市风景' }}</span>
          </div>
          <el-empty v-if="!galleryLoading && !cityGallery.length" description="暂无城市图" />
        </div>
      </div>
    </section>

    <section ref="mapSectionRef" class="map-section">
      <div id="lowPriceMapContainer" class="map-container" v-loading="mapLoading" />

      <el-card
        v-if="hoverCard.visible"
        class="hover-card"
        :style="{ left: `${hoverCard.x}px`, top: `${hoverCard.y}px` }"
        @mouseenter="onHoverCardEnter"
        @mouseleave="onHoverCardLeave"
      >
        <img :src="previewUrl(hoverCard.imageUrl)" alt="城市预览" />
        <div class="hover-meta">
          <strong>{{ hoverCard.cityName }}</strong>
          <span>¥{{ hoverCard.minPrice }} 起</span>
          <el-button type="primary" link @click="goFlights(hoverCard)">更多航班</el-button>
        </div>
      </el-card>

    </section>
  </div>
</template>

<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { lowPriceMapApi } from '@/api'
import { ElMessage } from 'element-plus'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'

const BAIDU_MAP_AK = import.meta.env.VITE_BAIDU_MAP_AK || ''
const DEFAULT_IMG = '/jpg/hotel1.jpg'
const COLOR_STEPS = ['#0b74ff', '#2c95ff', '#66b9ff', '#a7d7ff', '#e9f4ff']

const router = useRouter()
const cityOptions = ref([])
const departureCityId = ref(null)
const destinationList = ref([])
/** 滑块下限固定为 0，上限至少 600，避免与数据最低价绑死导致无法选低价区间 */
const priceRange = ref([0, 600])
const sliderMin = ref(0)
const sliderMax = ref(600)
const mapLoading = ref(false)
const galleryLoading = ref(false)
const cityGallery = ref([])
const activeCity = ref(null)
const isTransitioning = ref(false)
const mapSectionRef = ref(null)

const hoverCard = ref({
  visible: false,
  x: 0,
  y: 0,
  cityName: '',
  minPrice: 0,
  imageUrl: '',
  cityId: null,
  cheapestDepartDate: null
})

let mapInstance = null
let overlays = []
/** 出发地 → 当前关注目的地 的示意航线（与价格标签分开管理，避免被误删逻辑遗漏） */
let routePolyline = null
let routeAnimRaf = null
/** 递增以取消上一段「生长」动画，避免快速切换目的地时互相抢画 */
let routeAnimId = 0
/** 标记上悬停后延迟展示卡片 */
let hoverShowTimer = null
/** 离开标记/卡片后延迟隐藏，便于鼠标移到卡片上 */
let hoverHideTimer = null

const HOVER_SHOW_DELAY_MS = 200
const HOVER_HIDE_DELAY_MS = 320

function cancelHoverShowTimer() {
  if (hoverShowTimer) {
    clearTimeout(hoverShowTimer)
    hoverShowTimer = null
  }
}

function cancelHoverHideTimer() {
  if (hoverHideTimer) {
    clearTimeout(hoverHideTimer)
    hoverHideTimer = null
  }
}

function scheduleHoverHide() {
  cancelHoverHideTimer()
  hoverHideTimer = setTimeout(() => {
    hoverHideTimer = null
    hoverCard.value = {
      visible: false,
      x: 0,
      y: 0,
      cityName: '',
      minPrice: 0,
      imageUrl: '',
      cityId: null,
      cheapestDepartDate: null
    }
  }, HOVER_HIDE_DELAY_MS)
}

function onHoverCardEnter() {
  cancelHoverHideTimer()
}

function onHoverCardLeave() {
  scheduleHoverHide()
}

function computeHoverCardPosition(clientX, clientY) {
  const cardWidth = 220
  const cardHeight = 170
  const defaultPos = { x: 80, y: 80 }
  const sectionEl = mapSectionRef.value
  if (!sectionEl || !clientX || !clientY) return defaultPos
  const rect = sectionEl.getBoundingClientRect()
  const rawX = clientX - rect.left - cardWidth / 2
  const rawY = clientY - rect.top - cardHeight - 16
  const maxX = Math.max(12, rect.width - cardWidth - 12)
  const maxY = Math.max(12, rect.height - cardHeight - 12)
  return {
    x: Math.min(Math.max(12, rawX), maxX),
    y: Math.min(Math.max(12, rawY), maxY)
  }
}

function previewUrl(url) {
  const raw = String(url || '').trim()
  if (!raw) return DEFAULT_IMG
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  if (raw.startsWith('/jpg/')) {
    return raw
  }
  return raw.startsWith('/') ? raw : `/${raw}`
}

function priceColor(price, minPrice, maxPrice) {
  if (maxPrice <= minPrice) return COLOR_STEPS[0]
  const ratio = (price - minPrice) / (maxPrice - minPrice)
  const index = Math.min(COLOR_STEPS.length - 1, Math.max(0, Math.floor(ratio * COLOR_STEPS.length)))
  return COLOR_STEPS[index]
}

function createLabelHtml(item, minPrice, maxPrice, isDeparture = false) {
  if (isDeparture) {
    return `<div class="lp-marker departure"><span>✈</span><b>${item.cityName}</b></div>`
  }
  const color = priceColor(item.minPrice, minPrice, maxPrice)
  const lowTag = item.isLowest ? '<em>超值</em>' : ''
  return `<div class="lp-marker" style="background:${color}">
    <strong>¥${item.minPrice}</strong>
    <span>${item.cityName}</span>
    ${lowTag}
  </div>`
}

async function ensureMapSdk() {
  if (window.BMapGL) return true
  if (!BAIDU_MAP_AK) {
    ElMessage.warning('未配置百度地图 AK，地图将无法渲染')
    return false
  }
  const sdkPromiseKey = '__baiduMapWebGlSdkPromise__'
  const callbackName = '__onBaiduMapWebGlReady__'
  if (!window[sdkPromiseKey]) {
    window[sdkPromiseKey] = new Promise((resolve, reject) => {
      window[callbackName] = () => {
        resolve(true)
        delete window[callbackName]
      }
      const existed = document.querySelector('script[data-bmap-webgl="1"]')
      if (existed) return
      const script = document.createElement('script')
      script.src = `https://api.map.baidu.com/api?v=1.0&type=webgl&ak=${BAIDU_MAP_AK}&callback=${callbackName}`
      script.setAttribute('data-bmap-webgl', '1')
      script.onerror = () => {
        reject(new Error('百度地图 SDK 加载失败'))
        delete window[callbackName]
      }
      document.head.appendChild(script)
      setTimeout(() => {
        if (!window.BMapGL) {
          reject(new Error('百度地图 SDK 初始化超时'))
          delete window[callbackName]
        }
      }, 8000)
    }).catch((err) => {
      window[sdkPromiseKey] = null
      throw err
    })
  }
  try {
    await window[sdkPromiseKey]
  } catch (e) {
    ElMessage.error('地图脚本加载失败，请刷新后重试')
    return false
  }
  return !!window.BMapGL
}

function clearOverlays() {
  if (!mapInstance || !overlays.length) return
  overlays.forEach(ov => mapInstance.removeOverlay(ov))
  overlays = []
}

function clearRouteLine() {
  if (routeAnimRaf != null) {
    cancelAnimationFrame(routeAnimRaf)
    routeAnimRaf = null
  }
  routeAnimId++
  if (!mapInstance || !routePolyline) return
  try {
    mapInstance.removeOverlay(routePolyline)
  } catch (_) {
    /* ignore */
  }
  routePolyline = null
}

/**
 * 起终点间二次贝塞尔插点，在经纬度平面近似「弓形航线」，避免直来直去。
 * 控制点取中点沿法向偏移，bulge 与弦长成正比。
 */
function buildRouteCurvePoints(lng0, lat0, lng1, lat1) {
  const mx = (lng0 + lng1) / 2
  const my = (lat0 + lat1) / 2
  const dx = lng1 - lng0
  const dy = lat1 - lat0
  const len = Math.sqrt(dx * dx + dy * dy) || 1e-6
  const nx = -dy / len
  const ny = dx / len
  const bulge = len * 0.24
  const cLng = mx + nx * bulge
  const cLat = my + ny * bulge

  const n = 56
  const pts = []
  for (let i = 0; i <= n; i++) {
    const t = i / n
    const omt = 1 - t
    const lng = omt * omt * lng0 + 2 * omt * t * cLng + t * t * lng1
    const lat = omt * omt * lat0 + 2 * omt * t * cLat + t * t * lat1
    pts.push(new window.BMapGL.Point(lng, lat))
  }
  return pts
}

function createRoutePolylineStyle() {
  const style = {
    strokeColor: '#8eb8ff',
    strokeWeight: 2,
    strokeOpacity: 0.95,
    strokeStyle: 'dashed',
    strokeDasharray: [10, 8]
  }
  return style
}

function createRoutePolyline(subPath, style) {
  try {
    return new window.BMapGL.Polyline(subPath, { ...style })
  } catch (_) {
    const s = { ...style }
    delete s.strokeStyle
    delete s.strokeDasharray
    return new window.BMapGL.Polyline(subPath, s)
  }
}

/** 在出发地与当前 activeCity 之间绘制弧线；用 rAF 沿路径「生长」，模拟一笔画到目的地 */
function drawRouteLine() {
  if (!mapInstance || !window.BMapGL?.Polyline) return
  clearRouteLine()
  const dep = cityOptions.value.find(c => Number(c.id) === Number(departureCityId.value))
  const dest = activeCity.value
  if (!dep || !dest) return
  if (dep.longitude == null || dep.latitude == null) return
  if (dest.longitude == null || dest.latitude == null) return
  if (Number(dep.id) === Number(dest.cityId)) return

  const lng0 = Number(dep.longitude)
  const lat0 = Number(dep.latitude)
  const lng1 = Number(dest.longitude)
  const lat1 = Number(dest.latitude)
  const path = buildRouteCurvePoints(lng0, lat0, lng1, lat1)
  if (path.length < 2) return

  const style = createRoutePolylineStyle()
  const animId = ++routeAnimId
  const durationMs = 900

  routePolyline = createRoutePolyline(path.slice(0, 2), style)
  mapInstance.addOverlay(routePolyline)

  const t0 = typeof performance !== 'undefined' ? performance.now() : Date.now()

  function tick(now) {
    if (animId !== routeAnimId || !mapInstance || !routePolyline) return
    const elapsed = (typeof performance !== 'undefined' ? now : Date.now()) - t0
    const raw = Math.min(1, elapsed / durationMs)
    const eased = 1 - (1 - raw) ** 3
    const count = Math.max(2, Math.min(path.length, Math.floor(2 + eased * (path.length - 2))))
    const segment = path.slice(0, count)

    try {
      if (typeof routePolyline.setPath === 'function') {
        routePolyline.setPath(segment)
      } else {
        mapInstance.removeOverlay(routePolyline)
        routePolyline = createRoutePolyline(segment, style)
        mapInstance.addOverlay(routePolyline)
      }
    } catch (_) {
      /* ignore single frame errors */
    }

    if (raw < 1) {
      routeAnimRaf = requestAnimationFrame(tick)
    } else {
      try {
        if (typeof routePolyline?.setPath === 'function') {
          routePolyline.setPath(path)
        }
      } catch (_) {
        /* ignore */
      }
      routeAnimRaf = null
    }
  }

  routeAnimRaf = requestAnimationFrame(tick)
}

function bindLabelEvents(label, item) {
  label.addEventListener('mouseover', (e) => {
    cancelHoverHideTimer()
    cancelHoverShowTimer()
    hoverShowTimer = setTimeout(() => {
      hoverShowTimer = null
      const position = computeHoverCardPosition(e.domEvent?.clientX, e.domEvent?.clientY)
      hoverCard.value = {
        visible: true,
        x: position.x,
        y: position.y,
        cityName: item.cityName,
        minPrice: item.minPrice,
        imageUrl: item.imageUrl,
        cityId: item.cityId,
        cheapestDepartDate: item.cheapestDepartDate ?? null
      }
      activeCity.value = item
      loadCityGallery(item.cityId)
      drawRouteLine()
    }, HOVER_SHOW_DELAY_MS)
  })
  label.addEventListener('mouseout', () => {
    cancelHoverShowTimer()
    scheduleHoverHide()
  })
  label.addEventListener('click', () => {
    activeCity.value = item
    loadCityGallery(item.cityId)
    drawRouteLine()
  })
  label.addEventListener('dblclick', () => goFlights(item))
}

function renderMarkers() {
  if (!mapInstance) return
  clearRouteLine()
  clearOverlays()
  if (!destinationList.value.length) {
    drawRouteLine()
    return
  }

  const prices = destinationList.value.map(i => Number(i.minPrice) || 0)
  const minPrice = Math.min(...prices)
  const maxPrice = Math.max(...prices)

  destinationList.value.forEach((item) => {
    if (item.longitude == null || item.latitude == null) return
    const point = new window.BMapGL.Point(Number(item.longitude), Number(item.latitude))
    const label = new window.BMapGL.Label(createLabelHtml(item, minPrice, maxPrice, false), {
      position: point,
      offset: new window.BMapGL.Size(-24, -24)
    })
    label.setStyle({ border: 'none', background: 'transparent' })
    mapInstance.addOverlay(label)
    overlays.push(label)
    bindLabelEvents(label, item)
  })

  const dep = cityOptions.value.find(c => Number(c.id) === Number(departureCityId.value))
  if (dep && dep.longitude != null && dep.latitude != null) {
    const depPoint = new window.BMapGL.Point(Number(dep.longitude), Number(dep.latitude))
    const depLabel = new window.BMapGL.Label(createLabelHtml(dep, minPrice, maxPrice, true), {
      position: depPoint,
      offset: new window.BMapGL.Size(-20, -20)
    })
    depLabel.setStyle({ border: 'none', background: 'transparent' })
    mapInstance.addOverlay(depLabel)
    overlays.push(depLabel)
  }

  drawRouteLine()
}

async function initMap() {
  const ok = await ensureMapSdk()
  if (!ok) return
  await nextTick()
  mapInstance = new window.BMapGL.Map('lowPriceMapContainer')
  mapInstance.centerAndZoom(new window.BMapGL.Point(104.195397, 35.86166), 5)
  mapInstance.enableScrollWheelZoom(true)
  mapInstance.addControl(new window.BMapGL.NavigationControl())
  mapInstance.addControl(new window.BMapGL.ScaleControl())
  // Layout 切换后强制重算，避免地图宽度坍缩成窄条
  setTimeout(() => {
    try {
      mapInstance?.checkResize?.()
    } catch (e) {
      console.warn('[Map] checkResize failed:', e)
    }
  }, 60)
}

async function loadCityGallery(cityId) {
  const cid = parsePositiveIntId(cityId)
  if (cid == null) return
  galleryLoading.value = true
  try {
    const res = await lowPriceMapApi.cityGallery(cid)
    cityGallery.value = Array.isArray(res.data) ? res.data : []
  } catch (e) {
    cityGallery.value = []
  } finally {
    galleryLoading.value = false
  }
}

async function reloadDestinations() {
  const dep = parsePositiveIntId(departureCityId.value)
  if (dep == null) return
  mapLoading.value = true
  try {
    const res = await lowPriceMapApi.destinations({
      departureCityId: dep,
      minPrice: priceRange.value[0],
      maxPrice: priceRange.value[1]
    })
    destinationList.value = Array.isArray(res.data) ? res.data : []
    activeCity.value = destinationList.value[0] || null
    if (activeCity.value) {
      await loadCityGallery(activeCity.value.cityId)
    } else {
      cityGallery.value = []
    }
    renderMarkers()
  } catch (e) {
    destinationList.value = []
    cityGallery.value = []
    ElMessage.error(e?.message || '加载目的地失败')
  } finally {
    mapLoading.value = false
  }
}

function focusCity(item) {
  activeCity.value = item
  loadCityGallery(item.cityId)
  if (mapInstance && item.longitude != null && item.latitude != null) {
    mapInstance.panTo(new window.BMapGL.Point(Number(item.longitude), Number(item.latitude)))
    mapInstance.setZoom(6)
  }
  drawRouteLine()
}

function formatCheapestDepartDate(v) {
  if (v == null || v === '') return ''
  const s = String(v)
  return s.length >= 10 ? s.slice(0, 10) : s
}

function isoTodayYmd() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${m}-${day}`
}

function goFlights(item) {
  if (!departureCityId.value || !item?.cityId) return
  const today = isoTodayYmd()
  let departDate = formatCheapestDepartDate(item.cheapestDepartDate)
  if (!departDate || departDate < today) {
    departDate = today
  }
  isTransitioning.value = true
  setTimeout(() => {
    void routerPushSafe(router, {
      path: '/flights',
      query: {
        departureCityId: departureCityId.value,
        arriveCityId: item.cityId,
        departDate
      }
    })
  }, 360)
}

async function initPageData() {
  const [citiesRes, depRes] = await Promise.all([
    lowPriceMapApi.cities(),
    lowPriceMapApi.departureFromIp()
  ])
  cityOptions.value = Array.isArray(citiesRes.data) ? citiesRes.data : []
  const depId = parsePositiveIntId(depRes?.data?.cityId)
  const firstId = parsePositiveIntId(cityOptions.value[0]?.id)
  departureCityId.value = depId ?? firstId ?? null

  const depForPrices = parsePositiveIntId(departureCityId.value)
  if (depForPrices == null) return
  const prices = await lowPriceMapApi.destinations({ departureCityId: depForPrices })
  const data = Array.isArray(prices.data) ? prices.data : []
  const max = data.length ? Math.max(...data.map(i => Number(i.minPrice) || 0)) : 0
  sliderMin.value = 0
  const roundedUp = Math.ceil(max / 10) * 10
  sliderMax.value = Math.max(600, roundedUp)
  const hi = Math.min(600, sliderMax.value)
  priceRange.value = [0, hi]
}

onMounted(async () => {
  try {
    await initPageData()
    await initMap()
    await reloadDestinations()
  } catch (e) {
    ElMessage.error(e?.message || '特价地图初始化失败')
  }
})
</script>

<style scoped>
.low-price-map-page {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 14px;
  height: calc(100vh - 72px);
  min-height: 0;
  width: 100%;
  transition: all 0.4s ease-in-out;
}
.low-price-map-page.transitioning {
  transform: scale(1.03);
  opacity: 0;
}
.left-panel {
  background: #fff;
  border-radius: 12px;
  border: 1px solid #e5e7eb;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  height: 100%;
  overflow-y: auto;
  overflow-x: hidden;
}
.panel-header h2 {
  margin: 0;
  font-size: 20px;
}
.panel-header p {
  margin: 6px 0 0;
  color: #6b7280;
  font-size: 12px;
}
.range-text {
  color: #6b7280;
  font-size: 12px;
}
.low-list-rebuild {
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 10px;
  background: #fff;
}
.low-list-title {
  font-size: 14px;
  font-weight: 700;
  color: #1f2937;
  margin-bottom: 8px;
}
.low-list-body {
  max-height: 220px;
  overflow: auto;
}
.low-list-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px dashed #e5e7eb;
  padding: 8px 2px;
  cursor: pointer;
  transition: background-color 0.2s ease;
}
.low-list-item:hover {
  background: #f8fbff;
}
.low-list-item.active {
  background: #f2f8ff;
}
.low-list-item .price {
  color: #1677ff;
  font-weight: 700;
}
.gallery-wrap {
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  padding: 10px;
  background: #fff;
}
.gallery-title {
  font-weight: 700;
  margin-bottom: 8px;
}
.gallery-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  max-height: 280px;
  overflow: auto;
}
.gallery-item {
  border-radius: 8px;
  border: 1px solid #e5e7eb;
  overflow: hidden;
  background: #fff;
}
.gallery-item img {
  width: 100%;
  height: 82px;
  object-fit: cover;
  display: block;
}
.gallery-item span {
  font-size: 12px;
  display: block;
  padding: 6px;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
.map-section {
  position: relative;
  background: #fff;
  border-radius: 12px;
  border: 1px solid #e5e7eb;
  overflow: hidden;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
}
.map-container {
  flex: 1;
  min-height: 0;
  width: 100%;
}
:deep(.lp-marker) {
  border-radius: 8px;
  color: #fff;
  min-width: 56px;
  padding: 5px 7px;
  line-height: 1.15;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);
}
:deep(.lp-marker strong) {
  display: block;
  font-size: 14px;
  font-weight: 700;
}
:deep(.lp-marker span) {
  font-size: 11px;
  opacity: 0.95;
}
:deep(.lp-marker em) {
  position: absolute;
  right: -6px;
  top: -9px;
  font-style: normal;
  font-size: 10px;
  color: #fff;
  background: #ff5f45;
  border-radius: 999px;
  padding: 1px 6px;
}
:deep(.lp-marker.departure) {
  background: #ff5f45;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.hover-card {
  position: absolute;
  width: 220px;
  z-index: 999;
  pointer-events: auto;
}
.hover-card :deep(.el-card__body) {
  padding: 8px;
}
.hover-card img {
  width: 100%;
  height: 120px;
  border-radius: 6px;
  object-fit: cover;
}
.hover-meta {
  margin-top: 8px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.hover-meta span {
  color: #1677ff;
  font-weight: 700;
}
@media (max-width: 1280px) {
  .low-price-map-page {
    grid-template-columns: 1fr;
    height: auto;
  }
  .left-panel {
    height: auto;
    overflow: visible;
  }
  .map-container {
    height: 560px;
    flex: none;
  }
}
</style>

