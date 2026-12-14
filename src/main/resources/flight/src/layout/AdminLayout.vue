<template>
  <div class="admin-layout">
    <div class="sidebar-wrap" :style="{ width: sidebarWidth }">
      <AdminSidebar
        :collapsed="effectiveCollapsed"
        @toggle="toggleSidebar"
        @hover-change="handleSidebarHover"
      />
    </div>

    <div class="main-wrap" :style="{ marginLeft: sidebarWidth }">
      <div class="topbar-wrap">
        <AdminTopbar :refreshing="refreshing" @refresh="refreshCurrentView" />
      </div>
      <main
        class="content-wrap"
        v-loading="routeNavigating"
        element-loading-text="页面加载中…"
        element-loading-background="rgba(255,255,255,0.65)"
      >
        <router-view v-slot="{ Component }">
          <component :is="Component" :key="viewKey" />
        </router-view>
      </main>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AdminSidebar from '@/components/admin/AdminSidebar.vue'
import AdminTopbar from '@/components/admin/AdminTopbar.vue'
import router from '@/router'

const STORAGE_KEY = 'admin_sidebar_collapsed'

const collapsed = ref(false)
const sidebarHovered = ref(false)
const refreshing = ref(false)
const viewKey = ref(0)
/** 管理端切换路由时展示，避免动态 import 较慢时界面无反馈、用户误以为需再点一次 */
const routeNavigating = ref(false)
let removeAdminNavBefore = null
let removeAdminNavAfter = null
let removeAdminNavError = null

const effectiveCollapsed = computed(() => collapsed.value && !sidebarHovered.value)
const sidebarWidth = computed(() => (effectiveCollapsed.value ? '64px' : '220px'))

onMounted(() => {
  const saved = localStorage.getItem(STORAGE_KEY)
  if (saved === null) {
    collapsed.value = window.innerWidth < 1200
  } else {
    collapsed.value = saved === '1'
  }
  window.addEventListener('resize', handleResize)

  removeAdminNavBefore = router.beforeEach((to, from, next) => {
    if (to.path.startsWith('/admin') && to.path !== from.path) {
      routeNavigating.value = true
    }
    next()
  })
  removeAdminNavAfter = router.afterEach(() => {
    routeNavigating.value = false
  })
  removeAdminNavError = router.onError(() => {
    routeNavigating.value = false
  })

  void preloadAdminRouteChunks()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  if (typeof removeAdminNavBefore === 'function') removeAdminNavBefore()
  if (typeof removeAdminNavAfter === 'function') removeAdminNavAfter()
  if (typeof removeAdminNavError === 'function') removeAdminNavError()
})

watch(collapsed, (val) => {
  localStorage.setItem(STORAGE_KEY, val ? '1' : '0')
})

function handleResize() {
  const hasSaved = localStorage.getItem(STORAGE_KEY) !== null
  if (hasSaved) return
  collapsed.value = window.innerWidth < 1200
}

function toggleSidebar() {
  collapsed.value = !collapsed.value
  if (!collapsed.value) {
    sidebarHovered.value = false
  }
}

function handleSidebarHover(isHovering) {
  if (!collapsed.value) {
    sidebarHovered.value = false
    return
  }
  sidebarHovered.value = isHovering
}

function refreshCurrentView() {
  refreshing.value = true
  viewKey.value += 1
  setTimeout(() => {
    refreshing.value = false
    ElMessage.success('数据已刷新')
  }, 280)
}

/**
 * 预热管理端各页动态 import，降低首次点击侧栏时「白屏无反应、需再点一次」的概率（与 MainLayout 预热用户前台思路一致）。
 */
function preloadAdminRouteChunks() {
  return Promise.all([
    import('@/views/admin/Dashboard.vue'),
    import('@/views/admin/FlightManage.vue'),
    import('@/views/admin/FlightDetail.vue'),
    import('@/views/admin/UserManage.vue'),
    import('@/views/admin/OrderManage.vue'),
    import('@/views/admin/OrderDetail.vue'),
    import('@/views/admin/PaymentManage.vue'),
    import('@/views/admin/CheckinManage.vue'),
    import('@/views/admin/SeatHoldManage.vue'),
    import('@/views/admin/WaitlistManage.vue'),
    import('@/views/admin/PassengerManage.vue'),
    import('@/views/admin/BaggageManage.vue'),
    import('@/views/admin/SpecialPassengerServiceManage.vue'),
    import('@/views/admin/CityManage.vue'),
    import('@/views/admin/AirportManage.vue'),
    import('@/views/admin/CityImageManage.vue'),
    import('@/views/admin/StrategyManage.vue'),
    import('@/views/admin/AdManage.vue'),
    import('@/views/admin/AdminAccountManage.vue'),
    import('@/views/admin/PermissionManage.vue'),
    import('@/views/admin/ActionLogManage.vue')
  ]).catch(() => {})
}
</script>

<style scoped>
.admin-layout {
  min-height: 100vh;
  background: #f5f7fa;
}

.sidebar-wrap {
  position: fixed;
  top: 0;
  left: 0;
  bottom: 0;
  z-index: 30;
  transition: width 0.2s ease;
}

.main-wrap {
  min-height: 100vh;
  width: calc(100% - v-bind(sidebarWidth));
  box-sizing: border-box;
  transition: margin-left 0.2s ease, width 0.2s ease;
}

.topbar-wrap {
  position: fixed;
  top: 0;
  right: 0;
  left: v-bind(sidebarWidth);
  z-index: 20;
  width: calc(100% - v-bind(sidebarWidth));
  transition: width 0.2s ease;
}

.content-wrap {
  box-sizing: border-box;
  width: 100%;
  max-width: none;
  margin-left: 0;
  margin-right: 0;
  padding: 76px 16px 16px;
  min-height: 100vh;
  overflow-x: hidden;
}

@media (min-width: 1200px) {
  .content-wrap {
    padding: 76px 24px 28px;
  }
}
</style>
