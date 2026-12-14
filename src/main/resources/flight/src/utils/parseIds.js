/**
 * Vue Router 的 `query` / `params` 可能是 `string | string[]`，统一成单个字符串再交给 {@link parsePositiveIntId}。
 *
 * @param {unknown} q
 * @returns {string}
 */
export function routeQuerySingle(q) {
  if (q == null || q === '') return ''
  return Array.isArray(q) ? String(q[0] ?? '').trim() : String(q).trim()
}

/**
 * 解析表单或路由中的正整数主键（订单、航班、乘客等）。
 * 避免 `parseInt` / `Number` 得到 `NaN` 后 `JSON.stringify` 成 `null`，触发后端 `@Valid` 与路径变量解析失败并落入通用 500。
 *
 * @param {unknown} raw
 * @returns {number | null}
 */
export function parsePositiveIntId(raw) {
  if (raw == null || raw === '') return null
  const s = String(raw).trim()
  if (s === '') return null
  const n = parseInt(s, 10)
  if (!Number.isFinite(n) || n < 1) return null
  return n
}

/**
 * 列表筛选：空为 `undefined`（不传参）；有内容但非正整数时返回 `undefined`，避免把 NaN/非法串交给后端。
 *
 * @param {unknown} raw
 * @returns {number | undefined}
 */
export function optionalPositiveIntParam(raw) {
  const n = parsePositiveIntId(raw)
  return n === null ? undefined : n
}

/**
 * 管理端分页 page/size，避免 `Number('')` 为 0 或 NaN。
 *
 * @param {unknown} pageRaw
 * @param {unknown} sizeRaw
 * @param {number} [defaultSize=20]
 * @returns {{ page: number, size: number }}
 */
export function adminListPageSize(pageRaw, sizeRaw, defaultSize = 20) {
  const p = parsePositiveIntId(pageRaw)
  const s = parsePositiveIntId(sizeRaw)
  const d = parsePositiveIntId(defaultSize) ?? 20
  return { page: p ?? 1, size: s ?? d }
}
