<template>
  <header class="top-nav" :class="{ scrolled: navScrolled }" @mouseleave="activeMenu = ''">
    <div class="nav-inner">
      <div class="brand" @click="go('/home')">
        <span class="brand-mark">CA</span>
        <span class="brand-text">机票预订系统</span>
      </div>

      <nav class="main-menu">
        <div
          v-for="item in menus"
          :key="item.key"
          class="menu-item"
          :class="{ active: isMenuActive(item), opened: activeMenu === item.key }"
          @mouseover="activeMenu = item.key"
        >
          <span class="menu-label" @click="go(item.path)">{{ item.label }}</span>
          <div v-if="item.groups?.length" class="dropdown">
            <div v-for="group in item.groups" :key="group.title" class="dropdown-group">
              <div class="group-title">{{ group.title }}</div>
              <div
                v-for="entry in group.items"
                :key="entry.path"
                class="group-item"
                @click="go(entry.path)"
              >
                {{ entry.label }}
              </div>
            </div>
          </div>
        </div>
      </nav>

      <div class="right-entry">
        <el-tooltip content="全站搜索" placement="bottom">
          <el-button
            circle
            plain
            class="search-btn"
            aria-label="打开全站搜索"
            @click="openSearch"
          >
            <el-icon><Search /></el-icon>
          </el-button>
        </el-tooltip>
        <el-badge v-if="userStore.isLoggedIn" :value="unreadCount" :hidden="!unreadCount" class="msg-badge">
          <el-button circle plain class="search-btn" aria-label="消息中心" @click="go('/user/messages')">
            <el-icon><Bell /></el-icon>
          </el-button>
        </el-badge>
        <template v-if="userStore.isLoggedIn">
          <el-dropdown trigger="hover" @command="handleUserCommand">
            <span class="user-entry">
              <el-avatar :size="28" :src="displayAvatar" class="user-avatar">
                {{ userInitial }}
              </el-avatar>
              <span class="user-text">{{ userStore.username || '用户' }}</span>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="/center/account">账户安全</el-dropdown-item>
                <el-dropdown-item command="/user/messages">消息中心</el-dropdown-item>
                <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
        <template v-else>
          <span class="login-link" @click="goLogin">登录/注册</span>
        </template>
      </div>
    </div>

    <el-dialog v-model="searchVisible" title="全站搜索" width="560px" destroy-on-close @opened="ensureSearchData">
      <el-input
        v-model="searchKeyword"
        placeholder="输入航班号、城市名或攻略关键词"
        clearable
        @input="scheduleSearch"
      />
      <el-tabs v-model="searchTab" class="search-tabs">
        <el-tab-pane label="航班" name="flights">
          <div v-if="!filteredFlights.length" class="search-empty">无匹配航班</div>
          <ul v-else class="search-list">
            <li v-for="f in filteredFlights.slice(0, 20)" :key="f.id" class="search-item" @click="pickFlight(f)">
              <span class="strong">{{ f.flightNo || `FL${f.id}` }}</span>
              <span class="muted">{{ f.fromCity }} → {{ f.toCity }} · {{ f.departTime || '-' }}</span>
            </li>
          </ul>
        </el-tab-pane>
        <el-tab-pane label="攻略" name="strategies">
          <div v-if="!filteredStrategies.length" class="search-empty">无匹配攻略</div>
          <ul v-else class="search-list">
            <li
              v-for="s in filteredStrategies.slice(0, 20)"
              :key="s.id"
              class="search-item"
              @click="pickStrategy(s.id)"
            >
              <span class="strong">{{ s.title }}</span>
              <span class="muted">{{ s.cityName || '' }}</span>
            </li>
          </ul>
        </el-tab-pane>
        <el-tab-pane label="城市" name="cities">
          <div v-if="!filteredCities.length" class="search-empty">无匹配城市</div>
          <ul v-else class="search-list">
            <li v-for="c in filteredCities.slice(0, 20)" :key="c.id" class="search-item" @click="pickCity(c)">
              <span class="strong">{{ c.cityName }}</span>
            </li>
          </ul>
        </el-tab-pane>
      </el-tabs>
    </el-dialog>
  </header>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { useOrderStore } from '@/stores/order'
