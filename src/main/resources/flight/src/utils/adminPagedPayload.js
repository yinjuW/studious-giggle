/**
 * 解析管理端列表接口返回的 `res.data`：
 * - 标准分页：`{ list, total }`
 * - 旧接口/全量数组：按当前页、每页条数做 slice，保证表格只绑一页数据。
 */
export function parseAdminPagedPayload(payload, page, pageSize) {
  const p = Math.max(1, Number(page) || 1)
  const s = Math.max(1, Number(pageSize) || 20)
  let rows = Array.isArray(payload) ? payload : (payload?.list ?? [])
  let total
  if (Array.isArray(payload)) {
    total = rows.length
  } else {
    total = Number(payload?.total) >= 0 ? Number(payload.total) : rows.length
  }
  if (rows.length > s) {
    const start = (p - 1) * s
    rows = rows.slice(start, start + s)
    if (Array.isArray(payload)) {
      total = payload.length
    }
  }
  return { rows, total }
}
