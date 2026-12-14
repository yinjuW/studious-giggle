<template>
  <div class="layout-container" :class="{ 'map-layout': isMapPage }">
    <UserTopNav />
    <main class="main-content" :class="{ 'map-fullwidth': isMapPage }">
      <router-view />
    </main>
    <SiteFooter v-if="!isMapPage" />
  </div>
</template>

<script setup>
import { computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import UserTopNav from '@/components/UserTopNav.vue'
import SiteFooter from '@/components/SiteFooter.vue'

const route = useRoute()
const isMapPage = computed(() => route.path === '/map')

/**
 * 预热常用页面的动态 import，降低用户首次点击菜单时「模块加载失败 / 需再点一次」的概率
 *（仍依赖 router.onError 对生产环境 chunk 异常的兜底）。
 */
onMounted(() => {
  void Promise.all([
    import('@/views/Home.vue'),
    import('@/views/FlightSearch.vue'),
    import('@/views/Booking.vue'),
    import('@/views/Checkin.vue'),
    import('@/views/Payment.vue'),
    import('@/views/Orders.vue'),
    import('@/views/Strategy.vue')
  ]).catch(() => {})
})
</script>

<style scoped>
.layout-container {
  min-height: 100vh;
  background: #f7f8fa;
  display: flex;
  flex-direction: column;
}
.layout-container.map-layout {
  height: 100vh;
  min-height: 100vh;
  overflow: hidden;
}
.main-content {
  padding: 84px 24px 24px;
  max-width: 1200px;
  margin: 0 auto;
  width: 100%;
  flex: 1;
}
.main-content.map-fullwidth {
  max-width: none;
  margin: 0;
  padding: 72px 0 0;
  height: 100vh;
  overflow: hidden;
  display: block;
  min-height: 0;
}
</style>