import { cityApi, flightApi, strategyApi, userApi } from '@/api'
import { navigateToCheckin } from '@/utils/checkinEntry'
import { routerPushSafe } from '@/utils/safeRouter'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const orderStore = useOrderStore()
const activeMenu = ref('')
const navScrolled = ref(false)
const searchVisible = ref(false)
const searchKeyword = ref('')
const searchTab = ref('flights')
const searchTimer = ref(null)
const unreadCount = ref(0)
let unreadTimer = null
const displayAvatar = ref('')

/** 防止顶栏「值机」在请求订单列表期间被连点导致导航竞态 */
let checkinNavLock = false

const citiesCache = ref([])
const flightsCache = ref([])
const strategiesCache = ref([])

const menus = [
  { key: 'home', label: '首页', path: '/home' },
  {
    key: 'book',
    label: '机票预订',
    path: '/flights',
    groups: [
      { title: '预订服务', items: [{ label: '航班预订', path: '/flights' }, { label: '锁座下单', path: '/booking' }, { label: '订单支付', path: '/payment' }] }
    ]
  },
  {
    key: 'service',
    label: '服务办理',
    path: '/checkin',
    groups: [
      { title: '办理服务', items: [{ label: '网上值机', path: '/checkin' }, { label: '预选座位', path: '/pre-seat' }, { label: '额外行李托运', path: '/extra-baggage' }, { label: '特殊旅客服务', path: '/special-passenger' }] },
      { title: '查询服务', items: [{ label: '航班动态', path: '/flight-status' }, { label: '退改签服务', path: '/refund-change' }] }
    ]
  },
  {
    key: 'guide',
    label: '出行指南',
    path: '/strategies',
    groups: [
      {
        title: '内容服务',
        items: [
          { label: '旅游攻略', path: '/strategies' },
          { label: '特价地图', path: '/map' },
          { label: '出行须知', path: '/travel-tips' }
        ]
      }
    ]
  },
  {
    key: 'center',
    label: '个人中心',
    path: '/center/orders'
  }
]

const path = computed(() => route.path)
const userInitial = computed(() => String(userStore.username || '用户').slice(0, 1).toUpperCase())

function isMenuActive(menu) {
  if (menu.path === '/home') return path.value === '/home'
  if (menu.key === 'book') return ['/flights', '/booking', '/payment'].includes(path.value)
  if (menu.key === 'service') return ['/checkin', '/pre-seat', '/extra-baggage', '/special-passenger', '/special-passenger/apply', '/special-passenger/my', '/flight-status', '/refund-change'].includes(path.value)
  if (menu.key === 'guide') {
    return (
      path.value.startsWith('/strategies') ||
      path.value.startsWith('/map') ||
      path.value.startsWith('/notices') ||
      ['/strategy', '/travel-tips'].includes(path.value)
    )
  }
  if (menu.key === 'center') return path.value.startsWith('/center') || ['/my-orders', '/orders', '/special-passenger/my', '/passengers', '/profile', '/collections'].includes(path.value)
  return false
}

async function go(target) {
  activeMenu.value = ''
  if (target === '/checkin') {
    if (!userStore.isLoggedIn) {
      await routerPushSafe(router, { path: '/login', query: { redirect: '/checkin' } })
      return
    }
    if (checkinNavLock) {
      return
    }
    checkinNavLock = true
    try {
      await navigateToCheckin(router, orderStore, flightsCache.value, { showEmptyHint: false })
    } finally {
      checkinNavLock = false
    }
    return
  }
  await routerPushSafe(router, target)
}

