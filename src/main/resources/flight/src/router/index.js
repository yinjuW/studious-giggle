import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录', noAuth: true }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/Register.vue'),
    meta: { title: '注册', noAuth: true }
  },
  {
    path: '/reset-password',
    name: 'ResetPassword',
    component: () => import('@/views/ResetPassword.vue'),
    meta: { title: '找回密码', noAuth: true }
  },
  {
    path: '/',
    component: () => import('@/layout/MainLayout.vue'),
    redirect: () => (localStorage.getItem('role') === 'ADMIN' ? '/admin/dashboard' : '/home'),
    children: [
      {
        path: 'home',
        name: 'Home',
        component: () => import('@/views/Home.vue'),
        meta: { title: '首页', public: true }
      },
      {
        path: 'flights',
        name: 'Flights',
        component: () => import('@/views/FlightSearch.vue'),
        meta: { title: '航班查询', public: true }
      },
      {
        path: 'strategies',
        name: 'Strategies',
        component: () => import('@/views/Strategy.vue'),
        meta: { title: '旅游攻略', public: true }
      },
      {
        path: 'strategies/:id',
        name: 'StrategyDetail',
        component: () => import('@/views/StrategyDetail.vue'),
        meta: { title: '攻略详情', public: true }
      },
      { path: 'strategy', redirect: '/strategies' },
      { path: 'strategy/:id', redirect: to => `/strategies/${to.params.id}` },
      {
        path: 'booking',
        name: 'Booking',
        component: () => import('@/views/Booking.vue'),
        meta: { title: '锁座下单' }
      },
      {
        path: 'payment',
        name: 'Payment',
        component: () => import('@/views/Payment.vue'),
        meta: { title: '订单支付' }
      },
      {
        path: 'checkin',
        name: 'Checkin',
        component: () => import('@/views/Checkin.vue'),
        meta: { title: '网上值机' }
      },
      {
        path: 'pre-seat',
        name: 'PreSeat',
        component: () => import('@/views/PreSeat.vue'),
        meta: { title: '预选座位' }
      },
      {
        path: 'extra-baggage',
        name: 'ExtraBaggage',
        component: () => import('@/views/ExtraBaggage.vue'),
        meta: { title: '额外行李托运' }
      },
      {
        path: 'special-passenger',
        name: 'SpecialPassengerHome',
        component: () => import('@/views/SpecialPassengerHome.vue'),
        meta: { title: '特殊旅客服务' }
      },
      {
        path: 'special-passenger/apply',
        name: 'SpecialPassengerApply',
        component: () => import('@/views/SpecialPassengerApply.vue'),
        meta: { title: '特殊旅客服务申请' }
      },
      {
        path: 'special-passenger/my',
        redirect: '/center/special-passenger'
      },
      {
        path: 'flight-status',
        name: 'FlightStatus',
        component: () => import('@/views/FlightStatus.vue'),
        meta: { title: '航班动态', public: true }
      },
      {
        path: 'refund-change',
        name: 'RefundChange',
        component: () => import('@/views/RefundChange.vue'),
        meta: { title: '退改签服务' }
      },
      {
        path: 'travel-tips',
        name: 'TravelTips',
        component: () => import('@/views/TravelTips.vue'),
        meta: { title: '出行须知', public: true }
      },
      {
        path: 'map',
        name: 'LowPriceMap',
        component: () => import('@/views/Map.vue'),
        meta: { title: '特价地图', public: true }
      },
      {
        path: 'notices',
        name: 'NoticeList',
        component: () => import('@/views/NoticeList.vue'),
        meta: { title: '航司公告', public: true }
      },
      {
        path: 'notices/:id',
        name: 'NoticeDetail',
        component: () => import('@/views/NoticeDetail.vue'),
        meta: { title: '公告详情', public: true }
      },
      {
        path: 'center',
        component: () => import('@/views/UserCenterLayout.vue'),
        redirect: '/center/orders',
        children: [
          {
            path: 'orders',
            name: 'MyOrders',
            component: () => import('@/views/Orders.vue'),
            meta: { title: '我的订单' }
          },
          {
            path: 'account',
            name: 'Profile',
            component: () => import('@/views/Profile.vue'),
            meta: { title: '账户安全' }
          },
          {
            path: 'special-passenger',
            name: 'MySpecialPassengerServices',
            component: () => import('@/views/MySpecialPassengerServices.vue'),
            meta: { title: '我的特殊旅客服务' }
          },
          {
            path: 'passengers',
            name: 'Passengers',
            component: () => import('@/views/Passengers.vue'),
            meta: { title: '乘客管理' }
          },
          {
            path: 'collections',
            name: 'Collections',
            component: () => import('@/views/Collections.vue'),
            meta: { title: '我的收藏' }
          }
        ]
      },
      {
        path: 'my-orders',
        redirect: '/center/orders'
      },
      {
        path: 'orders',
        redirect: '/center/orders'
      },
      {
        path: 'passengers',
        redirect: '/center/passengers'
      },
      {
        path: 'profile',
        redirect: '/center/account'
      },
      {
        path: 'collections',
        redirect: '/center/collections'
      },
      {
        path: 'user/messages',
        name: 'UserMessageCenter',
        component: () => import('@/views/user/MessageCenter.vue'),
        meta: { title: '消息中心' }
      }
    ]
  },
  {
    path: '/admin',
    component: () => import('@/layout/AdminLayout.vue'),
    redirect: '/admin/dashboard',
    meta: { title: '管理后台', requireAdmin: true },
    children: [
      {
        path: 'dashboard',
        name: 'AdminDashboard',
        component: () => import('@/views/admin/Dashboard.vue'),
        meta: { title: '控制台', requireAdmin: true }
      },
      {
        path: 'flights',
        name: 'AdminFlights',
        component: () => import('@/views/admin/FlightManage.vue'),
        meta: { title: '航班管理', requireAdmin: true }
      },
      {
        path: 'flights/:flightId',
        name: 'AdminFlightDetail',
        component: () => import('@/views/admin/FlightDetail.vue'),
        meta: { title: '航班详情与座位图', requireAdmin: true }
      },
      {
        path: 'users',
        name: 'AdminUsers',
        component: () => import('@/views/admin/UserManage.vue'),
        meta: { title: '用户管理', requireAdmin: true }
      },
      {
        path: 'orders',
        name: 'AdminOrders',
        component: () => import('@/views/admin/OrderManage.vue'),
        meta: { title: '订单管理', requireAdmin: true }
      },
      {
        path: 'orders/:orderId',
        name: 'AdminOrderDetail',
        component: () => import('@/views/admin/OrderDetail.vue'),
        meta: { title: '订单详情', requireAdmin: true }
      },
      {
        path: 'payments',
        name: 'AdminPayments',
        component: () => import('@/views/admin/PaymentManage.vue'),
        meta: { title: '支付记录', requireAdmin: true }
      },
      {
        path: 'checkins',
        name: 'AdminCheckins',
        component: () => import('@/views/admin/CheckinManage.vue'),
        meta: { title: '值机管理', requireAdmin: true }
      },
      {
        path: 'seat-holds',
        name: 'AdminSeatHolds',
        component: () => import('@/views/admin/SeatHoldManage.vue'),
        meta: { title: '锁座管理', requireAdmin: true }
      },
      {
        path: 'waitlist',
        name: 'AdminWaitlist',
        component: () => import('@/views/admin/WaitlistManage.vue'),
        meta: { title: '候补管理', requireAdmin: true }
      },
      {
        path: 'passengers',
        name: 'AdminPassengers',
        component: () => import('@/views/admin/PassengerManage.vue'),
        meta: { title: '乘客管理', requireAdmin: true }
      },
      {
        path: 'baggage-services',
        name: 'AdminBaggageServices',
        component: () => import('@/views/admin/BaggageManage.vue'),
        meta: { title: '行李托运管理', requireAdmin: true }
      },
      {
        path: 'special-passenger-services',
        name: 'AdminSpecialPassengerServices',
        component: () => import('@/views/admin/SpecialPassengerServiceManage.vue'),
        meta: { title: '特殊旅客服务管理', requireAdmin: true }
      },
      {
        path: 'cities',
        name: 'AdminCities',
        component: () => import('@/views/admin/CityManage.vue'),
        meta: { title: '城市管理', requireAdmin: true }
      },
      {
        path: 'airports',
        name: 'AdminAirports',
        component: () => import('@/views/admin/AirportManage.vue'),
        meta: { title: '机场管理', requireAdmin: true }
      },
      {
        path: 'city-images',
        name: 'AdminCityImages',
        component: () => import('@/views/admin/CityImageManage.vue'),
        meta: { title: '城市图片管理', requireAdmin: true }
      },
      {
        path: 'strategies',
        name: 'AdminStrategies',
        component: () => import('@/views/admin/StrategyManage.vue'),
        meta: { title: '出行攻略管理', requireAdmin: true }
      },
      {
        path: 'ads',
        name: 'AdminAds',
        component: () => import('@/views/admin/AdManage.vue'),
        meta: { title: '公告位管理', requireAdmin: true }
      },
      {
        path: 'admin-accounts',
        name: 'AdminAccounts',
        component: () => import('@/views/admin/AdminAccountManage.vue'),
        meta: { title: '管理员账号管理', requireAdmin: true, requireSuperAdmin: true }
      },
      {
        path: 'permissions',
        name: 'AdminPermissions',
        component: () => import('@/views/admin/PermissionManage.vue'),
        meta: { title: '权限配置', requireAdmin: true, requireSuperAdmin: true }
      },
      {
        path: 'action-logs',
        name: 'AdminActionLogs',
        component: () => import('@/views/admin/ActionLogManage.vue'),
        meta: { title: '操作日志', requireAdmin: true }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

let lastToPath = ''
router.beforeEach((to, from, next) => {
  lastToPath = to.fullPath
  // 设置页面标题
  document.title = to.meta.title ? `${to.meta.title} - 机票预订系统` : '机票预订系统'
  
  const token = localStorage.getItem('token')
  const expireAtRaw = localStorage.getItem('loginExpireAt')
  const expireAt = Number(expireAtRaw || '')
  if (token && Number.isFinite(expireAt) && expireAt > 0 && Date.now() >= expireAt) {
    localStorage.removeItem('token')
    localStorage.removeItem('role')
    localStorage.removeItem('adminRole')
    localStorage.removeItem('username')
    localStorage.removeItem('rememberLogin')
    localStorage.removeItem('loginExpireAt')
  }
  const validToken = localStorage.getItem('token')
  const role = localStorage.getItem('role')
  const adminRole = localStorage.getItem('adminRole')
  
  // 不需要登录的页面
  if (to.meta.noAuth || to.meta.public) {
    next()
    return
  }
  
  // 未登录跳转到登录页（保留 redirect 便于登录后回跳）
  if (!validToken) {
    next({ path: '/login', query: { redirect: to.fullPath } })
    return
  }
  
  // 需要管理员权限的页面
  if (to.meta.requireAdmin && role !== 'ADMIN') {
    next('/home')
    return
  }

  if (to.meta.requireSuperAdmin && adminRole !== 'SUPER_ADMIN') {
    next('/admin/dashboard')
    return
  }
  
  next()
})

router.onError((error) => {
  const msg = String(error?.message || '')
  const isChunkLoadError =
    msg.includes('Failed to fetch dynamically imported module') ||
    msg.includes('Importing a module script failed')
  if (!isChunkLoadError) return

  const target = lastToPath || `${location.pathname}${location.search}` || '/'
  const retryKey = `route-retry:${target}`

  // 开发环境：Vite HMR/瞬时网络易导致动态 import 偶发失败；整页 assign 会打断会话、像「自动刷新」。
  // 提示后清除重试标记，允许用户立即再次点击同菜单即可（模块通常已被编译缓存）。
  if (import.meta.env.DEV) {
    console.warn('[router] 动态路由模块加载失败:', error)
    sessionStorage.removeItem(retryKey)
    import('element-plus')
      .then(({ ElMessage }) => {
        ElMessage.warning('页面模块加载中断（常见于热更新或网络抖动），请再点一次菜单')
      })
      .catch(() => {})
    return
  }

  const retried = sessionStorage.getItem(retryKey) === '1'
  if (retried) {
    sessionStorage.removeItem(retryKey)
    return
  }
  sessionStorage.setItem(retryKey, '1')
  window.location.assign(target)
})

export default router
