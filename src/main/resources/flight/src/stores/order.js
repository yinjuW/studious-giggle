import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useOrderStore = defineStore('order', () => {
  // 当前选中的航班
  const selectedFlight = ref(null)
  // 锁座返回的 holdId（单座兼容；多座时为首条 hold_id）
  const holdId = ref('')
  /** 批量锁座返回的全部 holdId，与乘客数一致 */
  const holdIds = ref([])
  // 当前订单 ID
  const orderId = ref(null)
  // 当前订单状态
  const orderStatus = ref('')
  // 航班收藏（会话级）
  const favorites = ref(JSON.parse(sessionStorage.getItem('flightFavorites') || '[]'))

  function setSelectedFlight(flight) {
    selectedFlight.value = flight
  }

  function setHoldId(id) {
    holdId.value = id || ''
    if (!id) {
      holdIds.value = []
    }
  }

  function setHoldIds(ids) {
    holdIds.value = Array.isArray(ids) ? ids.filter(Boolean) : []
    holdId.value = holdIds.value[0] || ''
  }

  function setOrderId(id) {
    orderId.value = id
  }

  function setOrderStatus(status) {
    orderStatus.value = status
  }

  function reset() {
    selectedFlight.value = null
    holdId.value = ''
    holdIds.value = []
    orderId.value = null
    orderStatus.value = ''
  }

  function persistFavorites() {
    sessionStorage.setItem('flightFavorites', JSON.stringify(favorites.value))
  }

  function addFavorite(flight) {
    if (!flight || !flight.id) return
    if (favorites.value.some(x => x.id === flight.id)) return
    favorites.value.unshift(flight)
    persistFavorites()
  }

  function removeFavorite(flightId) {
    favorites.value = favorites.value.filter(x => x.id !== flightId)
    persistFavorites()
  }

  function clearFavorites() {
    favorites.value = []
    persistFavorites()
  }

  return {
    selectedFlight,
    holdId,
    holdIds,
    orderId,
    orderStatus,
    favorites,
    setSelectedFlight,
    setHoldId,
    setHoldIds,
    setOrderId,
    setOrderStatus,
    reset,
    addFavorite,
    removeFavorite,
    clearFavorites
  }
})