function goLogin() {
  activeMenu.value = ''
  void routerPushSafe(router, { path: '/login', query: { redirect: route.fullPath } })
}

function handleUserCommand(command) {
  if (command === 'logout') {
    userStore.logout()
    void routerPushSafe(router, '/home')
    return
  }
  void go(command)
}

function onWindowScroll() {
  navScrolled.value = window.scrollY > 4
}

function openSearch() {
  searchVisible.value = true
}

async function loadUnreadCount() {
  if (!userStore.isLoggedIn) {
    unreadCount.value = 0
    return
  }
  try {
    const res = await userApi.messageUnreadCount()
    const raw = res?.data?.count ?? res?.count
    unreadCount.value = Number(raw) > 0 ? Number(raw) : 0
  } catch {
    unreadCount.value = 0
  }
}

async function loadUserProfile() {
  if (!userStore.isLoggedIn) {
    displayAvatar.value = ''
    return
  }
  try {
    const res = await userApi.profile()
    const avatar = res?.data?.avatar || ''
    displayAvatar.value = avatar
    userStore.setAvatar(avatar)
  } catch {
    displayAvatar.value = userStore.avatar || ''
  }
}

function startUnreadPolling() {
  if (unreadTimer) clearInterval(unreadTimer)
  if (!userStore.isLoggedIn) return
  unreadTimer = setInterval(() => {
    loadUnreadCount()
  }, 15000)
}

async function ensureSearchData() {
  if (citiesCache.value.length && flightsCache.value.length && strategiesCache.value.length) return
  try {
    const [cityRes, flightRes, strategyRes] = await Promise.all([
      cityApi.list(),
      flightApi.search(undefined, undefined, undefined),
      strategyApi.list()
    ])
    citiesCache.value = Array.isArray(cityRes.data) ? cityRes.data : []
    flightsCache.value = Array.isArray(flightRes.data) ? flightRes.data : []
    strategiesCache.value = Array.isArray(strategyRes.data) ? strategyRes.data : []
  } catch {
    citiesCache.value = []
    flightsCache.value = []
    strategiesCache.value = []
  }
}

const kw = computed(() => searchKeyword.value.trim().toLowerCase())

const filteredFlights = computed(() => {
  if (!kw.value) return flightsCache.value
  return flightsCache.value.filter(f => {
    const no = String(f.flightNo || '').toLowerCase()
    const fromC = String(f.fromCity || '').toLowerCase()
    const toC = String(f.toCity || '').toLowerCase()
    return no.includes(kw.value) || fromC.includes(kw.value) || toC.includes(kw.value)
  })
})

const filteredStrategies = computed(() => {
  if (!kw.value) return strategiesCache.value
  return strategiesCache.value.filter(s => {
    const t = String(s.title || '').toLowerCase()
    const c = String(s.cityName || '').toLowerCase()
    return t.includes(kw.value) || c.includes(kw.value)
  })
})

const filteredCities = computed(() => {
  if (!kw.value) return citiesCache.value
  return citiesCache.value.filter(c => String(c.cityName || '').toLowerCase().includes(kw.value))
})

function scheduleSearch() {
  if (searchTimer.value) clearTimeout(searchTimer.value)
  searchTimer.value = setTimeout(() => {
    searchTimer.value = null
  }, 300)
}

function pickFlight(f) {
  searchVisible.value = false
  void routerPushSafe(router, {
    path: '/flights',
    query: {
      departureCityId: f.fromId ? String(f.fromId) : undefined,
      arriveCityId: f.toId ? String(f.toId) : undefined,
      departDate: f.departTime ? String(f.departTime).slice(0, 10) : undefined
    }
  })
}

function pickStrategy(id) {
  searchVisible.value = false
  void routerPushSafe(router, `/strategies/${id}`)
}

function pickCity(c) {
  searchVisible.value = false
  void routerPushSafe(router, {
    path: '/flights',
    query: { departureCityId: String(c.id) }
  })
}

