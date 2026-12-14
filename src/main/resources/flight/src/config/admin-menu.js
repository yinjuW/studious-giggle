export const ADMIN_MENU = [
  {
    key: 'dashboard',
    title: '控制台',
    icon: 'Odometer',
    route: '/admin/dashboard',
    permissionKey: 'dashboard'
  },
  {
    key: 'business',
    title: '业务管理',
    icon: 'Briefcase',
    children: [
      { key: 'flights', title: '航班管理', icon: 'Promotion', route: '/admin/flights', permissionKey: 'flight_manage' },
      { key: 'users', title: '用户管理', icon: 'User', route: '/admin/users', permissionKey: 'user_manage' },
      { key: 'passengers', title: '乘客管理', icon: 'UserFilled', route: '/admin/passengers', permissionKey: 'passenger_manage' },
      { key: 'orders', title: '订单管理', icon: 'Tickets', route: '/admin/orders', permissionKey: 'order_manage' },
      { key: 'payments', title: '支付记录管理', icon: 'Money', route: '/admin/payments', permissionKey: 'payment_manage' },
      { key: 'checkins', title: '值机管理', icon: 'Checked', route: '/admin/checkins', permissionKey: 'checkin_manage' },
      { key: 'seat-holds', title: '锁座管理', icon: 'Lock', route: '/admin/seat-holds', permissionKey: 'seat_hold_manage' },
      { key: 'waitlist', title: '候补管理', icon: 'List', route: '/admin/waitlist', permissionKey: 'waitlist_manage' }
    ]
  },
  {
    key: 'extra-service',
    title: '附加服务管理',
    icon: 'Briefcase',
    children: [
      { key: 'baggage-services', title: '行李托运管理', icon: 'Box', route: '/admin/baggage-services', permissionKey: 'baggage_manage' },
      { key: 'special-passenger-services', title: '特殊旅客服务管理', icon: 'Service', route: '/admin/special-passenger-services', permissionKey: 'special_passenger_service_manage' }
    ]
  },
  {
    key: 'content',
    title: '内容运营管理',
    icon: 'Reading',
    children: [
      { key: 'strategies', title: '出行攻略管理', icon: 'Document', route: '/admin/strategies', permissionKey: 'strategy_manage' },
      { key: 'ads', title: '公告位管理', icon: 'Bell', route: '/admin/ads', permissionKey: 'ad_manage' }
    ]
  },
  {
    key: 'basic-data',
    title: '基础数据管理',
    icon: 'DataAnalysis',
    children: [
      { key: 'cities', title: '城市管理', icon: 'Location', route: '/admin/cities', permissionKey: 'city_manage' },
      { key: 'city-images', title: '城市图片管理', icon: 'Picture', route: '/admin/city-images', permissionKey: 'city_image_manage' },
      { key: 'airports', title: '机场管理', icon: 'Place', route: '/admin/airports', permissionKey: 'airport_manage' }
    ]
  },
  {
    key: 'system',
    title: '系统管理',
    icon: 'Setting',
    children: [
      { key: 'admin-accounts', title: '管理员账号管理', icon: 'Avatar', route: '/admin/admin-accounts', permissionKey: 'admin_account_manage' },
      { key: 'permissions', title: '权限配置', icon: 'Key', route: '/admin/permissions', permissionKey: 'permission_manage' },
      { key: 'action-logs', title: '操作日志', icon: 'DocumentCopy', route: '/admin/action-logs', permissionKey: 'action_log_manage' }
    ]
  }
]
