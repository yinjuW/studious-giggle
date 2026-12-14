<template>
  <header class="admin-topbar">
    <div class="topbar-left">
      <h1 class="system-title">机票预订系统 - 管理控制台</h1>
      <el-breadcrumb separator=">">
        <el-breadcrumb-item
          v-for="item in breadcrumbItems"
          :key="item.path"
          :to="item.clickable ? { path: item.path } : undefined"
        >
          {{ item.title }}
        </el-breadcrumb-item>
      </el-breadcrumb>
    </div>

    <div class="topbar-right">
      <el-button text class="top-action" :loading="refreshing" @click="$emit('refresh')">
        <el-icon><Refresh /></el-icon>
        刷新数据
      </el-button>
      <el-dropdown trigger="click" @command="handleCommand">
        <span class="admin-name">
          {{ username }}
          <el-icon class="dropdown-icon"><ArrowDown /></el-icon>
        </span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="profile">个人设置</el-dropdown-item>
            <el-dropdown-item v-if="isSuperAdmin" command="role-manage">管理员/角色管理</el-dropdown-item>
            <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </header>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { ADMIN_MENU } from '@/config/admin-menu'
import { adminApi } from '@/api'
import { routerPushSafe, routerReplaceSafe } from '@/utils/safeRouter'

defineProps({
  refreshing: {
    type: Boolean,
    default: false
  }
})

defineEmits(['refresh'])

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const adminRole = ref('')

const username = computed(() => userStore.username || localStorage.getItem('username') || 'admin')
const isSuperAdmin = computed(() => adminRole.value === 'SUPER_ADMIN')

const breadcrumbItems = computed(() => {
  const currentPath = route.path
  let currentGroup = null
  let currentMenu = null

  for (const group of ADMIN_MENU) {
    if (group.route === currentPath) {
      currentGroup = group
      currentMenu = group
      break
    }
    if (!group.children?.length) continue
    const matchedChild = group.children.find(item => item.route === currentPath)
    if (matchedChild) {
      currentGroup = group
      currentMenu = matchedChild
      break
    }
  }

  const items = [
    {
      title: '管理后台',
      path: '/admin/dashboard',
      clickable: currentPath !== '/admin/dashboard'
    }
  ]

  if (currentGroup && currentMenu && currentGroup.title !== currentMenu.title) {
    items.push({
      title: currentGroup.title,
      path: currentGroup.route || '',
      clickable: !!currentGroup.route && currentGroup.route !== currentPath
    })
  }

  if (currentPath === '/admin/dashboard') {
    items.push({
      title: '控制台',
      path: currentPath,
      clickable: false
    })
  } else if (currentMenu) {
    items.push({
      title: currentMenu.title,
      path: currentPath,
      clickable: false
    })
  }

  return items
})

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定要退出管理后台吗？', '退出确认', {
      type: 'warning',
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      customClass: 'admin-logout-dialog',
      confirmButtonClass: 'admin-logout-confirm',
      cancelButtonClass: 'admin-logout-cancel'
    })
    userStore.logout()
    void routerReplaceSafe(router, '/login')
  } catch (error) {
    // 用户取消时不做任何处理
  }
}

async function loadAdminRole() {
  try {
    const res = await adminApi.getMyPermissions()
    adminRole.value = res?.adminRole || res?.data?.adminRole || ''
  } catch {
    adminRole.value = ''
  }
}

async function handleCommand(command) {
  if (command === 'profile') {
    void routerPushSafe(router, '/profile')
    return
  }
  if (command === 'role-manage') {
    if (!isSuperAdmin.value) {
      ElMessage.warning('仅超级管理员可访问管理员/角色管理')
      return
    }
    void routerPushSafe(router, '/admin/admin-accounts')
    return
  }
  if (command === 'logout') {
    await handleLogout()
  }
}

onMounted(() => {
  loadAdminRole()
})
</script>

<style scoped>
.admin-topbar {
  height: 60px;
  background: linear-gradient(90deg, #e31837, #c8102e);
  color: #fff;
  padding: 0 18px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid rgba(255, 255, 255, 0.2);
}

.topbar-left {
  min-width: 0;
}

.system-title {
  margin: 0;
  font-size: 18px;
  line-height: 24px;
  font-weight: 700;
}

:deep(.el-breadcrumb) {
  margin-top: 4px;
  line-height: 20px;
}

:deep(.el-breadcrumb__inner) {
  color: rgba(255, 255, 255, 0.95);
  font-size: 13px;
}

:deep(.el-breadcrumb__inner a),
:deep(.el-breadcrumb__inner.is-link) {
  color: rgba(255, 255, 255, 0.92);
}

:deep(.el-breadcrumb__separator) {
  color: rgba(255, 255, 255, 0.65);
}

.topbar-right {
  display: flex;
  align-items: center;
  gap: 10px;
}

.top-action {
  color: #fff;
}

.top-action.danger {
  color: #fff0f2;
}

.admin-name {
  cursor: pointer;
  font-size: 14px;
  font-weight: 600;
  background: rgba(255, 255, 255, 0.2);
  border-radius: 14px;
  padding: 4px 10px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.dropdown-icon {
  font-size: 12px;
}
</style>
