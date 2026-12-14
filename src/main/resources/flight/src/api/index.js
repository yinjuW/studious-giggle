import http from '@/utils/http'

// ==================== 认证相关 ====================
export const authApi = {
  // 登录（使用表单 body，避免 POST 仅带 query 时部分代理/服务端未正确解析参数）
  login(username, password, remember = true) {
    const params = new URLSearchParams()
    params.set('username', username)
    params.set('password', password)
    params.set('remember', remember ? '1' : '0')
    return http.post('/api/auth/login', params)
  },
  register(data) {
    return http.post('/api/auth/register', data)
  },
  sendResetCode(identity) {
    return http.post('/api/auth/forgot-password/code', { identity })
  },
  resetPassword(identity, code, newPassword) {
    return http.post('/api/auth/forgot-password/reset', { identity, code, newPassword })
  },
  // 获取当前用户信息
  me() {
    return http.get('/api/auth/me')
  }
}

// ==================== 航班相关 ====================
export const flightApi = {
  // 搜索航班；extra 可含 cabinType、departureAirportId、arriveAirportId、dateFlexDays（0=禁用邻近日期直飞兜底，默认不传为后端默认单侧±30天；显式传入单侧最大60）
  search(departureCityId, arriveCityId, departDate, extra = {}) {
    const params = {}
    if (departDate != null && String(departDate).trim() !== '') {
      params.departDate = departDate
    }
    if (departureCityId != null && String(departureCityId).trim() !== '') {
      params.departureCityId = departureCityId
    }
    if (arriveCityId != null && String(arriveCityId).trim() !== '') {
      params.arriveCityId = arriveCityId
    }
    Object.entries(extra || {}).forEach(([k, v]) => {
      if (v !== undefined && v !== null && String(v).trim() !== '') {
        params[k] = v
      }
    })
    return http.get('/api/flights/search', { params })
  },
  // 查询航班座位可用性
  availability(flightId) {
    return http.get(`/api/flights/${flightId}/availability`)
  },
  // 航班动态
  status(params) {
    return http.get('/api/flights/status', { params })
  }
}

// ==================== 酒店相关 ====================
export const hotelApi = {
  // 搜索酒店（用户端公开接口）
  search(params) {
    return http.get('/api/hotels', { params })
  },
  // 获取酒店详情（可选）
  detail(hotelId) {
    return http.get(`/api/hotels/${hotelId}`)
  }
}

// ==================== 公告位 / 展示内容（t_ad，MAIN·RIGHT·NOTICE）====================
export const adApi = {
  // 用户端：按板块类型拉取已发布列表
  // adType: MAIN / RIGHT / NOTICE
  getAds(adType) {
    return http.get('/api/ads', { params: { adType } })
  },
  // 管理端：列表（含草稿）
  adminList(adType) {
    return http.get('/api/ads/admin', { params: { adType } })
  },
  // 管理端：新增
  create(data) {
    return http.post('/api/ads', data)
  },
  // 管理端：更新
  update(adId, data) {
    return http.put(`/api/ads/${adId}`, data)
  },
  // 管理端：删除
  remove(adId) {
    return http.delete(`/api/ads/${adId}`)
  }
}

// ==================== 城市相关 ====================
export const cityApi = {
  // 获取城市列表（用户端公开）
  list() {
    return http.get('/api/cities')
  }
}

// ==================== 机场（用户端公开，无鉴权） ====================
export const airportApi = {
  /** 某城市下启用机场 */
  listByCity(cityId) {
    return http.get('/api/airports', { params: { cityId } })
  },
  /** 关键字模糊：机场名 / IATA / 城市名 */
  search(q, limit = 40) {
    return http.get('/api/airports/search', { params: { q, limit } })
  },
  /** 按 ID 查询启用机场 */
  getById(id) {
    return http.get('/api/airports/one', { params: { id } })
  }
}

// ==================== 低价地图 ====================
export const lowPriceMapApi = {
  cities() {
    return http.get('/api/map/cities')
  },
  departureFromIp(cityName) {
    return http.get('/api/map/departure-from-ip', { params: { cityName } })
  },
  destinations(params) {
    return http.get('/api/map/destinations', { params })
  },
  cityGallery(cityId) {
    return http.get(`/api/map/city-gallery/${cityId}`)
  }
}

