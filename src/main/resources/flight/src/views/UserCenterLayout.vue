<template>
  <div class="center-layout">
    <aside class="side">
      <div class="side-title">个人中心</div>
      <div
        v-for="item in menuItems"
        :key="item.path"
        class="side-item"
        :class="{ active: isActive(item.path) }"
        @click="go(item.path)"
      >
        {{ item.label }}
      </div>
    </aside>
    <section class="content">
      <router-view />
    </section>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { routerPushSafe } from '@/utils/safeRouter'

const route = useRoute()
const router = useRouter()

const menuItems = [
  { label: '账户设置', path: '/center/account' },
  { label: '我的订单', path: '/center/orders' },
  { label: '我的特殊旅客服务', path: '/center/special-passenger' },
  { label: '乘客管理', path: '/center/passengers' },
  { label: '我的收藏', path: '/center/collections' }
]

const path = computed(() => route.path)

function isActive(targetPath) {
  return path.value === targetPath
}

function go(targetPath) {
  if (targetPath !== path.value) void routerPushSafe(router, targetPath)
}
</script>

<style scoped>
.center-layout {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  gap: 16px;
}
.side {
  background: #fff;
  border-radius: 10px;
  border: 1px solid #f1f5f9;
  padding: 12px;
  height: fit-content;
}
.side-title {
  font-weight: 700;
  color: #111827;
  margin-bottom: 8px;
  padding: 8px 10px;
}
.side-item {
  padding: 10px;
  border-radius: 8px;
  color: #374151;
  cursor: pointer;
}
.side-item:hover {
  background: #fff1f2;
  color: #e31837;
}
.side-item.active {
  background: #fff1f2;
  color: #e31837;
  font-weight: 700;
}
</style>
