import { isNavigationFailure, NavigationFailureType } from 'vue-router'

/**
 * 路由被重复触发、或被更新的导航取消时，vue-router 会 reject Promise，属正常情况。
 * 若不捕获，浏览器控制台会出现未处理的 rejection，部分环境下还会伴随短暂卡顿。
 *
 * @param {unknown} err
 * @returns {boolean}
 */
export function isBenignNavigationFailure(err) {
  if (!isNavigationFailure(err)) {
    return false
  }
  return (
    isNavigationFailure(err, NavigationFailureType.duplicated) ||
    isNavigationFailure(err, NavigationFailureType.cancelled) ||
    isNavigationFailure(err, NavigationFailureType.aborted)
  )
}

/**
 * @param {import('vue-router').Router} router
 * @param {import('vue-router').RouteLocationRaw} to
 * @returns {Promise<import('vue-router').RouteLocationNormalizedLoaded|void|undefined>}
 */
export async function routerPushSafe(router, to) {
  try {
    return await router.push(to)
  } catch (err) {
    if (isBenignNavigationFailure(err)) {
      return undefined
    }
    console.warn('[router] push failed', err)
    return undefined
  }
}

/**
 * @param {import('vue-router').Router} router
 * @param {import('vue-router').RouteLocationRaw} to
 * @returns {Promise<import('vue-router').RouteLocationNormalizedLoaded|void|undefined>}
 */
export async function routerReplaceSafe(router, to) {
  try {
    return await router.replace(to)
  } catch (err) {
    if (isBenignNavigationFailure(err)) {
      return undefined
    }
    console.warn('[router] replace failed', err)
    return undefined
  }
}