// ==================== 攻略相关 ====================
export const strategyApi = {
  // 获取攻略列表（从 t_strategy 读取，status=1）
  // params: { cityId? }
  list(params = {}) {
    return http.get('/api/strategy', { params })
  },
  // 获取攻略详情
  detail(strategyId) {
    return http.get(`/api/strategy/${strategyId}`)
  },
  like(strategyId) {
    return http.post(`/api/strategy/${strategyId}/like`)
  },
  unlike(strategyId) {
    return http.delete(`/api/strategy/${strategyId}/like`)
  },
  collect(strategyId) {
    return http.post(`/api/strategy/${strategyId}/collect`)
  },
  uncollect(strategyId) {
    return http.delete(`/api/strategy/${strategyId}/collect`)
  },
  myCollections() {
    return http.get('/api/strategy/collections/me')
  }
}

// ==================== 用户中心 ====================
export const userApi = {
  profile() {
    return http.get('/api/user/profile')
  },
  updateProfile(data) {
    return http.put('/api/user/profile', data)
  },
  uploadAvatar(file) {
    const form = new FormData()
    form.append('file', file)
    return http.post('/api/user/avatar/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  uploadImage(file) {
    const form = new FormData()
    form.append('file', file)
    return http.post('/api/user/image/upload', form, {
      headers: { 'Content-Type': 'multipart/form-data' }
    })
  },
  changePassword(oldPassword, newPassword) {
    return http.post('/api/user/password', { oldPassword, newPassword })
  },
  listPassengers() {
    return http.get('/api/user/passengers')
  },
  createPassenger(data) {
    return http.post('/api/user/passengers', data)
  },
  updatePassenger(passengerId, data) {
    return http.put(`/api/user/passengers/${passengerId}`, data)
  },
  deletePassenger(passengerId) {
    return http.delete(`/api/user/passengers/${passengerId}`)
  },
  stats() {
    return http.get('/api/user/stats')
  },
  messageList(params) {
    return http.get('/api/user/messages', { params })
  },
  messageDetail(messageId) {
    return http.get(`/api/user/messages/${messageId}`)
  },
  markMessageRead(messageId) {
    return http.put(`/api/user/messages/${messageId}/read`)
  },
  messageUnreadCount() {
    return http.get('/api/user/messages/unread-count')
  }
}

// ==================== 锁座相关 ====================
export const seatHoldApi = {
  // 锁座
  hold(flightId, seatNo) {
    return http.post('/api/seat-holds', { flightId, seatNo })
  },
  /** 同一航班多座位一次锁定（事务） */
  holdBatch(flightId, seatNos) {
    return http.post('/api/seat-holds/batch', { flightId, seatNos })
  },
  seatMap(flightId, cabinType) {
    return http.get('/api/seat-holds/seat-map', {
      params: { flightId, cabinType: cabinType || undefined }
    })
  }
}

// ==================== 订单相关 ====================
export const orderApi = {
  /**
   * 创建订单：传对象 body（holdId 单人 或 holdIds 多人）；
   * 兼容旧调用 create(holdId, passengerIds, cabinType)
   */
  create(holdIdOrBody, passengerIds = [], cabinType = 'ECONOMY') {
    if (holdIdOrBody != null && typeof holdIdOrBody === 'object' && !Array.isArray(holdIdOrBody)) {
      return http.post('/api/orders', holdIdOrBody)
    }
    return http.post('/api/orders', {
      holdId: holdIdOrBody,
      passengerIds,
      cabinType
    })
  },
  // 获取我的订单列表
  list(status) {
    return http.get('/api/orders', { params: { status } })
  },
  // 获取订单详情
  detail(orderId) {
    return http.get(`/api/orders/${orderId}`)
  },
  // 取消订单（待支付）
  cancel(orderId) {
    return http.post(`/api/orders/${orderId}/cancel`)
  },
  // 申请退票（已支付）
  refund(orderId, refundReason) {
    return http.post(`/api/orders/${orderId}/refund`, { refundReason })
  },
  preSeat(orderId, seatNo) {
    return http.post('/api/pre-seat/confirm', { orderId, seatNo })
  }
}

// ==================== 支付相关 ====================
export const paymentApi = {
  simulate(orderId, paymentNo, payType = 'ALIPAY', success = true) {
    return http.post('/api/payments/simulate', { orderId, paymentNo, payType, success })
  }
}

// ==================== 额外行李服务 ====================
export const baggageApi = {
  packages() {
    return http.get('/api/baggage-services/packages')
  },
  apply(data) {
    return http.post('/api/baggage-services', data)
  },
  myList() {
    return http.get('/api/baggage-services/me')
  },
  /** 行李服务支付：仅 APPLIED 可付，成功写入 t_payment（order_type=BAGGAGE）并置 PAID */
  paySimulate(body) {
    return http.post('/api/baggage-services/pay', body)
  }
}

// ==================== 特殊旅客服务（用户端复用现有后端） ====================
export const specialPassengerApi = {
  eligibleOrders() {
    return http.get('/api/special-passenger-services/eligible-orders')
  },
  orderOptions() {
    return http.get('/api/special-passenger-services/order-options')
  },
  list(params = {}) {
    return http.get('/api/special-passenger-services', { params })
  },
  detail(serviceId) {
    return http.get(`/api/special-passenger-services/${serviceId}`)
  },
  create(data) {
    return http.post('/api/special-passenger-services', data)
  },
  update(serviceId, data) {
    return http.put(`/api/special-passenger-services/${serviceId}`, data)
  },
  cancel(serviceId, payload = {}) {
    return http.put(`/api/special-passenger-services/${serviceId}`, {
      ...payload,
      status: 'CANCELLED'
    })
  }
}

// ==================== 值机相关 ====================
export const checkinApi = {
  // 开始值机
  start(orderId, passengerId, seatNo) {
    return http.post('/api/checkins/start', { orderId, passengerId, seatNo })
  },
  // 换座
  changeSeat(orderId, passengerId, newSeatNo) {
    return http.post(`/api/checkins/${orderId}/change-seats`, { orderId, passengerId, newSeatNo })
  },
  // 查询值机记录
  get(orderId) {
    return http.get(`/api/checkins/${orderId}`)
  },
  // 查询座位图（passengerId 可选：用于安全出口座位资格等）
  seatMap(orderId, passengerId) {
    return http.get(`/api/checkins/${orderId}/seat-map`, {
      params: passengerId ? { passengerId } : undefined
    })
  },
  // 取消值机
  cancel(orderId, passengerId) {
    return http.post(`/api/checkins/${orderId}/cancel`, { orderId, passengerId })
  }
}

// ==================== 候补相关 ====================
export const waitlistApi = {
  // 加入候补
  join(flightId, priority) {
    return http.post('/api/waitlists', { flightId, priority })
  },
  // 我的候补
  me() {
    return http.get('/api/waitlists/me')
  }
}

// ==================== 管理员相关 ====================
export const adminApi = {
  // ========== 仪表盘统计 ==========
  // 获取仪表盘统计数据
  getDashboardStats() {
    return http.get('/api/admin/dashboard')
  },
  getDashboardTrends() {
    return http.get('/api/admin/dashboard/trends')
  },
  exportDashboardReport(params) {
    return http.get('/api/admin/dashboard/export', { params, responseType: 'blob' })
  },
  
  // ========== 航班管理 ==========
  // 获取航班列表
  getFlights(params) {
    return http.get('/api/admin/flights', { params })
  },
  // 获取航班详情
  getFlightDetail(flightId) {
    return http.get(`/api/admin/flights/${flightId}`)
  },
  getFlightSeatOverview(flightId) {
    return http.get(`/api/admin/flights/${flightId}/seat-overview`)
  },
  // 新增航班
  createFlight(data) {
    return http.post('/api/admin/flights', data)
  },
  // 修改航班
  updateFlight(flightId, data) {
    return http.put(`/api/admin/flights/${flightId}`, data)
  },
  dynamicUpdateFlight(flightId, data) {
    return http.post(`/api/admin/flights/${flightId}/dynamic-update`, data)
  },
  // 删除航班
  deleteFlight(flightId) {
    return http.delete(`/api/admin/flights/${flightId}`)
  },
  // 值机策略：{ override: 'AUTO' | 'FORCE_OPEN' | 'FORCE_CLOSED' }；兼容旧参数 open 布尔
  toggleCheckin(flightId, payload) {
    const body =
      typeof payload === 'boolean'
        ? { open: payload }
        : payload && typeof payload === 'object'
          ? payload
          : {}
    return http.post(`/api/admin/flights/${flightId}/toggle-checkin`, body)
  },
  
  // ========== 用户管理 ==========
  // 获取用户列表
  getUsers(params) {
    return http.get('/api/admin/users', { params })
  },
  exportUsers(params) {
    return http.get('/api/admin/users/export', { params, responseType: 'blob' })
  },
  // 获取用户详情
  getUserDetail(userId) {
    return http.get(`/api/admin/users/${userId}`)
  },
  // 新增用户
  createUser(data) {
    return http.post('/api/admin/users', data)
  },
  // 修改用户
  updateUser(userId, data) {
    return http.put(`/api/admin/users/${userId}`, data)
  },
  // 删除用户
  deleteUser(userId) {
    return http.delete(`/api/admin/users/${userId}`)
  },
  // 重置密码
  resetPassword(userId) {
    return http.post(`/api/admin/users/${userId}/reset-password`)
  },
  // 切换用户状态（启用/禁用）
  toggleUserStatus(userId, enabled) {
    return http.post(`/api/admin/users/${userId}/toggle-status`, { enabled })
  },
  
  // ========== 机票订单管理 ==========
  // 获取订单列表
  getOrders(params) {
    return http.get('/api/admin/flight-orders', { params })
  },
  exportOrders(params) {
    return http.get('/api/admin/flight-orders/export', { params, responseType: 'blob' })
  },
  // 获取订单详情
  getOrderDetail(orderId) {
    return http.get(`/api/admin/flight-orders/${orderId}`)
  },
  getOrderFullDetail(orderId) {
    return http.get(`/api/admin/orders/${orderId}/full-detail`)
  },
  // 手动退款
  refundOrder(orderId) {
    return http.post(`/api/admin/flight-orders/${orderId}/refund`)
  },
  // 手动取消订单
  cancelOrder(orderId) {
    return http.post(`/api/admin/flight-orders/${orderId}/cancel`)
  },
  // 修改订单状态
  updateOrderStatus(orderId, status) {
    return http.put(`/api/admin/orders/${orderId}/status`, { status })
  },
  
  // ========== 候补队列管理 ==========
  // 查看航班候补队列
  getWaitlistByFlight(flightId) {
    return http.get(`/api/admin/waitlists/flight/${flightId}`)
  },
  // 候补晋升
  promoteNext(flightId) {
    return http.post(`/api/admin/waitlists/promote-next?flightId=${flightId}`)
  },
  // 获取所有候补
  getAllWaitlists(params) {
    return http.get('/api/admin/waitlists', { params })
  },
  // 取消候补
  cancelWaitlist(waitlistId) {
    return http.post(`/api/admin/waitlists/${waitlistId}/cancel`)
  },

  // ========== 城市管理 ==========
  getCities(params) {
    return http.get('/api/admin/cities', { params })
  },
  getCityDetail(cityId) {
    return http.get(`/api/admin/cities/${cityId}`)
  },
  createCity(data) {
    return http.post('/api/admin/cities', data)
  },
  updateCity(cityId, data) {
    return http.put(`/api/admin/cities/${cityId}`, data)
  },
  deleteCity(cityId) {
    return http.delete(`/api/admin/cities/${cityId}`)
  },

  getCityImages(params) {
    return http.get('/api/admin/city-images', { params })
  },
  createCityImage(data) {
    return http.post('/api/admin/city-images', data)
  },
  updateCityImage(imageId, data) {
    return http.put(`/api/admin/city-images/${imageId}`, data)
  },
  deleteCityImage(imageId) {
    return http.delete(`/api/admin/city-images/${imageId}`)
  },
  setCityImageMain(imageId) {
    return http.patch(`/api/admin/city-images/${imageId}/main`)
  },

  // ========== 机场管理 ==========
  getAirports(params) {
    return http.get('/api/admin/airports', { params })
  },
  createAirport(data) {
    return http.post('/api/admin/airports', data)
  },
  updateAirport(airportId, data) {
    return http.put(`/api/admin/airports/${airportId}`, data)
  },
  deleteAirport(airportId) {
    return http.delete(`/api/admin/airports/${airportId}`)
  },
  toggleAirportStatus(airportId, status) {
    return http.patch(`/api/admin/airports/${airportId}/status`, { status })
  },

  // ========== 酒店管理 ==========
  getHotels(params) {
    return http.get('/api/admin/hotels', { params })
  },
  getHotelDetail(hotelId) {
    return http.get(`/api/admin/hotels/${hotelId}`)
  },
  createHotel(data) {
    return http.post('/api/admin/hotels', data)
  },
  updateHotel(hotelId, data) {
    return http.put(`/api/admin/hotels/${hotelId}`, data)
  },
  deleteHotel(hotelId) {
    return http.delete(`/api/admin/hotels/${hotelId}`)
  },
  toggleHotelStatus(hotelId, status) {
    return http.patch(`/api/admin/hotels/${hotelId}/status`, { status })
  },

  // ========== 酒店订单管理 ==========
  getHotelOrders(params) {
    return http.get('/api/admin/hotel-orders', { params })
  },
  getHotelOrderDetail(orderId) {
    return http.get(`/api/admin/hotel-orders/${orderId}`)
  },
  cancelHotelOrder(orderId) {
    return http.post(`/api/admin/hotel-orders/${orderId}/cancel`)
  },
  refundHotelOrder(orderId) {
    return http.post(`/api/admin/hotel-orders/${orderId}/refund`)
  },

  // ========== 套餐订单管理 ==========
  getPackageOrders(params) {
    return http.get('/api/admin/package-orders', { params })
  },
  getPackageOrderDetail(orderId) {
    return http.get(`/api/admin/package-orders/${orderId}`)
  },
  cancelPackageOrder(orderId) {
    return http.post(`/api/admin/package-orders/${orderId}/cancel`)
  },

  // ========== 支付记录管理 ==========
  getPayments(params) {
    return http.get('/api/admin/payments', { params })
  },
  getPaymentDetail(paymentId) {
    return http.get(`/api/admin/payments/${paymentId}`)
  },
  retryPayment(paymentId) {
    return http.post(`/api/admin/payments/${paymentId}/retry`)
  },

  // ========== 乘客管理 ==========
  getPassengers(params) {
    return http.get('/api/admin/passengers', { params })
  },
  getPassengerDetail(passengerId) {
    return http.get(`/api/admin/passengers/${passengerId}`)
  },
  updatePassenger(passengerId, data) {
    return http.put(`/api/admin/passengers/${passengerId}`, data)
  },
  deletePassenger(passengerId) {
    return http.delete(`/api/admin/passengers/${passengerId}`)
  },

  // ========== 行李托运管理 ==========
  getBaggageServices(params) {
    return http.get('/api/admin/baggage-services', { params })
  },
  createBaggageService(data) {
    return http.post('/api/admin/baggage-services', data)
  },
  updateBaggageService(baggageId, data) {
    return http.put(`/api/admin/baggage-services/${baggageId}`, data)
  },
  refundBaggageService(baggageId) {
    return http.post(`/api/admin/baggage-services/${baggageId}/refund`)
  },
  deleteBaggageService(baggageId) {
    return http.delete(`/api/admin/baggage-services/${baggageId}`)
  },

  // ========== 特殊旅客服务管理 ==========
  getSpecialPassengerServices(params) {
    return http.get('/api/admin/special-passenger-services', { params })
  },
  createSpecialPassengerService(data) {
    return http.post('/api/admin/special-passenger-services', data)
  },
  updateSpecialPassengerService(serviceId, data) {
    return http.put(`/api/admin/special-passenger-services/${serviceId}`, data)
  },
  auditSpecialPassengerService(serviceId, status, auditOpinion) {
    return http.post(`/api/admin/special-passenger-services/${serviceId}/audit`, { status, auditOpinion })
  },

  // ========== 值机管理 ==========
  getCheckins(params) {
    return http.get('/api/admin/checkins', { params })
  },
  getCheckinDetail(checkinId) {
    return http.get(`/api/admin/checkins/${checkinId}`)
  },
  cancelCheckin(checkinId) {
    return http.post(`/api/admin/checkins/${checkinId}/cancel`)
  },

  // ========== 锁座管理 ==========
  getSeatHolds(params) {
    return http.get('/api/admin/seat-holds', { params })
  },
  releaseSeatHold(holdId) {
    return http.post(`/api/admin/seat-holds/${holdId}/release`)
  },

  // ========== 攻略管理 ==========
  getStrategies(params) {
    return http.get('/api/admin/strategies', { params })
  },
  getStrategyDetail(strategyId) {
    return http.get(`/api/admin/strategies/${strategyId}`)
  },
  createStrategy(data) {
    return http.post('/api/admin/strategies', data)
  },
  updateStrategy(strategyId, data) {
    return http.put(`/api/admin/strategies/${strategyId}`, data)
  },
  deleteStrategy(strategyId) {
    return http.delete(`/api/admin/strategies/${strategyId}`)
  },
  toggleStrategyStatus(strategyId, status) {
    return http.patch(`/api/admin/strategies/${strategyId}/status`, { status })
  },

  // ========== 权限配置 ==========
  getPermissions() {
    return http.get('/api/admin/permissions')
  },
  savePermissions(rows) {
    return http.put('/api/admin/permissions', { rows })
  },
  getMyPermissions() {
    return http.get('/api/admin/permissions/me')
  },

  // ========== 操作日志 ==========
  getActionLogs(params) {
    return http.get('/api/admin/action-logs', { params })
  }
}
