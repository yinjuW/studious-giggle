<template>
  <div class="home-page">
    <!-- Banner：有主广告时全宽 16:4 轮播；无配置时展示精简欢迎条 -->
    <section v-if="mainAds.length" class="banner-wrap" aria-label="首页主视觉轮播">
      <el-carousel
        class="hero-carousel"
        height="300px"
        indicator-position="outside"
        :interval="3000"
        :autoplay="heroAutoplay"
        arrow="hover"
        effect="fade"
        @mouseenter="heroAutoplay = false"
        @mouseleave="heroAutoplay = true"
      >
        <el-carousel-item v-for="ad in mainAdsLimited" :key="ad.id || ad.title">
          <div class="banner-slide">
            <img
              v-if="!isAdImageBroken(ad)"
              class="banner-bg"
              :src="ad.imageUrl"
              :alt="getAdMainTitle(ad) || '首页推荐'"
              loading="lazy"
              @error="markAdImageBroken(ad)"
            />
            <div v-else class="banner-bg banner-bg-fallback" role="img" :aria-label="getAdMainTitle(ad) || '精选出行推荐'" />
            <div class="banner-overlay">
              <h2 class="banner-title">{{ getAdMainTitle(ad) }}</h2>
              <p class="banner-sub">{{ getAdSubTitle(ad) }}</p>
              <div class="banner-actions">
                <el-button type="danger" class="btn-primary" @click.stop="bannerBook(ad)">立即订票</el-button>
                <el-button class="btn-secondary" @click.stop="void routerPushSafe(router, '/flight-status')">查询动态</el-button>
              </div>
            </div>
          </div>
        </el-carousel-item>
      </el-carousel>
    </section>

    <section v-else class="hero-compact page-card">
      <div class="hero-compact-title">欢迎使用机票预订系统</div>
      <p class="hero-compact-sub">覆盖机票预订、在线支付、值机、退改签与行李服务的一站式出行平台。</p>
      <div class="banner-actions">
        <el-button type="danger" class="btn-primary" @click="void routerPushSafe(router, '/flights')">立即订票</el-button>
        <el-button class="btn-secondary" @click="void routerPushSafe(router, '/flight-status')">查询动态</el-button>
      </div>
    </section>

    <!-- 航司公告：横向滚动 -->
    <div class="notice-board" role="region" aria-label="航司公告">
      <div class="notice-tag">航司公告</div>
      <div
        class="notice-marquee-outer"
        @mouseenter="marqueePaused = true"
        @mouseleave="marqueePaused = false"
      >
        <div class="notice-marquee" :class="{ paused: marqueePaused }">
          <div class="notice-track">
            <template v-for="(item, idx) in noticeDup" :key="`a-${idx}`">
              <a
                v-if="noticeIsExternal(item)"
                class="notice-marquee-item"
                :href="resolveNoticeLink(item.linkUrl)"
                target="_blank"
                rel="noopener noreferrer"
              >
                <span class="n-title">{{ item.title }}</span>
                <span class="n-time">{{ item.createTime || '' }}</span>
              </a>
              <router-link
                v-else-if="noticeIsInternalJump(item)"
                class="notice-marquee-item"
                :to="noticeInternalTo(item)"
              >
                <span class="n-title">{{ item.title }}</span>
                <span class="n-time">{{ item.createTime || '' }}</span>
              </router-link>
              <router-link
                v-else-if="item.id"
                class="notice-marquee-item"
                :to="`/notices/${item.id}`"
              >
                <span class="n-title">{{ item.title }}</span>
                <span class="n-time">{{ item.createTime || '' }}</span>
              </router-link>
              <span v-else class="notice-marquee-item is-static">
                <span class="n-title">{{ item.title }}</span>
              </span>
            </template>
          </div>
          <div class="notice-track" aria-hidden="true">
            <template v-for="(item, idx) in noticeDup" :key="`b-${idx}`">
              <a
                v-if="noticeIsExternal(item)"
                class="notice-marquee-item"
                :href="resolveNoticeLink(item.linkUrl)"
                target="_blank"
                rel="noopener noreferrer"
              >
                <span class="n-title">{{ item.title }}</span>
                <span class="n-time">{{ item.createTime || '' }}</span>
              </a>
              <router-link
                v-else-if="noticeIsInternalJump(item)"
                class="notice-marquee-item"
                :to="noticeInternalTo(item)"
              >
                <span class="n-title">{{ item.title }}</span>
                <span class="n-time">{{ item.createTime || '' }}</span>
              </router-link>
              <router-link
                v-else-if="item.id"
                class="notice-marquee-item"
                :to="`/notices/${item.id}`"
              >
                <span class="n-title">{{ item.title }}</span>
                <span class="n-time">{{ item.createTime || '' }}</span>
              </router-link>
              <span v-else class="notice-marquee-item is-static">
                <span class="n-title">{{ item.title }}</span>
              </span>
            </template>
          </div>
        </div>
      </div>
      <router-link class="notice-more" to="/notices">更多公告</router-link>
    </div>

    <!-- 快速预订 -->
    <div class="page-card booking-card">
      <div class="section-head">
        <div class="page-title">快速预订</div>
        <el-radio-group v-model="searchForm.tripType" size="small" @change="onTripTypeChange">
          <el-radio-button value="ONEWAY">单程</el-radio-button>
          <el-radio-button value="ROUND">往返</el-radio-button>
          <el-radio-button value="MULTI">多程</el-radio-button>
        </el-radio-group>
      </div>

      <el-form ref="searchFormRef" :model="searchForm" :rules="searchRules" label-width="96px" class="booking-form">
        <template v-if="searchForm.tripType !== 'MULTI'">
          <div class="hot-city-row">
            <span class="hot-city-label">热门：</span>
            <el-button
              v-for="name in hotCityNames"
              :key="name"
              size="small"
              plain
              class="hot-city-btn"
              @click="applyHotCity(name)"
            >
              {{ name }}
            </el-button>
            <el-button text type="danger" class="swap-btn" @click="swapCities" aria-label="互换出发地与目的地">
              互换城市
            </el-button>
          </div>
          <el-row :gutter="12">
            <el-col :xs="24" :sm="12" :md="6">
              <el-form-item label="出发城市" prop="departureCityId">
                <el-select
                  v-model="searchForm.departureCityId"
                  placeholder="请选择出发城市"
                  filterable
                  class="field-full"
                  @change="onHomeDepCityChange"
                >
                  <el-option v-for="city in cities" :key="city.id" :label="city.cityName" :value="String(city.id)" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12" :md="6">
              <el-form-item label="出发机场" prop="departureAirportId">
                <el-select
                  v-model="searchForm.departureAirportId"
                  placeholder="先选城市再选机场"
                  filterable
                  class="field-full"
                  :disabled="!searchForm.departureCityId"
                  @visible-change="(open) => open && loadHomeDepAirports()"
                >
                  <el-option
                    v-for="a in depAirportOptions"
                    :key="'hd-' + a.id"
                    :label="`${a.airportName || ''} ${a.iataCode || ''}`.trim()"
                    :value="String(a.id)"
                  />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12" :md="6">
              <el-form-item label="到达城市" prop="arriveCityId">
                <el-select
                  v-model="searchForm.arriveCityId"
                  placeholder="请选择到达城市"
                  filterable
                  class="field-full"
                  @change="onHomeArrCityChange"
                >
                  <el-option v-for="city in cities" :key="'ac-' + city.id" :label="city.cityName" :value="String(city.id)" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :xs="24" :sm="12" :md="6">
              <el-form-item label="到达机场" prop="arriveAirportId">
                <el-select
                  v-model="searchForm.arriveAirportId"
                  placeholder="先选城市再选机场"
                  filterable
                  class="field-full"
                  :disabled="!searchForm.arriveCityId"
                  @visible-change="(open) => open && loadHomeArrAirports()"
                >
                  <el-option
                    v-for="a in arrAirportOptions"
                    :key="'ha-' + a.id"
                    :label="`${a.airportName || ''} ${a.iataCode || ''}`.trim()"
                    :value="String(a.id)"
                  />
                </el-select>
              </el-form-item>
            </el-col>
          </el-row>
          <el-row :gutter="12">
            <el-col :xs="24" :sm="12" :md="6">
              <el-form-item label="出发日期" prop="departDate">
                <el-date-picker
                  v-model="searchForm.departDate"
                  type="date"
                  class="field-full"
                  format="YYYY-MM-DD"
                  value-format="YYYY-MM-DD"
                  placeholder="选择出发日期"
                  :disabled-date="disablePastDate"
                />
              </el-form-item>
            </el-col>
            <el-col v-if="searchForm.tripType === 'ROUND'" :xs="24" :sm="12" :md="6">
              <el-form-item label="返程日期" prop="returnDate">
                <el-date-picker
                  v-model="searchForm.returnDate"
                  type="date"
                  class="field-full"
                  format="YYYY-MM-DD"
                  value-format="YYYY-MM-DD"
                  placeholder="选择返程日期"
                  :disabled-date="disableBeforeDepart"
                />
              </el-form-item>
            </el-col>
          </el-row>
        </template>

        <template v-else>
          <div v-for="(leg, index) in searchForm.legs" :key="index" class="multi-leg">
            <div class="multi-leg-title">第 {{ index + 1 }} 段</div>
            <el-row :gutter="12">
              <el-col :xs="24" :sm="8">
                <el-form-item :label="`出发地`">
                  <el-select v-model="leg.departureCityId" filterable placeholder="出发地" class="field-full">
                    <el-option v-for="city in cities" :key="city.id" :label="city.cityName" :value="String(city.id)" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="8">
                <el-form-item :label="`目的地`">
                  <el-select v-model="leg.arriveCityId" filterable placeholder="目的地" class="field-full">
                    <el-option v-for="city in cities" :key="city.id" :label="city.cityName" :value="String(city.id)" />
                  </el-select>
                </el-form-item>
              </el-col>
              <el-col :xs="24" :sm="8">
                <el-form-item :label="`出发日期`">
                  <el-date-picker
                    v-model="leg.departDate"
                    type="date"
                    class="field-full"
                    format="YYYY-MM-DD"
                    value-format="YYYY-MM-DD"
                    :disabled-date="disablePastDate"
                  />
                </el-form-item>
              </el-col>
            </el-row>
          </div>
          <el-button v-if="searchForm.legs.length < 3" text type="primary" @click="addLeg">+ 添加一段行程</el-button>
          <el-button v-if="searchForm.legs.length > 1" text type="danger" @click="removeLastLeg">移除末段</el-button>
        </template>

        <el-row :gutter="12" class="booking-row-2">
          <el-col :xs="24" :sm="8" :md="6">
            <el-form-item label="舱位等级">
              <el-select v-model="searchForm.cabinType" placeholder="默认经济舱" clearable class="field-full">
                <el-option label="经济舱" value="ECONOMY" />
                <el-option label="商务舱" value="BUSINESS" />
                <el-option label="头等舱" value="FIRST" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="16" :md="12">
            <el-form-item label="乘机人数">
              <div class="pax-row">
                <span class="pax-item">成人<el-input-number v-model="searchForm.adults" :min="1" :max="9" size="small" /></span>
                <span class="pax-item">儿童<el-input-number v-model="searchForm.children" :min="0" :max="8" size="small" /></span>
                <span class="pax-item">婴儿<el-input-number v-model="searchForm.infants" :min="0" :max="8" size="small" /></span>
              </div>
            </el-form-item>
          </el-col>
          <el-col :xs="24" :sm="24" :md="6" class="history-col">
            <el-form-item label="最近查询">
              <el-select
                v-model="historyPick"
                placeholder="一键填充历史条件"
                clearable
                filterable
                class="field-full"
                @change="applyHistory"
              >
                <el-option v-for="(h, i) in searchHistory" :key="i" :label="historyLabel(h)" :value="i" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-form-item>
          <el-button type="danger" class="search-submit" :loading="searchLoading" @click="submitSearch">搜索航班</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="page-card section-card home-low-map-card">
      <div class="section-head">
        <div class="section-title">特价地图</div>
        <el-button text type="primary" @click="void routerPushSafe(router, '/map')">更多目的地</el-button>
      </div>
      <div class="home-low-map-toolbar">
        <el-select
          v-model="homeMapDepartureCityId"
          filterable
          size="small"
          placeholder="选择出发地"
          class="home-low-map-departure"
          @change="reloadHomeMapDestinations"
        >
          <el-option
            v-for="city in homeMapCityOptions"
            :key="city.id"
            :label="city.cityName"
            :value="Number(city.id)"
          />
        </el-select>
        <div class="home-low-map-range">
          <span>价格区间</span>
          <el-slider
            v-model="homeMapPriceRange"
            range
            :min="homeMapSliderMin"
            :max="homeMapSliderMax"
            :step="10"
            size="small"
            @change="reloadHomeMapDestinations"
          />
        </div>
      </div>
      <div v-if="homeMapActiveCity" class="home-low-map-active-bar">
        <div class="title">{{ homeMapDepartureCityName }} → {{ homeMapActiveCity.cityName }}</div>
        <div class="desc">特价参考：¥{{ homeMapActiveCity.minPrice }} 起</div>
        <el-button size="small" type="primary" @click="goHomeMapFlights(homeMapActiveCity)">立即查看航班</el-button>
      </div>
      <div class="home-low-map-body">
        <div class="home-low-map-list" v-loading="homeMapLoading">
          <div
            v-for="item in homeMapDestinationList.slice(0, 8)"
            :key="item.cityId"
            class="home-low-map-item"
            :class="{ active: Number(homeMapActiveCity?.cityId) === Number(item.cityId) }"
            @click="focusHomeMapCity(item)"
          >
            <div class="city">{{ item.cityName }}</div>
            <div class="meta">近30天特价</div>
            <div class="price">¥{{ item.minPrice }} 起</div>
            <el-button text type="primary" @click.stop="goHomeMapFlights(item)">更多航班</el-button>
          </div>
          <el-empty
            v-if="!homeMapLoading && !homeMapDestinationList.length"
            description="暂无特价目的地"
            :image-size="64"
          />
        </div>
        <div class="home-low-map-canvas-wrap">
          <div id="homeLowPriceMapContainer" class="home-low-map-canvas" v-loading="homeMapLoading" />
        </div>
      </div>
    </div>

    <div class="content-grid">
      <div>
        <div class="page-card section-card">
          <div class="section-head">
            <div class="section-title">热门航线推荐</div>
            <el-button text type="primary" @click="shuffleHotRoutes">换一批</el-button>
          </div>
          <el-row :gutter="12">
            <el-col :xs="24" :sm="12" v-for="route in hotRoutes" :key="route.id">
              <div class="hot-route-card" @click="pickHotRoute(route)">
                <div class="hot-route-top">
                  <span class="hot-name">{{ route.fromCity }} → {{ route.toCity }}</span>
                  <span class="hot-tags">
                    <el-tag v-if="route.direct" size="small" type="success" effect="plain">直飞</el-tag>
                    <el-tag v-if="route.deal" size="small" type="danger" effect="plain">特价</el-tag>
                  </span>
                </div>
                <div class="hot-meta">{{ route.flightNo }}</div>
                <div class="hot-meta muted">
                  {{ formatDt(route.departTime) }} 起飞 · {{ formatDt(route.arriveTime) }} 到达
                </div>
                <div class="hot-price">¥{{ route.price || '-' }}<span class="yen-tip"> 起</span></div>
              </div>
            </el-col>
          </el-row>
        </div>

        <div class="page-card section-card">
          <div class="section-head">
            <div class="section-title">热门攻略</div>
            <el-button text type="primary" @click="void routerPushSafe(router, '/strategies')">更多攻略</el-button>
          </div>
          <div class="strategy-filter">
            <el-button
              v-for="tag in strategyTags"
              :key="tag.value || 'all'"
              size="small"
              :type="strategyFilter === tag.value ? 'danger' : 'default'"
              plain
              @click="onHomeStrategyTag(tag)"
            >
              {{ tag.label }}
            </el-button>
          </div>
          <el-row :gutter="12">
            <el-col :xs="24" :sm="12" v-for="item in filteredStrategies" :key="item.id">
              <article class="strategy-card" @click="goStrategyDetail(item.id)">
                <div class="strategy-cover">
                  <img
                    v-if="item.coverImageUrl"
                    :src="item.coverImageUrl"
                    :alt="item.title || '攻略封面'"
                    loading="lazy"
                  />
                  <div v-else class="strategy-cover-fallback">{{ (item.title || '').slice(0, 1) }}</div>
                </div>
                <div class="strategy-body">
                  <h3 class="strategy-title line-clamp-2">{{ item.title }}</h3>
                  <div class="strategy-meta">
                    <el-tag size="small" effect="plain">{{ item.cityName || '热门' }}</el-tag>
                    <span class="meta-num">浏览 {{ item.viewCount || 0 }}</span>
                  </div>
                </div>
              </article>
            </el-col>
          </el-row>
        </div>
      </div>

      <div>
        <div class="page-card section-card">
          <div class="section-title">服务办理</div>
          <div class="service-grid">
            <div
              v-for="svc in services"
              :key="svc.path"
              class="service-item"
              :class="{ highlight: svc.key === 'checkin' && checkinHighlight }"
              role="button"
              :aria-label="svc.label"
              @click="goService(svc.path)"
            >
              <el-icon class="svc-icon" :size="22"><component :is="svc.icon" /></el-icon>
              <div class="svc-label">{{ svc.label }}</div>
            </div>
          </div>
        </div>

        <div class="page-card section-card">
          <div class="section-title">品牌推荐</div>
          <div v-if="rightAds.length" class="brand-scroller">
            <a
              v-for="ad in rightAds"
              :key="ad.id"
              class="brand-card"
              :href="brandHref(ad)"
              rel="noreferrer"
              @click.prevent="openBrand(ad)"
            >
              <div class="brand-logo-wrap">
                <img
                  v-if="!isAdImageBroken(ad)"
                  :src="ad.imageUrl"
                  class="brand-logo"
                  :alt="getBrandName(ad)"
                  loading="lazy"
                  @error="markAdImageBroken(ad)"
                />
                <div v-else class="brand-logo brand-logo-fallback">{{ getBrandName(ad).slice(0, 2) }}</div>
              </div>
              <div class="brand-name line-clamp-1">{{ getBrandName(ad) }}</div>
              <div class="brand-desc line-clamp-1">{{ getBrandDesc(ad) }}</div>
              <el-tag size="small" type="danger" effect="light" class="brand-tag">专属优惠</el-tag>
            </a>
          </div>
          <el-empty v-else description="暂无品牌推荐" :image-size="80" />
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Check,
  Position,
  Suitcase,
  RefreshRight,
  Document,
  Umbrella
} from '@element-plus/icons-vue'
import { adApi, airportApi, cityApi, flightApi, lowPriceMapApi, orderApi, strategyApi } from '@/api'
import { useUserStore } from '@/stores/user'
import { useOrderStore } from '@/stores/order'
import { navigateToCheckin } from '@/utils/checkinEntry'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'
import { NOTICE_FALLBACK_ROWS } from '@/constants/defaultNotices'

