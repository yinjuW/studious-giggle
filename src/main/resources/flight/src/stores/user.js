import { defineStore } from 'pinia'
import { ref, computed } from 'vue'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const role = ref(localStorage.getItem('role') || '')
  const adminRole = ref(localStorage.getItem('adminRole') || '')
  const username = ref(localStorage.getItem('username') || '')
  const avatar = ref(localStorage.getItem('avatar') || '')

  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => role.value === 'ADMIN')
  const isSuperAdmin = computed(() => role.value === 'ADMIN' && adminRole.value === 'SUPER_ADMIN')

  function setUser(userData) {
    token.value = userData.token || ''
    role.value = userData.role || ''
    adminRole.value = userData.adminRole || ''
    username.value = userData.username || ''
    avatar.value = userData.avatar || ''
    
    localStorage.setItem('token', token.value)
    localStorage.setItem('role', role.value)
    localStorage.setItem('adminRole', adminRole.value)
    localStorage.setItem('username', username.value)
    localStorage.setItem('avatar', avatar.value)
  }

  function setAvatar(nextAvatar) {
    avatar.value = nextAvatar || ''
    localStorage.setItem('avatar', avatar.value)
  }

  function logout() {
    token.value = ''
    role.value = ''
    adminRole.value = ''
    username.value = ''
    avatar.value = ''
    
    localStorage.removeItem('token')
    localStorage.removeItem('role')
    localStorage.removeItem('adminRole')
    localStorage.removeItem('username')
    localStorage.removeItem('avatar')
  }

  return {
    token,
    role,
    adminRole,
    username,
    avatar,
    isLoggedIn,
    isAdmin,
    isSuperAdmin,
    setUser,
    setAvatar,
    logout
  }
})
