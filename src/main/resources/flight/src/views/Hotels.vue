<template>
  <div class="hotels-page">
    <div class="hotels-layout">
      <!-- 主内容 -->
      <div class="hotels-main">
        <!-- 预订表单模块 -->
        <el-card class="booking-card">
          <div class="booking-title">
            <el-icon><OfficeBuilding /></el-icon>
            订酒店
          </div>

          <el-form
            ref="formRef"
            :model="form"
            :rules="rules"
            label-position="left"
            inline
            class="booking-form"
          >
            <el-form-item label="目的地/酒店" prop="cityName">
              <el-input
                v-model="form.cityName"
                placeholder="请输入城市或酒店名称"
                style="width: 220px"
              />
            </el-form-item>

            <el-form-item label="入住日期" prop="checkInDate">
              <el-date-picker
                v-model="form.checkInDate"
                type="date"
                format="YYYY-MM-DD"
                value-format="YYYY-MM-DD"
                placeholder="选择入住日期"
                style="width: 180px"
              />
            </el-form-item>

            <el-form-item label="退房日期" prop="checkOutDate">
              <el-date-picker
                v-model="form.checkOutDate"
                type="date"
                format="YYYY-MM-DD"
                value-format="YYYY-MM-DD"
                placeholder="选择退房日期"
                style="width: 180px"
              />
            </el-form-item>

            <el-form-item label="房间数">
              <el-select v-model="form.roomCount" style="width: 110px">
                <el-option v-for="n in 5" :key="n" :value="n" :label="`${n}间`" />
              </el-select>
            </el-form-item>

            <el-form-item label="住客数">
              <el-select v-model="form.guestCount" style="width: 110px">
                <el-option v-for="n in 6" :key="n" :value="n" :label="`${n}人`" />
              </el-select>
            </el-form-item>

            <el-form-item label="星级">
              <el-select v-model="form.starLevel" clearable style="width: 120px">
                <el-option v-for="n in 5" :key="n" :value="n" :label="`${n}星及以上`" />
              </el-select>
            </el-form-item>

            <el-form-item label="关键词">
              <el-input
                v-model="form.keyword"
                placeholder="例如：海景/地铁/早餐"
                style="width: 220px"
              />
            </el-form-item>

            <el-form-item>
              <el-button type="primary" :loading="loading" @click="handleSearch" style="width: 150px">
                搜索
              </el-button>
              <el-button @click="handleReset" style="width: 120px; margin-left: 12px">
                重置
              </el-button>
            </el-form-item>
          </el-form>
        </el-card>

        <!-- 主广告轮播（视觉骨架） -->
        <div class="ad-row">
          <el-carousel
            height="120px"
            :interval="3000"
            :autoplay="mainAdsAutoplay"
            arrow="always"
            class="main-ad-carousel"
            indicator-position="outside"
            @mouseenter="mainAdsAutoplay = false"
            @mouseleave="mainAdsAutoplay = true"
          >
            <el-carousel-item v-for="ad in mainAds" :key="ad.id || ad.title">
              <div class="main-ad-slide" @click="goAd(getAdHref(ad))">
                <img v-if="ad.imageUrl" :src="ad.imageUrl" class="ad-carousel-img" alt="" />
                <div class="ad-overlay">
                  <div class="main-ad-title">{{ getAdMainTitle(ad) }}</div>
                  <div class="main-ad-sub">{{ getAdSubTitle(ad) }}</div>
                  <el-button
                    type="primary"
                    size="small"
                    @click.stop="goAd(getAdHref(ad))"
                    class="main-ad-btn"
                  >
                    {{ getAdBtnText(ad) }}
                  </el-button>
                </div>
              </div>
            </el-carousel-item>
          </el-carousel>
        </div>

        <!-- 辅助功能入口（视觉骨架） -->
        <div class="helper-row">
          <div class="helper-card" @click="goToPlaceholder('/assistant')">
            <el-icon><Reading /></el-icon>
            <div class="helper-text">一站式打造完美旅程</div>
          </div>
          <div class="helper-card" @click="goToPlaceholder('/map')">
            <el-icon><Location /></el-icon>
            <div class="helper-text">探索·好去处</div>
          </div>
        </div>

        <!-- 酒店推荐模块 -->
        <div class="recommend-section">
          <div class="recommend-header">
            <div class="recommend-title">酒店推荐</div>
            <div class="city-tabs">
              <el-tag
                v-for="t in cityQuickTags"
                :key="t"
                :type="t === form.cityName ? 'primary' : ''"
                class="city-tag"
                @click="handleCityTagClick(t)"
              >
                {{ t }}
              </el-tag>
            </div>
          </div>

          <div class="hotel-cards-scroll">
            <div
              v-for="item in hotelList"
              :key="item.id"
              class="hotel-card"
              @click="goDetail(item.id)"
            >
              <div class="hotel-image">
                <img
                  v-if="item.mainImageUrl || item.imageUrl"
                  :src="item.mainImageUrl || item.imageUrl"
                  class="hotel-img"
                  alt=""
                />
                <div v-else class="hotel-image-text">{{ (item.hotelName || '').slice(0, 1) }}</div>
              </div>

              <div class="hotel-info">
                <div class="hotel-name">{{ item.hotelName }}</div>
                <div class="hotel-meta">
                  <span class="hotel-rating">{{ item.score || 4.7 }} 超棒</span>
                  <span class="hotel-reviews">· {{ item.commentCount || 0 }}条点评</span>
                </div>
                <div class="hotel-price-row">
                  <div class="price-left">
                    <span class="original-price" v-if="item.originalPrice && item.originalPrice > item.price">
                      ¥{{ item.originalPrice }}
                    </span>
                    <span class="hotel-price">¥{{ item.price }}</span>
                  </div>
                  <el-button type="primary" size="small" class="hotel-book-btn" @click.stop="goDetail(item.id)">
                    预订
                  </el-button>
                </div>
              </div>
            </div>
          </div>

          <div v-if="!loading && hotelList.length === 0" class="empty-tip">
            未找到符合条件的酒店，请修改查询条件
          </div>
        </div>
      </div>

      <!-- 右侧推荐区（可选） -->
      <div class="hotels-right">
        <!-- 右侧大图轮播（视觉骨架） -->
        <el-card class="right-card right-main-ad">
          <el-carousel
            height="200px"
            :interval="4000"
            :autoplay="rightAdsAutoplay"
            arrow="always"
            indicator-position="top"
            @mouseenter="rightAdsAutoplay = false"
            @mouseleave="rightAdsAutoplay = true"
          >
            <el-carousel-item v-for="ad in rightAds" :key="ad.id || ad.title">
              <div class="right-main-slide" @click="goAd(getAdHref(ad))">
                <img v-if="ad.imageUrl" :src="ad.imageUrl" class="ad-carousel-img" alt="" />
                <div class="ad-overlay right-ad-overlay">
                  <div class="right-main-title">{{ getAdMainTitle(ad) }}</div>
                  <div class="right-main-sub">{{ getAdSubTitle(ad) }}</div>
                </div>
              </div>
            </el-carousel-item>
          </el-carousel>
        </el-card>

        <!-- 右侧垂直卡片 -->
        <el-card class="right-card" style="margin-top: 16px">
          <template #header>
            <div class="right-header">热门攻略</div>
          </template>
          <div class="right-list">
            <div class="right-item" v-for="i in 5" :key="i">
              <div class="right-item-title">{{ i === 1 ? '热门城市攻略' : `攻略精选 #${i}` }}</div>
              <div class="right-item-sub">实用玩法 · 路线推荐</div>
            </div>
          </div>
        </el-card>

        <el-card class="right-card" style="margin-top: 16px">
          <template #header>
            <div class="right-header">商旅服务</div>
          </template>
          <div class="right-ops">
            <el-button type="primary" plain style="width: 100%; margin-bottom: 10px">企业商旅</el-button>
            <el-button type="success" plain style="width: 100%">礼品卡</el-button>
          </div>
        </el-card>
      </div>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { hotelApi, adApi, cityApi } from '@/api'
