import { ElMessage } from 'element-plus'
import { orderApi } from '@/api'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'

/**
 * 为「首页 / 顶栏一键进值机」解析默认订单：已支付列表中，
 * 优先选「航班起飞时间在未来」且最近起飞的一单；若无航班池匹配则退回列表首条。
 *
 * @param {Array<{ id?: number|string, flightId?: number|string, departTime?: string }>} flightsPool 首页航班数据（可为空）
 * @returns {Promise<string|null>} 订单 id 字符串，无则 null
 */
export async function resolveDefaultCheckinOrderId(flightsPool = []) {
  const res = await orderApi.list('PAID')
  const orders = Array.isArray(res.data) ? res.data : []
  if (!orders.length) return null
  const pool = Array.isArray(flightsPool) ? flightsPool : []
  const now = Date.now()
  const rows = orders.map(o => {
    const f = pool.find(x => String(x.id) === String(o.flightId))
    const raw = f?.departTime
    const t = raw != null && raw !== '' ? Date.parse(String(raw).replace(' ', 'T')) : NaN
    return { o, t }
  })
  const future = rows.filter(x => Number.isFinite(x.t) && x.t > now).sort((a, b) => a.t - b.t)
  if (future.length) {
    const o = future[0].o
    const id = o.id ?? o.orderId
    return id != null ? String(id) : null
  }
  const first = orders[0]
  const id = first?.id ?? first?.orderId
  return id != null ? String(id) : null
}

/**
 * 跳转到值机页；若有默认可办订单则附带 ?orderId= 并写入 orderStore。
 *
 * @param {import('vue-router').Router} router
 * @param {{ setOrderId: (n: number) => void }} orderStore
 * @param {Array} flightsPool
 * @param {{ showEmptyHint?: boolean }} options
 */
export async function navigateToCheckin(router, orderStore, flightsPool = [], options = {}) {
  const { showEmptyHint = false } = options
  const oid = await resolveDefaultCheckinOrderId(flightsPool)
  const orderNum = oid ? parsePositiveIntId(oid) : null
  if (orderNum != null) {
    orderStore.setOrderId(orderNum)
    await routerPushSafe(router, { path: '/checkin', query: { orderId: String(orderNum) } })
    return
  }
  if (showEmptyHint) {
    ElMessage.info('暂无已支付订单可自动带出。请先完成订票与支付，或前往「我的订单」选择具体航班办理值机。')
  }
  await routerPushSafe(router, '/checkin')
}
