/**
 * 机票订单 order_status（与后端 t_flight_order.order_status 一致）在管理端、仪表盘中的中文展示。
 */
const TEXT_MAP = {
  CREATED: '待支付',
  PENDING: '待支付',
  PAID: '已支付',
  CHECKED_IN: '已值机',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  REFUNDED: '已退款'
}

const TAG_TYPE_MAP = {
  CREATED: 'warning',
  PENDING: 'warning',
  PAID: 'primary',
  CHECKED_IN: 'warning',
  COMPLETED: 'success',
  CANCELLED: 'info',
  REFUNDED: 'danger'
}

export function flightOrderStatusText(status) {
  if (status == null || String(status).trim() === '') return '-'
  const key = String(status).trim()
  return TEXT_MAP[key] ?? key
}

export function flightOrderStatusTagType(status) {
  if (status == null || String(status).trim() === '') return 'info'
  return TAG_TYPE_MAP[String(status).trim()] ?? 'info'
}
