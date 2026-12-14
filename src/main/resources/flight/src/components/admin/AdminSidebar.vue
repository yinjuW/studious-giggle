<template>
  <aside
    class="admin-sidebar"
    :class="{ collapsed }"
    @mouseenter="handleMouseEnter"
    @mouseleave="handleMouseLeave"
  >
    <div class="sidebar-head">
      <div class="brand-icon">CA</div>
      <span v-show="!collapsed" class="brand-text">管理后台</span>
    </div>

    <el-scrollbar class="menu-scroll">
      <el-menu
        :default-active="activeMenu"
        :default-openeds="defaultOpeneds"
        :collapse="collapsed"
        :collapse-transition="false"
        class="admin-menu"
        @select="handleSelect"
      >
        <template v-for="group in menuList" :key="group.key">
          <el-menu-item v-if="!group.children?.length" :index="group.route">
            <el-icon><component :is="group.icon" /></el-icon>
            <template #title>{{ group.title }}</template>
          </el-menu-item>

          <el-sub-menu v-else :index="group.key">
            <template #title>
              <el-icon><component :is="group.icon" /></el-icon>
              <span>{{ group.title }}</span>
            </template>
            <el-menu-item
              v-for="child in group.children"
              :key="child.key"
              :index="child.route || `disabled-${child.key}`"
              :disabled="child.disabled"
            >
              <el-icon><component :is="child.icon" /></el-icon>
              <template #title>{{ child.title }}</template>
            </el-menu-item>
          </el-sub-menu>
        </template>
      </el-menu>
    </el-scrollbar>

    <div class="sidebar-footer">
      <el-button class="collapse-btn" text @click="$emit('toggle')">
        <el-icon><component :is="collapsed ? 'Expand' : 'Fold'" /></el-icon>
        <span v-show="!collapsed">{{ collapsed ? '展开菜单' : '收起菜单' }}</span>
      </el-button>
    </div>
  </aside>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { adminApi } from '@/api'
import { ADMIN_MENU } from '@/config/admin-menu'
import { useUserStore } from '@/stores/user'
import { routerPushSafe } from '@/utils/safeRouter'

// 与后端 AdminAuthPermissionService 模块键集合保持一致（用于 moduleKeys 为空时的兜底展示）
const ALL_ADMIN_MODULE_KEYS = [
  'dashboard',
  'flight_manage',
  'user_manage',
  'baggage_manage',
  'special_passenger_service_manage',
  'order_manage',
  'checkin_manage',
  'seat_hold_manage',
  'waitlist_manage',
  'payment_manage',
  'passenger_manage',
  'strategy_manage',
  'ad_manage',
  'admin_account_manage',
  'permission_manage',
  'action_log_manage',
  'city_manage',
  'city_image_manage',
  'airport_manage',
  'hotel_manage',
  'hotel_order_manage',
  'package_order_manage'
]

function normalizeAdminRole(role) {
  return String(role || '').trim().toUpperCase()
}

function defaultModuleKeysForRole(adminRole) {
  const r = normalizeAdminRole(adminRole)
  if (r === 'SUPER_ADMIN') {
    return [...ALL_ADMIN_MODULE_KEYS]
  }
  if (r === 'VIEWER') {
    return [
      'dashboard',
      'flight_manage',
      'order_manage',
      'user_manage',
      'strategy_manage',
      'ad_manage',
      'airport_manage',
      'action_log_manage'
    ]
  }
  // OPERATOR 或未识别角色：默认开放除“超管专属”外的全部模块
  return ALL_ADMIN_MODULE_KEYS.filter(k => k !== 'admin_account_manage' && k !== 'permission_manage')
}

function stripSuperAdminOnlyKeys(keys, adminRole) {
  if (normalizeAdminRole(adminRole) === 'SUPER_ADMIN') return keys
  return keys.filter(k => k !== 'admin_account_manage' && k !== 'permission_manage')
}