const HISTORY_KEY = 'home_flight_search_history_v1'
const BACKEND_ORIGIN = 'http://localhost:8080'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const orderStore = useOrderStore()

/** 首页「服务办理-值机」与顶栏一致：防连点导致导航竞态 */
let homeCheckinNavLock = false
const cities = ref([])
const allFlightsPool = ref([])
const hotRoutes = ref([])
const hotOffset = ref(0)
const mainAds = ref([])
const rightAds = ref([])
const allStrategies = ref([])
const noticeRows = ref([])
const brokenAdImages = ref(new Set())
const heroAutoplay = ref(true)
const marqueePaused = ref(false)
const searchFormRef = ref(null)
const searchLoading = ref(false)
const historyPick = ref(null)
const searchHistory = ref([])
const checkinHighlight = ref(false)
const BAIDU_MAP_AK = import.meta.env.VITE_BAIDU_MAP_AK || ''
const HOME_MAP_COLORS = ['#0b74ff', '#2c95ff', '#66b9ff', '#a7d7ff', '#e9f4ff']

const homeMapCityOptions = ref([])
const homeMapDepartureCityId = ref(null)
const homeMapDestinationList = ref([])
const homeMapPriceRange = ref([0, 600])
const homeMapSliderMin = ref(0)
const homeMapSliderMax = ref(600)
const homeMapActiveCity = ref(null)
const homeMapLoading = ref(false)