onMounted(() => {
  window.addEventListener('scroll', onWindowScroll, { passive: true })
  onWindowScroll()
  loadUnreadCount()
  loadUserProfile()
  startUnreadPolling()
})
onUnmounted(() => {
  window.removeEventListener('scroll', onWindowScroll)
  if (searchTimer.value) clearTimeout(searchTimer.value)
  if (unreadTimer) clearInterval(unreadTimer)
})

watch(() => route.fullPath, () => {
  loadUnreadCount()
  displayAvatar.value = userStore.avatar || displayAvatar.value
})

watch(() => userStore.isLoggedIn, () => {
  loadUnreadCount()
  loadUserProfile()
  startUnreadPolling()
})
</script>

<style scoped>
.top-nav {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  height: 64px;
  background: rgba(255, 255, 255, 0.92);
  border-bottom: 1px solid #f0f0f0;
  z-index: 20;
  backdrop-filter: blur(10px);
  transition: background 0.2s ease, box-shadow 0.2s ease;
}
.top-nav.scrolled {
  background: rgba(255, 255, 255, 0.86);
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.06);
}
.nav-inner {
  max-width: 1200px;
  margin: 0 auto;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.brand {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}
.brand-mark {
  width: 28px;
  height: 28px;
  border-radius: 4px;
  background: #e31837;
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.brand-text { font-weight: 700; color: #222; }
.main-menu {
  display: flex;
  align-items: center;
  height: 100%;
  gap: 6px;
}
.menu-item {
  position: relative;
  height: 100%;
  display: flex;
  align-items: center;
  padding: 0 14px;
}
.menu-label {
  color: #333;
  cursor: pointer;
  line-height: 64px;
  transition: color 0.2s ease;
}
.menu-item:hover .menu-label,
.menu-item.active .menu-label {
  color: #e31837;
}
.menu-item.active::after {
  content: '';
  position: absolute;
  left: 10px;
  right: 10px;
  bottom: 0;
  height: 2px;
  background: #e31837;
}
.dropdown {
  display: none;
  position: absolute;
  top: 64px;
  left: 0;
  min-width: 320px;
  padding: 14px;
  background: #fff;
  border: 1px solid #f0f0f0;
  box-shadow: 0 8px 18px rgba(0, 0, 0, 0.08);
  border-radius: 8px;
  gap: 20px;
}
.menu-item.opened .dropdown { display: flex; }
.group-title {
  color: #1f2937;
  font-size: 13px;
  font-weight: 700;
  margin-bottom: 8px;
}
.group-item {
  font-size: 13px;
  color: #4b5563;
  padding: 6px 10px;
  border-radius: 6px;
  cursor: pointer;
}
.group-item:hover {
  background: #fff1f2;
  color: #e31837;
}
.user-text, .login-link {
  color: #374151;
  cursor: pointer;
  transition: color 0.2s ease;
}
.user-entry {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
}
.user-avatar {
  border: 1px solid #f3f4f6;
  background: #f9fafb;
  color: #374151;
}
.login-link:hover {
  color: #e31837;
}
.right-entry {
  display: flex;
  align-items: center;
  gap: 10px;
}
.msg-badge {
  display: inline-flex;
}
.search-btn {
  border-color: #e5e7eb;
}
.search-tabs {
  margin-top: 12px;
}
.search-list {
  list-style: none;
  margin: 0;
  padding: 0;
  max-height: 320px;
  overflow: auto;
}
.search-item {
  padding: 10px 8px;
  border-radius: 8px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.search-item:hover {
  background: #fff1f2;
}
.search-item .strong {
  font-weight: 700;
  color: #111827;
}
.search-item .muted {
  font-size: 12px;
  color: #6b7280;
}
.search-empty {
  padding: 18px 6px;
  color: #9ca3af;
  font-size: 13px;
}
</style>