import { useRouter } from 'vue-router'
import { routerPushSafe } from '@/utils/safeRouter'

const router = useRouter()

const formRef = ref(null)
const loading = ref(false)

const form = reactive({
  cityName: '上海',
  checkInDate: '2026-03-25',
  checkOutDate: '2026-03-26',
  roomCount: 1,
  guestCount: 1,
  starLevel: '',
  keyword: ''
})

const rules = {
  cityName: [{ required: true, message: '请输入目的地或酒店名称', trigger: 'blur' }],
  checkInDate: [{ required: true, message: '请选择入住日期', trigger: 'change' }],
  checkOutDate: [{ required: true, message: '请选择退房日期', trigger: 'change' }]
}

// 城市快捷标签（从后端加载）
const cityQuickTags = ref([])

const hotelList = ref([])

// 广告数据（从 t_ad 读取）
const mainAds = ref([])
const rightAds = ref([])
const mainAdsAutoplay = ref(true)
const rightAdsAutoplay = ref(true)

async function handleSearch() {
  if (!formRef.value) return
  try {
    await formRef.value.validate()
  } catch {
    ElMessage.warning('请填写完整的酒店查询条件')
    return
  }

  loading.value = true
  try {
    const params = {
      hotelName: form.keyword ? form.keyword : undefined,
      city: form.cityName || undefined,
      starLevel: form.starLevel === '' ? undefined : form.starLevel
    }
    const res = await hotelApi.search(params)
    hotelList.value = Array.isArray(res.data) ? res.data : (res.data?.data || [])
    if (hotelList.value.length === 0) {
      ElMessage.info('未找到符合条件的酒店')
    }
  } catch (e) {
    ElMessage.error(e?.message || '酒店查询失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function handleReset() {
  hotelList.value = []
  form.cityName = '上海'
  form.checkInDate = '2026-03-25'
  form.checkOutDate = '2026-03-26'
  form.roomCount = 1
  form.guestCount = 1
  form.starLevel = ''
  form.keyword = ''
}

function handleCityTagClick(tag) {
  if (tag === form.cityName) return
  if (tag === '更多') {
    ElMessage.info('更多城市请在输入框中搜索')
    return
  }
  form.cityName = tag
  // 城市切换后刷新推荐列表
  handleSearch()
}

function goDetail(hotelId) {
  // 当前项目暂未做酒店详情页：先用消息保证交互可见
  ElMessage.success(`酒店详情暂未实现（hotelId=${hotelId}）`)
}

function goAd(href) {
  if (!href) return
  if (typeof href === 'string' && href.startsWith('/')) {
    void routerPushSafe(router, href)
    return
  }
  try {
    window.open(href, '_blank')
  } catch (e) {
    ElMessage.info(`广告跳转未实现：${href}`)
  }
}

function goToPlaceholder(path) {
  ElMessage.info(`页面未实现：${path}`)
}

// 解析规则（复用 t_ad 字段，不改表结构）
// title: '主标题|副标题'
// link_url: '按钮文案|跳转路由或URL'
function getAdMainTitle(ad) {
  const raw = ad?.title || ''
  return String(raw).split('|')[0] || ''
}

function getAdSubTitle(ad) {
  const raw = ad?.title || ''
  const parts = String(raw).split('|')
  return parts.length > 1 ? parts[1] : ''
}

function getAdBtnText(ad) {
  const raw = ad?.linkUrl || ''
  const parts = String(raw).split('|')
  return parts.length > 0 ? (parts[0] || '') : ''
}

function getAdHref(ad) {
  const raw = ad?.linkUrl || ''
  const parts = String(raw).split('|')
  // link_url: '按钮文案|/hotels'
  if (parts.length > 1) return parts[1]
  // 兼容旧数据：link_url 本身可能就是可跳转路径
  return parts[0] || ''
}

async function loadCities() {
  try {
    const res = await cityApi.list()
    const data = Array.isArray(res.data) ? res.data : (res.data?.data || [])
    // 取前 5 个做标签，剩下用“更多”占位（保持截图风格）
    const base = data.slice(0, 5).map(x => x.cityName).filter(Boolean)
    cityQuickTags.value = base.length ? base : ['上海', '北京', '广州', '三亚', '杭州', '成都']
    if (!form.cityName && cityQuickTags.value.length) {
      form.cityName = cityQuickTags.value[0]
    }
  } catch (e) {
    // 兜底：不影响页面视觉
    cityQuickTags.value = ['上海', '北京', '广州', '三亚', '杭州', '成都']
  }
}

async function loadAds() {
  try {
    const [mainRes, rightRes] = await Promise.all([
      adApi.getAds('MAIN'),
      adApi.getAds('RIGHT')
    ])
    const mainData = Array.isArray(mainRes.data) ? mainRes.data : (mainRes.data?.data || [])
    const rightData = Array.isArray(rightRes.data) ? rightRes.data : (rightRes.data?.data || [])
    mainAds.value = mainData
    rightAds.value = rightData
  } catch (e) {
    // 失败则不影响其他模块展示
    mainAds.value = []
    rightAds.value = []
  }
}

async function initPage() {
  await Promise.all([loadCities(), loadAds()])
  // 初始化后执行一次搜索（保证推荐卡片可见）
  handleSearch()
}

// 原 onMounted => initPage
onMounted(() => {
  initPage()
})
</script>

<style scoped>
.hotels-page {
  padding: 8px 0;
  background: #f5f7fa;
}

.hotels-layout {
  display: flex;
  gap: 20px;
}

.hotels-main {
  flex: 1;
  min-width: 0;
}

.hotels-right {
  width: 320px;
}

.booking-card {
  border-radius: 12px;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.06);
  background: #e8f3ff;
}

.booking-title {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 700;
  font-size: 18px;
  color: #303133;
  margin-bottom: 16px;
}

.booking-form {
  width: 100%;
}

.ad-row {
  margin: 16px 0;
}

.main-ad-carousel :deep(.el-carousel__container) {
  border-radius: 8px;
  overflow: hidden;
}

.main-ad-slide {
  height: 120px;
  position: relative;
  overflow: hidden;
  background: linear-gradient(135deg, rgba(22, 119, 255, 0.8) 0%, rgba(64, 158, 255, 0.65) 60%, rgba(33, 195, 166, 0.6) 120%);
  cursor: pointer;
}

.ad-carousel-img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
  transform: scale(1.02);
  filter: brightness(0.88);
}