let homeMapInstance = null
let homeMapOverlays = []

const hotCityNames = ['北京', '上海', '广州', '深圳', '成都']

const strategyTags = [
  { label: '全部', value: '' },
  { label: '城市打卡', value: 'CITY' },
  { label: '美食攻略', value: 'FOOD' },
  { label: '机场中转', value: 'AIRPORT' },
  { label: '住宿指南', value: 'HOTEL' }
]
const strategyFilter = ref('')

function onHomeStrategyTag(tag) {
  if (tag.value === 'HOTEL') {
    void routerPushSafe(router, '/strategies?type=HOTEL')
    return
  }
  strategyFilter.value = tag.value
}

const services = [
  { key: 'checkin', label: '在线值机', path: '/checkin', icon: Check },
  { key: 'seat', label: '预选座位', path: '/pre-seat', icon: Position },
  { key: 'baggage', label: '额外行李托运', path: '/extra-baggage', icon: Suitcase },
  { key: 'refund', label: '退改签服务', path: '/refund-change', icon: RefreshRight },
  { key: 'orders', label: '我的订单', path: '/my-orders', icon: Document },
  { key: 'insurance', label: '出行保险', path: '/travel-tips', icon: Umbrella }
]

const searchForm = reactive({
  tripType: 'ONEWAY',
  departureCityId: '',
  departureAirportId: '',
  arriveCityId: '',
  arriveAirportId: '',
  departDate: '',
  returnDate: '',
  cabinType: 'ECONOMY',
  adults: 1,
  children: 0,
  infants: 0,
  legs: [
    { departureCityId: '', arriveCityId: '', departDate: '' },
    { departureCityId: '', arriveCityId: '', departDate: '' }
  ]
})

const depAirportOptions = ref([])
const arrAirportOptions = ref([])

const sameCityValidator = (rule, value, callback) => {
  if (!value || !searchForm.arriveCityId) {
    callback()
    return
  }
  if (value === searchForm.arriveCityId) {
    callback(new Error('出发地与目的地不能相同'))
    return
  }
  callback()
}

const sameCityValidator2 = (rule, value, callback) => {
  if (!value || !searchForm.departureCityId) {
    callback()
    return
  }
  if (value === searchForm.departureCityId) {
    callback(new Error('出发地与目的地不能相同'))
    return
  }
  callback()
}