defineProps({
  collapsed: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['toggle', 'hover-change'])

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const allowedModuleKeys = ref(null)

const menuList = computed(() => {
  // null：尚未加载（超管：先展示全量菜单；非超管：上面已用默认 keys 收敛）
  if (!Array.isArray(allowedModuleKeys.value)) {
    return ADMIN_MENU
  }
  const allowSet = new Set(allowedModuleKeys.value)
  return ADMIN_MENU
    .map(group => {
      if (!group.children?.length) {
        if (group.permissionKey && !allowSet.has(group.permissionKey)) return null
        return group
      }
      const children = group.children.filter(child => !child.permissionKey || allowSet.has(child.permissionKey))
      if (children.length === 0) return null
      return { ...group, children }
    })
    .filter(Boolean)
})

const activeMenu = computed(() => route.path)

const defaultOpeneds = computed(() => {
  const opens = []
  for (const group of menuList.value) {
    if (!group.children?.length) continue
    const matched = group.children.some(item => item.route === route.path)
    if (matched) opens.push(group.key)
  }
  return opens
})

function handleSelect(index) {
  if (!index || index.startsWith('disabled-')) return
  if (index === route.path) return
  void routerPushSafe(router, index)
}

async function loadMyPermissions() {
  try {
    const res = await adminApi.getMyPermissions()
    const adminRoleRaw = res?.data?.adminRole || localStorage.getItem('adminRole') || ''
    const adminRole = String(adminRoleRaw || '').trim() || (userStore.isSuperAdmin ? 'SUPER_ADMIN' : 'OPERATOR')
    const keys = Array.isArray(res.data?.moduleKeys) ? res.data.moduleKeys : []
    const cleaned = stripSuperAdminOnlyKeys(keys, adminRole)
    // moduleKeys 为空时：用默认清单兜底（避免侧栏被清空），但仍会剔除超管两项
    allowedModuleKeys.value = cleaned.length > 0 ? cleaned : defaultModuleKeysForRole(adminRole)
  } catch (error) {
    console.error('加载管理员权限失败:', error)
    const adminRoleRaw = localStorage.getItem('adminRole') || ''
    const adminRole = String(adminRoleRaw || '').trim() || (userStore.isSuperAdmin ? 'SUPER_ADMIN' : 'OPERATOR')
    allowedModuleKeys.value = defaultModuleKeysForRole(adminRole)
    ElMessage.error(error.message || '加载权限失败，已使用默认菜单（不含超管入口）')
  }
}

function bootstrapAllowedKeysFromLocalRole() {
  if (userStore.isSuperAdmin) {
    allowedModuleKeys.value = null
    return
  }
  if (userStore.isAdmin) {
    const raw = String(userStore.adminRole || localStorage.getItem('adminRole') || '').trim()
    // 兼容旧登录态：只有 ADMIN 主角色、但未持久化 adminRole 的情况，按“非超管”收敛菜单
    const effectiveRole = raw || 'OPERATOR'
    allowedModuleKeys.value = defaultModuleKeysForRole(effectiveRole)
  }
}

function handleMouseEnter() {
  emit('hover-change', true)
}

function handleMouseLeave() {
  emit('hover-change', false)
}

onMounted(() => {
  bootstrapAllowedKeysFromLocalRole()
  loadMyPermissions()
})
</script>

<style scoped>
.admin-sidebar {
  width: 220px;
  height: 100vh;
  background: #ffffff;
  border-right: 1px solid #e5e7eb;
  box-shadow: 2px 0 10px rgba(15, 23, 42, 0.05);
  display: flex;
  flex-direction: column;
  transition: width 0.2s ease;
}

.admin-sidebar.collapsed {
  width: 64px;
}

.sidebar-head {
  height: 60px;
  padding: 0 14px;
  display: flex;
  align-items: center;
  gap: 10px;
  border-bottom: 1px solid #f1f5f9;
}

.brand-icon {
  width: 30px;
  height: 30px;
  border-radius: 6px;
  background: linear-gradient(135deg, #e31837, #c8102e);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}

.brand-text {
  font-size: 15px;
  font-weight: 700;
  color: #1f2937;
  white-space: nowrap;
}

.menu-scroll {
  flex: 1;
}

:deep(.admin-menu) {
  border-right: none;
}

:deep(.admin-menu .el-sub-menu__title),
:deep(.admin-menu .el-menu-item) {
  height: 44px;
  line-height: 44px;
}

:deep(.admin-menu .el-menu-item.is-active) {
  background: #e31837 !important;
  color: #fff !important;
}

:deep(.admin-menu .el-menu-item.is-active .el-icon) {
  color: #fff !important;
}

:deep(.admin-menu .el-sub-menu__title:hover),
:deep(.admin-menu .el-menu-item:hover) {
  background: #fff1f2;
  color: #e31837;
}

.sidebar-footer {
  height: 52px;
  border-top: 1px solid #f1f5f9;
  display: flex;
  align-items: center;
  justify-content: center;
}

.collapse-btn {
  color: #e31837;
  width: calc(100% - 16px);
  justify-content: center;
}

.collapse-btn span {
  margin-left: 6px;
}
</style>