.ad-overlay {
  position: relative;
  z-index: 1;
  height: 100%;
  padding: 0 20px;
  display: flex;
  align-items: center;
  gap: 20px;
  color: #fff;
}

.main-ad-title {
  font-size: 18px;
  font-weight: 800;
}

.main-ad-sub {
  opacity: 0.95;
  font-size: 13px;
  flex: 1;
}

.main-ad-btn {
  white-space: nowrap;
}

.helper-row {
  display: flex;
  gap: 16px;
  margin: 12px 0 10px;
}

.helper-card {
  flex: 1;
  background: #fff;
  border-radius: 8px;
  padding: 16px;
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  transition: background 0.2s ease, transform 0.2s ease;
}

.helper-card:hover {
  background: #f5fbff;
  transform: translateY(-2px);
}

.helper-text {
  font-weight: 700;
  color: #303133;
}

.recommend-section {
  margin-top: 12px;
}

.recommend-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 10px 0 14px;
}

.recommend-title {
  font-size: 18px;
  font-weight: 800;
  color: #303133;
}

.city-tabs {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.hotel-cards-scroll {
  display: flex;
  gap: 16px;
  overflow-x: auto;
  padding-bottom: 8px;
}

.hotel-card {
  width: 300px;
  min-width: 300px;
  border-radius: 8px;
  background: #fff;
  box-shadow: 0 4px 14px rgba(0, 0, 0, 0.06);
  cursor: pointer;
  overflow: hidden;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.hotel-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 8px 18px rgba(0, 0, 0, 0.12);
}

.hotel-image {
  height: 130px;
  background: linear-gradient(135deg, rgba(22, 119, 255, 0.35) 0%, rgba(64, 158, 255, 0.15) 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
}

.hotel-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.hotel-image-text {
  width: 54px;
  height: 54px;
  border-radius: 16px;
  background: rgba(22, 119, 255, 0.25);
  border: 1px solid rgba(22, 119, 255, 0.35);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  font-weight: 800;
  color: #0b5ed7;
}

.hotel-info {
  padding: 12px 14px 14px;
}

.hotel-name {
  font-weight: 800;
  font-size: 15px;
  color: #303133;
  margin-bottom: 8px;
  line-height: 1.2;
}

.hotel-meta {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.hotel-rating {
  color: #1677ff;
  font-weight: 700;
  font-size: 13px;
}

.hotel-reviews {
  color: #909399;
  font-size: 12px;
}

.hotel-price-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 12px;
}

.price-left {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.original-price {
  color: #909399;
  text-decoration: line-through;
  font-size: 12px;
  font-weight: 700;
}

.hotel-price {
  color: #f53f3f;
  font-weight: 800;
  font-size: 16px;
}

.hotel-book-btn {
  padding: 0 14px;
}

.empty-tip {
  margin-top: 14px;
  color: #909399;
  text-align: center;
  padding: 10px 0;
}

.right-card :deep(.el-card__header) {
  font-weight: 800;
}

.right-header {
  font-size: 14px;
  color: #303133;
  font-weight: 800;
}

.right-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.right-item-title {
  font-weight: 700;
  color: #303133;
  font-size: 13px;
}

.right-item-sub {
  color: #909399;
  font-size: 12px;
  margin-top: 4px;
}

.right-ops {
  padding: 6px 0;
}

.right-main-ad :deep(.el-card__body) {
  padding: 0;
}

.right-main-slide {
  height: 200px;
  position: relative;
  overflow: hidden;
  cursor: pointer;
  background: linear-gradient(135deg, #0f172a 0%, #1d4ed8 70%, #16a34a 120%);
}

.right-ad-overlay {
  position: absolute;
  inset: 0;
  z-index: 1;
  padding: 16px;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  color: #fff;
}

.right-main-title {
  font-size: 16px;
  font-weight: 900;
  margin-bottom: 6px;
}

.right-main-sub {
  font-size: 12px;
  opacity: 0.95;
}
</style>