const airportIfAnyRule = (optionsRef, label) => ({
  validator: (rule, value, callback) => {
    if (!optionsRef.value.length) {
      callback()
      return
    }
    if (!value) {
      callback(new Error(label))
      return
    }
    callback()
  },
  trigger: 'change'
})

const searchRules = {
  departureCityId: [
    { required: true, message: '请选择出发城市', trigger: 'change' },
    { validator: sameCityValidator, trigger: 'change' }
  ],
  departureAirportId: [airportIfAnyRule(depAirportOptions, '请选择起飞机场')],
  arriveCityId: [
    { required: true, message: '请选择到达城市', trigger: 'change' },
    { validator: sameCityValidator2, trigger: 'change' }
  ],
  arriveAirportId: [airportIfAnyRule(arrAirportOptions, '请选择到达机场')],
  departDate: [{ required: true, message: '请选择出发日期', trigger: 'change' }],
  returnDate: [
    {
      validator: (rule, value, callback) => {
        if (searchForm.tripType !== 'ROUND') {
          callback()
          return
        }
        if (!value) {
          callback(new Error('请选择返程日期'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

const mainAdsLimited = computed(() => mainAds.value.slice(0, 5))

const noticeDup = computed(() => noticeRows.value)

const filteredStrategies = computed(() => {
  const list = allStrategies.value
  const t = strategyFilter.value
  if (!t) return list.slice(0, 4)
  if (t === 'AIRPORT') {
    const hit = list.filter(s => /机场|中转/.test(String(s.title || '')))
    return (hit.length ? hit : list).slice(0, 4)
  }
  const hit = list.filter(s => s.type === t)
  return (hit.length ? hit : list).slice(0, 4)
})

function disablePastDate(date) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return date.getTime() < today.getTime()
}

function disableBeforeDepart(date) {
  if (!searchForm.departDate) return disablePastDate(date)
  const d0 = new Date(`${searchForm.departDate}T00:00:00`)
  return date.getTime() < d0.getTime()
}

function onTripTypeChange() {
  if (searchForm.tripType === 'ROUND' && !searchForm.returnDate && searchForm.departDate) {
    searchForm.returnDate = searchForm.departDate
  }
  if (searchForm.tripType !== 'ROUND') {
    searchForm.returnDate = ''
  }
}

function addLeg() {
  if (searchForm.legs.length >= 3) return
  searchForm.legs.push({ departureCityId: '', arriveCityId: '', departDate: '' })
}

function removeLastLeg() {
  if (searchForm.legs.length <= 1) return
  searchForm.legs.pop()
}

function swapCities() {
  const dc = searchForm.departureCityId
  const ac = searchForm.arriveCityId
  const da = searchForm.departureAirportId
  const aa = searchForm.arriveAirportId
  searchForm.departureCityId = ac
  searchForm.arriveCityId = dc
  searchForm.departureAirportId = aa
  searchForm.arriveAirportId = da
  void loadHomeDepAirports()
  void loadHomeArrAirports()
}

async function loadHomeDepAirports() {
  const cid = parsePositiveIntId(searchForm.departureCityId)
  if (cid == null) {
    depAirportOptions.value = []
    return
  }
  try {
    const r = await airportApi.listByCity(cid)
    const list = Array.isArray(r.data) ? r.data : []
    depAirportOptions.value = list
    if (list.length === 1) {
      searchForm.departureAirportId = String(list[0].id)
    }
  } catch {
    depAirportOptions.value = []
  }
}

async function loadHomeArrAirports() {
  const cid = parsePositiveIntId(searchForm.arriveCityId)
  if (cid == null) {
    arrAirportOptions.value = []
    return
  }
  try {
    const r = await airportApi.listByCity(cid)
    const list = Array.isArray(r.data) ? r.data : []
    arrAirportOptions.value = list
    if (list.length === 1) {
      searchForm.arriveAirportId = String(list[0].id)
    }
  } catch {
    arrAirportOptions.value = []
  }
}

function onHomeDepCityChange() {
  searchForm.departureAirportId = ''
  void loadHomeDepAirports()
}

function onHomeArrCityChange() {
  searchForm.arriveAirportId = ''
  void loadHomeArrAirports()
}

function applyHotCity(name) {
  const hit = cities.value.find(c => c.cityName === name)
  if (!hit) {
    ElMessage.warning('城市列表中暂无该热门城市')
    return
  }
  if (!searchForm.departureCityId) {
    searchForm.departureCityId = String(hit.id)
    void loadHomeDepAirports()
  } else if (!searchForm.arriveCityId) {
    searchForm.arriveCityId = String(hit.id)
    void loadHomeArrAirports()
  } else {
    searchForm.departureCityId = String(hit.id)
    void loadHomeDepAirports()
  }
}

function normalizeImageUrl(url) {
  if (!url) return ''
  const raw = String(url).trim()
  if (!raw) return ''
  if (/^(https?:)?\/\//i.test(raw) || raw.startsWith('data:')) return raw
  // /jpg/... 由后端 classpath:static/jpg 提供；开发环境由 Vite 代理到 8080，避免外链 picsum 在国内网络不稳定
  if (raw.startsWith('/jpg/')) {
    return raw
  }
  return raw.startsWith('/') ? `${BACKEND_ORIGIN}${raw}` : `${BACKEND_ORIGIN}/${raw}`
}

function getAdKey(ad) {
  return `${ad?.id || 'no-id'}-${ad?.imageUrl || ''}`
}

function markAdImageBroken(ad) {
  brokenAdImages.value.add(getAdKey(ad))
}

function isAdImageBroken(ad) {
  return brokenAdImages.value.has(getAdKey(ad))
}

function getAdMainTitle(ad) {
  const raw = ad?.title || ''
  return String(raw).split('|')[0] || ''
}

function getAdSubTitle(ad) {
  const raw = ad?.title || ''
  const parts = String(raw).split('|')
  return parts.length > 1 ? parts[1] : ''
}

function getAdHref(ad) {
  const raw = ad?.linkUrl || ''
  const parts = String(raw).split('|')
  if (parts.length > 1) return parts[1]
  return parts[0] || ''
}

function bannerBook(ad) {
  const href = getAdHref(ad)
  if (href && href.startsWith('/')) {
    void routerPushSafe(router, href)
    return
  }
  void routerPushSafe(router, '/flights')
}

function getBrandName(ad) {
  const t = ad?.title || '合作品牌'
  return String(t).split('|')[0] || t
}

function getBrandDesc(ad) {
  const t = ad?.title || ''
  const parts = String(t).split('|')
  return parts.length > 1 ? parts[1] : '精选服务推荐'
}

function brandHref(ad) {
  const h = getAdHref(ad)
  return h || '#'
}

function openBrand(ad) {
  const h = getAdHref(ad)
  if (h && h.startsWith('/')) {
    void routerPushSafe(router, h)
    return
  }
  if (h && /^https?:\/\//i.test(h)) {
    window.open(h, '_blank', 'noopener,noreferrer')
    return
  }
  void routerPushSafe(router, '/flights')
}

function formatDt(v) {
  if (!v) return '-'
  const s = String(v)
  if (s.length >= 16) return s.slice(5, 16).replace('T', ' ')
  return s.slice(0, 10)
}

function isoTodayYmd() {
  const d = new Date()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${d.getFullYear()}-${m}-${day}`
}

/** 热门航线：用示例航班的航线，但出发日不得早于今天（避免严格按日搜索无结果）；不按舱位过滤以便列表必有数据时尽量展示 */
function pickHotRoute(route) {
  searchForm.tripType = 'ONEWAY'
  const depC = String(route.fromId || '')
  const arrC = String(route.toId || '')
  searchForm.departureCityId = depC
  searchForm.arriveCityId = arrC
  const today = isoTodayYmd()
  let depart = route.departTime ? String(route.departTime).slice(0, 10) : ''
  if (!depart || depart < today) {
    depart = today
  }
  searchForm.departDate = depart
  void routerPushSafe(router, {
    path: '/flights',
    query: {
      tripType: 'ONEWAY',
      departureCityId: depC || undefined,
      arriveCityId: arrC || undefined,
      departDate: depart,
      adults: '1',
      children: '0',
      infants: '0'
    }
  })
}

function shuffleHotRoutes() {
  const pool = [...allFlightsPool.value]
  for (let i = pool.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[pool[i], pool[j]] = [pool[j], pool[i]]
  }
  hotOffset.value = (hotOffset.value + 4) % Math.max(pool.length, 1)
  hotRoutes.value = decorateHotRoutes(pool.slice(0, 4))
}

function decorateHotRoutes(rows) {
  return rows.map(r => ({
    ...r,
    direct: true,
    deal: Number(r.price || 0) > 0 && Number(r.price || 0) < 600
  }))
}

function goStrategyDetail(id) {
  void routerPushSafe(router, `/strategies/${id}`)
}

async function goService(path) {
  if (!userStore.isLoggedIn) {
    await routerPushSafe(router, { path: '/login', query: { redirect: path } })
    return
  }
  if (path === '/checkin') {
    if (homeCheckinNavLock) {
      return
    }
    homeCheckinNavLock = true
    try {
      await navigateToCheckin(router, orderStore, allFlightsPool.value, { showEmptyHint: true })
    } finally {
      homeCheckinNavLock = false
    }
    return
  }
  await routerPushSafe(router, path)
}

function homeMapPriceColor(price, minPrice, maxPrice) {
  if (maxPrice <= minPrice) return HOME_MAP_COLORS[0]
  const ratio = (Number(price) - minPrice) / (maxPrice - minPrice)
  const idx = Math.min(HOME_MAP_COLORS.length - 1, Math.max(0, Math.floor(ratio * HOME_MAP_COLORS.length)))
  return HOME_MAP_COLORS[idx]
}

async function ensureHomeMapSdk() {
  if (window.BMapGL) return true
  if (!BAIDU_MAP_AK) {
    ElMessage.warning('未配置百度地图 AK，首页地图无法渲染')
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
    ElMessage.error('首页地图脚本加载失败，请刷新后重试')
    return false
  }
  return !!window.BMapGL
}

function clearHomeMapOverlays() {
  if (!homeMapInstance || !homeMapOverlays.length) return
  homeMapOverlays.forEach(ov => homeMapInstance.removeOverlay(ov))
  homeMapOverlays = []
}

function renderHomeMapMarkers() {
  if (!homeMapInstance) return
  clearHomeMapOverlays()
  if (!homeMapDestinationList.value.length) return

  const prices = homeMapDestinationList.value.map(i => Number(i.minPrice) || 0)
  const minPrice = Math.min(...prices)
  const maxPrice = Math.max(...prices)

  homeMapDestinationList.value.slice(0, 12).forEach((item) => {
    if (item.longitude == null || item.latitude == null) return
    const point = new window.BMapGL.Point(Number(item.longitude), Number(item.latitude))
    const color = homeMapPriceColor(item.minPrice, minPrice, maxPrice)
    const label = new window.BMapGL.Label(
      `<div class="home-mini-marker" style="background:${color}"><b>¥${item.minPrice}</b><span>${item.cityName}</span></div>`,
      { position: point, offset: new window.BMapGL.Size(-18, -18) }
    )
    label.setStyle({ border: 'none', background: 'transparent' })
    label.addEventListener('click', () => focusHomeMapCity(item))
    homeMapInstance.addOverlay(label)
    homeMapOverlays.push(label)
  })
}

async function initHomeLowMap() {
  const ok = await ensureHomeMapSdk()
  if (!ok) return
  await nextTick()
  const container = document.getElementById('homeLowPriceMapContainer')
  if (!container) return
  homeMapInstance = new window.BMapGL.Map('homeLowPriceMapContainer')
  homeMapInstance.centerAndZoom(new window.BMapGL.Point(104.195397, 35.86166), 4)
  homeMapInstance.enableScrollWheelZoom(true)
}

async function reloadHomeMapDestinations() {
  const depCity = parsePositiveIntId(homeMapDepartureCityId.value)
  if (depCity == null) return
  homeMapLoading.value = true
  try {
    const res = await lowPriceMapApi.destinations({
      departureCityId: depCity,
      minPrice: homeMapPriceRange.value[0],
      maxPrice: homeMapPriceRange.value[1]
    })
    homeMapDestinationList.value = Array.isArray(res.data) ? res.data : []
    homeMapActiveCity.value = homeMapDestinationList.value[0] || null
    renderHomeMapMarkers()
  } catch (e) {
    homeMapDestinationList.value = []
    homeMapActiveCity.value = null
    console.error('[Home] 特价地图目的地加载失败:', e)
  } finally {
    homeMapLoading.value = false
  }
}

function formatCheapestDepartDate(v) {
  if (v == null || v === '') return ''
  const s = String(v)
  return s.length >= 10 ? s.slice(0, 10) : s
}

async function goHomeMapFlights(item) {
  const depCid = parsePositiveIntId(homeMapDepartureCityId.value)
  const arrCid = parsePositiveIntId(item?.cityId)
  if (depCid == null || arrCid == null) return
  const today = isoTodayYmd()
  let departDate = formatCheapestDepartDate(item.cheapestDepartDate)
  if (!departDate || departDate < today) {
    departDate = today
  }
  let departureAirportId
  let arriveAirportId
  try {
    const [dr, ar] = await Promise.all([
      airportApi.listByCity(depCid),
      airportApi.listByCity(arrCid)
    ])
    const dl = Array.isArray(dr.data) ? dr.data : []
    const al = Array.isArray(ar.data) ? ar.data : []
    if (dl[0]) departureAirportId = dl[0].id
    if (al[0]) arriveAirportId = al[0].id
  } catch {
    /* 无机场数据时仍按城市跳转 */
  }
  void routerPushSafe(router, {
    path: '/flights',
    query: {
      departureCityId: String(depCid),
      arriveCityId: String(arrCid),
      ...(departureAirportId != null ? { departureAirportId: String(departureAirportId) } : {}),
      ...(arriveAirportId != null ? { arriveAirportId: String(arriveAirportId) } : {}),
      ...(departDate ? { departDate } : {})
    }
  })
}

function focusHomeMapCity(item) {
  homeMapActiveCity.value = item
  if (homeMapInstance && item.longitude != null && item.latitude != null) {
    homeMapInstance.panTo(new window.BMapGL.Point(Number(item.longitude), Number(item.latitude)))
    homeMapInstance.setZoom(5)
  }
}

async function loadHomeLowMapData() {
  try {
    const [cityRes, depRes] = await Promise.all([
      lowPriceMapApi.cities(),
      lowPriceMapApi.departureFromIp()
    ])
    homeMapCityOptions.value = Array.isArray(cityRes.data) ? cityRes.data : []
    const depId = parsePositiveIntId(depRes?.data?.cityId)
    const firstCityId = parsePositiveIntId(homeMapCityOptions.value[0]?.id)
    homeMapDepartureCityId.value = depId ?? firstCityId ?? null
    const priceDep = parsePositiveIntId(homeMapDepartureCityId.value)
    if (priceDep == null) return
    const priceRes = await lowPriceMapApi.destinations({ departureCityId: priceDep })
    const rows = Array.isArray(priceRes.data) ? priceRes.data : []
    const max = rows.length ? Math.max(...rows.map(i => Number(i.minPrice) || 0)) : 0
    homeMapSliderMin.value = 0
    const roundedUp = Math.ceil(max / 10) * 10
    homeMapSliderMax.value = Math.max(600, roundedUp)
    const hi = Math.min(600, homeMapSliderMax.value)
    homeMapPriceRange.value = [0, hi]
    await reloadHomeMapDestinations()
  } catch (e) {
    console.error('[Home] 特价地图初始化数据失败:', e)
  }
}

const homeMapDepartureCityName = computed(() => {
  return homeMapCityOptions.value.find(c => Number(c.id) === Number(homeMapDepartureCityId.value))?.cityName || '出发地'
})

function loadHistory() {
  try {
    const raw = localStorage.getItem(HISTORY_KEY)
    const arr = raw ? JSON.parse(raw) : []
    searchHistory.value = Array.isArray(arr) ? arr.slice(0, 5) : []
  } catch {
    searchHistory.value = []
  }
}

function saveHistory(payload) {
  const next = [payload, ...searchHistory.value.filter(h => JSON.stringify(h) !== JSON.stringify(payload))].slice(0, 5)
  searchHistory.value = next
  localStorage.setItem(HISTORY_KEY, JSON.stringify(next))
}

function historyLabel(h) {
  const from = cities.value.find(c => String(c.id) === String(h.departureCityId))?.cityName || '出发'
  const to = cities.value.find(c => String(c.id) === String(h.arriveCityId))?.cityName || '到达'
  const ap = h.departureAirportId || h.arriveAirportId ? '·机场' : ''
  return `${from}→${to} ${h.departDate || ''}${ap}`
}

async function applyHistory(idx) {
  if (idx === null || idx === undefined || idx === '') return
  const n = Number(idx)
  const h = searchHistory.value[Number.isFinite(n) ? n : idx]
  if (!h) return
  searchForm.tripType = h.tripType || 'ONEWAY'
  searchForm.departureCityId = h.departureCityId || ''
  searchForm.arriveCityId = h.arriveCityId || ''
  searchForm.departureAirportId = h.departureAirportId || ''
  searchForm.arriveAirportId = h.arriveAirportId || ''
  searchForm.departDate = h.departDate || ''
  searchForm.returnDate = h.returnDate || ''
  searchForm.cabinType = h.cabinType || 'ECONOMY'
  searchForm.adults = h.adults ?? 1
  searchForm.children = h.children ?? 0
  searchForm.infants = h.infants ?? 0
  if (Array.isArray(h.legs)) searchForm.legs = JSON.parse(JSON.stringify(h.legs))
  historyPick.value = null
  await nextTick()
  await loadHomeDepAirports()
  await loadHomeArrAirports()
}

function validateMultiLegs() {
  for (let i = 0; i < searchForm.legs.length; i++) {
    const leg = searchForm.legs[i]
    if (!leg.departureCityId) {
      ElMessage.warning(`第 ${i + 1} 段：请选择出发地`)
      return false
    }
    if (!leg.arriveCityId) {
      ElMessage.warning(`第 ${i + 1} 段：请选择目的地`)
      return false
    }
    if (leg.departureCityId === leg.arriveCityId) {
      ElMessage.warning(`第 ${i + 1} 段：出发地与目的地不能相同`)
      return false
    }
    if (!leg.departDate) {
      ElMessage.warning(`第 ${i + 1} 段：请选择出发日期`)
      return false
    }
  }
  return true
}

async function submitSearch() {
  if (!searchFormRef.value) return
  if (searchForm.infants > searchForm.adults) {
    ElMessage.warning('婴儿人数不可超过成人人数')
    return
  }
  if (searchForm.tripType === 'MULTI') {
    if (!validateMultiLegs()) return
  } else {
    try {
      await searchFormRef.value.validate()
    } catch {
      return
    }
  }

  searchLoading.value = true
  try {
    const payload = {
      tripType: searchForm.tripType,
      departureCityId: searchForm.departureCityId,
      departureAirportId: searchForm.departureAirportId,
      arriveCityId: searchForm.arriveCityId,
      arriveAirportId: searchForm.arriveAirportId,
      departDate: searchForm.departDate,
      returnDate: searchForm.returnDate,
      cabinType: searchForm.cabinType,
      adults: searchForm.adults,
      children: searchForm.children,
      infants: searchForm.infants,
      legs: searchForm.tripType === 'MULTI' ? JSON.parse(JSON.stringify(searchForm.legs)) : undefined
    }
    saveHistory(payload)

    if (searchForm.tripType === 'MULTI') {
      const first = searchForm.legs[0]
      await routerPushSafe(router, {
        path: '/flights',
        query: {
          tripType: 'MULTI',
          departureCityId: first.departureCityId || undefined,
          arriveCityId: first.arriveCityId || undefined,
          departDate: first.departDate || undefined,
          cabinType: searchForm.cabinType || undefined,
          adults: String(searchForm.adults),
          children: String(searchForm.children),
          infants: String(searchForm.infants)
        }
      })
      return
    }

    await routerPushSafe(router, {
      path: '/flights',
      query: {
        tripType: searchForm.tripType,
        departureCityId: searchForm.departureCityId || undefined,
        departureAirportId: searchForm.departureAirportId || undefined,
        arriveCityId: searchForm.arriveCityId || undefined,
        arriveAirportId: searchForm.arriveAirportId || undefined,
        departDate: searchForm.departDate || undefined,
        returnDate: searchForm.tripType === 'ROUND' ? searchForm.returnDate || undefined : undefined,
        cabinType: searchForm.cabinType || undefined,
        adults: String(searchForm.adults),
        children: String(searchForm.children),
        infants: String(searchForm.infants)
      }
    })
  } finally {
    searchLoading.value = false
  }
}

/** 与订单页、值机入口一致解析起飞时间，避免 `new Date('yyyy-MM-dd HH:mm')` 在各浏览器不一致 */
function parseDepartTimeMs(raw) {
  if (raw == null || raw === '') return NaN
  const text = String(raw).replace(' ', 'T')
  const ts = Date.parse(text)
  return Number.isNaN(ts) ? NaN : ts
}

async function maybeHighlightCheckin() {
  checkinHighlight.value = false
  if (!userStore.isLoggedIn || !allFlightsPool.value.length) return
  try {
    const res = await orderApi.list('PAID')
    const orders = Array.isArray(res.data) ? res.data : []
    const now = Date.now()
    const limit = 72 * 3600 * 1000
    for (const o of orders) {
      const f = allFlightsPool.value.find(x => String(x.id) === String(o.flightId))
      const raw =
        o.departTime ||
        o.departureTime ||
        o.flightDepartTime ||
        o.flightDepartureTime ||
        f?.departTime
      if (!raw) continue
      const t = parseDepartTimeMs(raw)
      if (!Number.isFinite(t)) continue
      // 已过计划起飞时间视为「已过期」，不再高亮提醒
      if (t <= now) continue
      if (t <= now + limit) {
        checkinHighlight.value = true
        return
      }
    }
  } catch {
    checkinHighlight.value = false
  }
}

function settledData(result, fallback, tag) {
  if (result?.status === 'fulfilled') return result.value?.data ?? fallback
  console.error(`[Home] ${tag} 加载失败:`, result?.reason)
  return fallback
}

async function loadBaseData() {
  const [cityRes, flightRes, mainAdRes, rightAdRes, strategyRes, noticeAdRes] = await Promise.allSettled([
    cityApi.list(),
    flightApi.search(undefined, undefined, undefined),
    adApi.getAds('MAIN'),
    adApi.getAds('RIGHT'),
    strategyApi.list(),
    adApi.getAds('NOTICE')
  ])
  const cityData = settledData(cityRes, [], '城市')
  const flightData = settledData(flightRes, [], '航班')
  const mainAdData = settledData(mainAdRes, [], '主广告')
  const rightAdData = settledData(rightAdRes, [], '侧栏广告')
  const strategyData = settledData(strategyRes, [], '攻略')
  const noticeAdData = settledData(noticeAdRes, [], '公告')

  cities.value = Array.isArray(cityData) ? cityData : []
  const allFlights = Array.isArray(flightData) ? flightData : []
  allFlightsPool.value = allFlights
  hotRoutes.value = decorateHotRoutes(allFlights.slice(0, 4))
  mainAds.value = (Array.isArray(mainAdData) ? mainAdData : []).map(item => ({
    ...item,
    imageUrl: normalizeImageUrl(item.imageUrl)
  }))
  rightAds.value = (Array.isArray(rightAdData) ? rightAdData : []).map(item => ({
    ...item,
    imageUrl: normalizeImageUrl(item.imageUrl)
  }))
  allStrategies.value = (Array.isArray(strategyData) ? strategyData : []).map((item) => ({
    ...item,
    coverImageUrl: normalizeImageUrl(item.coverImageUrl || item.cover_image_url || '')
  }))

  const noticeAds = Array.isArray(noticeAdData) ? noticeAdData : []
  if (noticeAds.length) {
    noticeRows.value = noticeAds
      .map(item => ({
        id: item.id,
        title: item.title || '公告',
        createTime: formatNoticeTime(item.createTime || item.create_time),
        linkUrl: item.linkUrl || ''
      }))
      .filter(x => x.title)
  } else {
    noticeRows.value = NOTICE_FALLBACK_ROWS.map((r) => ({ ...r, linkUrl: '' }))
  }
}

function formatNoticeTime(v) {
  if (!v) return ''
  const s = String(v)
  return s.length >= 10 ? s.slice(0, 10) : s
}

/** 与详情页、主广告跳转一致：支持 `链接` 或 `展示|链接` */
function resolveNoticeLink(raw) {
  const parts = String(raw ?? '').split('|')
  return (parts.length > 1 ? parts[1] : parts[0] || '').trim()
}

function noticeIsExternal(item) {
  const h = resolveNoticeLink(item?.linkUrl)
  return !!item?.id && !!h && /^https?:\/\//i.test(h)
}

function noticeIsInternalJump(item) {
  const h = resolveNoticeLink(item?.linkUrl)
  return !!item?.id && !!h && !/^https?:\/\//i.test(h)
}

function noticeInternalTo(item) {
  const h = resolveNoticeLink(item?.linkUrl)
  if (!h) return '/notices'
  return h.startsWith('/') ? h : `/${h}`
}

onMounted(async () => {
  loadHistory()
  await Promise.all([loadBaseData(), loadHomeLowMapData()])
  await initHomeLowMap()
  renderHomeMapMarkers()
  await maybeHighlightCheckin()
})
</script>

<style scoped>
.home-page {
  max-width: 1200px;
}

.page-card {
  background: #fff;
  border-radius: 10px;
  padding: 18px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.05);
}

/* --- Banner 16:4 --- */
.banner-wrap {
  margin-bottom: 16px;
  border-radius: 12px;
  overflow: hidden;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.08);
}
.hero-carousel {
  width: 100%;
}
.hero-carousel :deep(.el-carousel__container) {
  height: 300px;
}
.hero-carousel :deep(.el-carousel__arrow) {
  transition: opacity 0.2s ease;
}
.hero-carousel :deep(.el-carousel__indicator--active button) {
  background-color: #e31837;
  opacity: 1;
}
.hero-carousel :deep(.el-carousel__indicator button) {
  background-color: transparent;
  border: 1px solid #fff;
  opacity: 0.9;
}
.banner-slide {
  position: relative;
  height: 100%;
  min-height: 200px;
}
.banner-bg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  filter: brightness(0.72);
}
.banner-bg-fallback {
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(120deg, #fecaca 0%, #fee2e2 100%);
  color: #7f1d1d;
  font-weight: 800;
  font-size: 18px;
  padding: 0 16px;
  text-align: center;
}
.banner-overlay {
  position: relative;
  z-index: 1;
  height: 100%;
  padding: 28px 32px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: flex-start;
  max-width: 52%;
  color: #fff;
}
.banner-title {
  margin: 0;
  font-size: 28px;
  font-weight: 900;
  line-height: 1.25;
  text-shadow: 0 2px 12px rgba(0, 0, 0, 0.35);
}
.banner-sub {
  margin: 10px 0 0;
  font-size: 14px;
  line-height: 1.6;
  opacity: 0.95;
  text-shadow: 0 2px 10px rgba(0, 0, 0, 0.35);
}
.banner-actions {
  margin-top: 16px;
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
.btn-primary {
  min-width: 120px;
  font-weight: 700;
  transition: filter 0.2s ease, transform 0.2s ease;
}
.btn-primary:hover {
  filter: brightness(0.92);
}
.btn-secondary {
  min-width: 120px;
  font-weight: 700;
  color: #e31837 !important;
  background: #fff !important;
  border: 1px solid #fff !important;
  transition: background 0.2s ease, color 0.2s ease, border-color 0.2s ease;
}
.btn-secondary:hover {
  background: #fff5f5 !important;
  border-color: #fecdd3 !important;
}

.hero-compact-title {
  font-size: 22px;
  font-weight: 900;
  color: #111827;
}
.hero-compact-sub {
  margin: 8px 0 0;
  color: #6b7280;
  line-height: 1.7;
}

/* --- 公告条 --- */
.notice-board {
  display: grid;
  grid-template-columns: 88px 1fr auto;
  align-items: center;
  gap: 12px;
  height: 40px;
  padding: 0 12px;
  margin-bottom: 16px;
  border-radius: 8px;
  background: #f3f4f6;
  border: 1px solid #e5e7eb;
}
.notice-tag {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 26px;
  padding: 0 10px;
  border-radius: 4px;
  background: #e31837;
  color: #fff;
  font-size: 12px;
  font-weight: 800;
}
.notice-marquee-outer {
  overflow: hidden;
  height: 28px;
}
.notice-marquee {
  display: flex;
  width: max-content;
  animation: marquee-move 28s linear infinite;
}
.notice-marquee.paused {
  animation-play-state: paused;
}
.notice-track {
  display: flex;
  align-items: center;
  gap: 48px;
  padding-right: 48px;
}
.notice-marquee-item {
  display: inline-flex;
  align-items: baseline;
  gap: 10px;
  white-space: nowrap;
  text-decoration: none;
  color: #374151;
  font-size: 13px;
  transition: color 0.2s ease;
}
.notice-marquee-item:hover .n-title {
  color: #e31837;
  text-decoration: underline;
}
.notice-marquee-item.is-static {
  cursor: default;
}
.n-time {
  color: #9ca3af;
  font-size: 12px;
}
.notice-more {
  font-size: 12px;
  font-weight: 700;
  color: #e31837;
  text-decoration: none;
  white-space: nowrap;
}
.notice-more:hover {
  text-decoration: underline;
}
@keyframes marquee-move {
  0% {
    transform: translateX(0);
  }
  100% {
    transform: translateX(-50%);
  }
}

.booking-card {
  margin-bottom: 16px;
}
.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}
.page-title {
  font-size: 20px;
  font-weight: 800;
  color: #1f2937;
}
.booking-form :deep(.el-input__wrapper),
.booking-form :deep(.el-select__wrapper) {
  transition: box-shadow 0.2s ease, border-color 0.2s ease;
}
.booking-form :deep(.el-input__wrapper:hover),
.booking-form :deep(.el-select__wrapper:hover),
.booking-form :deep(.el-input__wrapper.is-focus),
.booking-form :deep(.el-select__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #e31837 inset;
}
.field-full {
  width: 100%;
}
.hot-city-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.hot-city-label {
  font-size: 13px;
  color: #6b7280;
}
.hot-city-btn {
  margin-right: 4px;
}
.swap-btn {
  margin-left: auto;
}
.multi-leg {
  margin-bottom: 12px;
  padding-bottom: 8px;
  border-bottom: 1px dashed #e5e7eb;
}
.multi-leg-title {
  font-weight: 700;
  color: #374151;
  margin-bottom: 8px;
}
.pax-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 18px;
  align-items: center;
}
.pax-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #374151;
}
.search-submit {
  min-width: 160px;
  font-weight: 800;
}

.content-grid {
  display: grid;
  grid-template-columns: 2fr 1fr;
  gap: 16px;
}

.home-low-map-card {
  margin-bottom: 16px;
}
.home-low-map-toolbar {
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: 12px;
  align-items: center;
  margin-bottom: 10px;
}
.home-low-map-departure {
  width: 100%;
}
.home-low-map-range span {
  display: inline-block;
  font-size: 12px;
  color: #6b7280;
  margin-bottom: 2px;
}
.home-low-map-body {
  display: grid;
  grid-template-columns: 280px 1fr;
  gap: 12px;
}
.home-low-map-active-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
  padding: 8px 10px;
  border: 1px solid #e6f4ff;
  border-radius: 8px;
  background: #f8fbff;
}
.home-low-map-active-bar .title {
  font-weight: 700;
  color: #1f2937;
}
.home-low-map-active-bar .desc {
  color: #6b7280;
  font-size: 12px;
}
.home-low-map-list {
  border: 1px solid #eef2f7;
  border-radius: 10px;
  padding: 8px;
  max-height: 260px;
  overflow: auto;
}
.home-low-map-item {
  padding: 8px;
  border-bottom: 1px dashed #e5e7eb;
  cursor: pointer;
}
.home-low-map-item.active {
  background: #f5f9ff;
}
.home-low-map-item .city {
  font-weight: 700;
  color: #1f2937;
}
.home-low-map-item .meta {
  margin-top: 3px;
  font-size: 12px;
  color: #9ca3af;
}
.home-low-map-item .price {
  margin-top: 4px;
  font-size: 16px;
  font-weight: 800;
  color: #1677ff;
}
.home-low-map-canvas-wrap {
  border: 1px solid #eef2f7;
  border-radius: 10px;
  overflow: hidden;
}
.home-low-map-canvas {
  height: 260px;
  width: 100%;
}
:deep(.home-mini-marker) {
  border-radius: 8px;
  color: #fff;
  padding: 4px 6px;
  line-height: 1.1;
  box-shadow: 0 4px 10px rgba(0, 0, 0, 0.18);
}
:deep(.home-mini-marker b) {
  display: block;
  font-size: 12px;
}
:deep(.home-mini-marker span) {
  font-size: 10px;
}

.section-card {
  margin-bottom: 16px;
}
.section-title {
  font-size: 17px;
  font-weight: 800;
}

.hot-route-card {
  border: 1px solid #f0f0f0;
  border-radius: 10px;
  padding: 12px;
  margin-bottom: 10px;
  cursor: pointer;
  transition: box-shadow 0.2s ease, transform 0.2s ease, border-color 0.2s ease;
}
.hot-route-card:hover {
  border-color: #e31837;
  box-shadow: 0 8px 20px rgba(227, 24, 55, 0.12);
  transform: translateY(-2px);
}
.hot-route-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.hot-name {
  font-weight: 800;
  color: #111827;
}
.hot-meta {
  margin-top: 6px;
  font-size: 13px;
  color: #4b5563;
}
.hot-meta.muted {
  color: #9ca3af;
}
.hot-price {
  margin-top: 10px;
  font-size: 18px;
  font-weight: 900;
  color: #e31837;
}
.yen-tip {
  font-size: 12px;
  font-weight: 600;
  color: #9ca3af;
}

.strategy-filter {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}
.strategy-card {
  border: 1px solid #f0f0f0;
  border-radius: 10px;
  overflow: hidden;
  margin-bottom: 12px;
  cursor: pointer;
  background: #fff;
  transition: box-shadow 0.3s ease, transform 0.3s ease;
}
.strategy-card:hover {
  box-shadow: 0 10px 24px rgba(0, 0, 0, 0.08);
  transform: translateY(-2px);
}
.strategy-cover {
  aspect-ratio: 4 / 3;
  background: #f3f4f6;
  overflow: hidden;
}
.strategy-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.3s ease;
}
.strategy-card:hover .strategy-cover img {
  transform: scale(1.04);
}
.strategy-cover-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 40px;
  font-weight: 900;
  color: #9ca3af;
}
.strategy-body {
  padding: 10px 12px 12px;
}
.strategy-title {
  margin: 0 0 8px;
  font-size: 15px;
  font-weight: 800;
  color: #111827;
  line-height: 1.35;
}
.line-clamp-2 {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.line-clamp-1 {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.strategy-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: #6b7280;
}
.meta-num {
  margin-left: auto;
}

.service-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
}
.service-item {
  border: 1px solid #f0f0f0;
  border-radius: 10px;
  padding: 14px 10px;
  text-align: center;
  cursor: pointer;
  color: #374151;
  font-weight: 700;
  transition: background 0.2s ease, border-color 0.2s ease, transform 0.2s ease;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}
.service-item:hover {
  color: #e31837;
  border-color: #e31837;
  background: #fff7f7;
}
.service-item.highlight {
  border-color: #e31837;
  box-shadow: 0 0 0 1px rgba(227, 24, 55, 0.25);
  background: #fff1f2;
}
.svc-icon {
  color: #e31837;
}
.svc-label {
  font-size: 13px;
}

.brand-scroller {
  display: flex;
  gap: 12px;
  overflow-x: auto;
  padding-bottom: 4px;
  scroll-snap-type: x mandatory;
}
.brand-card {
  flex: 0 0 200px;
  scroll-snap-align: start;
  border: 1px solid #f0f0f0;
  border-radius: 10px;
  padding: 12px;
  text-decoration: none;
  color: inherit;
  background: #fff;
  transition: box-shadow 0.2s ease;
}
.brand-card:hover {
  box-shadow: 0 8px 18px rgba(0, 0, 0, 0.08);
  cursor: pointer;
}
.brand-logo-wrap {
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 8px;
}
.brand-logo {
  max-width: 100%;
  max-height: 72px;
  object-fit: contain;
}
.brand-logo-fallback {
  width: 72px;
  height: 72px;
  border-radius: 12px;
  background: #fef2f2;
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 900;
  color: #e31837;
}
.brand-name {
  font-weight: 800;
  font-size: 14px;
  text-align: center;
}
.brand-desc {
  margin-top: 4px;
  font-size: 12px;
  color: #6b7280;
  text-align: center;
}
.brand-tag {
  margin-top: 8px;
  display: flex;
  justify-content: center;
}

@media (max-width: 1100px) {
  .content-grid {
    grid-template-columns: 1fr;
  }
  .banner-overlay {
    max-width: 100%;
  }
  .home-low-map-body {
    grid-template-columns: 1fr;
  }
  .home-low-map-active-bar {
    flex-wrap: wrap;
  }
}
@media (max-width: 768px) {
  .notice-board {
    grid-template-columns: 72px 1fr;
    grid-template-rows: auto auto;
    height: auto;
    padding: 8px 10px;
  }
  .notice-more {
    grid-column: 1 / -1;
  }
  .service-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .home-low-map-toolbar {
    grid-template-columns: 1fr;
  }
}
</style>
