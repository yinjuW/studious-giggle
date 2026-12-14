/**
 * 管理端「必须重新登录」类错误标记。
 * 全局 app.config.errorHandler 仅当错误对象携带此标记时才会清空登录态并跳转登录，
 * 避免普通渲染/异步竞态异常误踢用户（见 main.js）。
 */
export const FLIGHT_ADMIN_FATAL_REAUTH = '__FLIGHT_ADMIN_FATAL_REAUTH__'

/**
 * 构造一个会被全局错误处理识别为「需回登录」的错误（请仅在确无恢复手段时使用）。
 *
 * @param {string} [message] 控制台与日志用说明
 * @returns {Error}
 */
export function createAdminFatalReauthError(message = '管理端会话失效，请重新登录') {
  const err = new Error(message)
  err[FLIGHT_ADMIN_FATAL_REAUTH] = true
  return err
}

/**
 * @param {unknown} err
 * @returns {boolean}
 */
export function isAdminFatalReauthError(err) {
  return Boolean(err && typeof err === 'object' && err[FLIGHT_ADMIN_FATAL_REAUTH])
}
