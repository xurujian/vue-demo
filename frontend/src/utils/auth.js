/**
 * 登录态存储：商品后台（goods-admin）与交易系统（trade-server）各自独立登录，
 * token 分开存储、互不通用。
 */
export const GOODS_TOKEN_KEY = 'admin_goods_token'
export const TRADE_TOKEN_KEY = 'admin_trade_token'
export const USER_NAME_KEY = 'admin_user_name'
export const USER_ROLE_KEY = 'admin_user_role'

export function getGoodsToken() {
  return localStorage.getItem(GOODS_TOKEN_KEY) || ''
}

export function setGoodsToken(token) {
  localStorage.setItem(GOODS_TOKEN_KEY, token)
}

export function getTradeToken() {
  return localStorage.getItem(TRADE_TOKEN_KEY) || ''
}

export function setTradeToken(token) {
  localStorage.setItem(TRADE_TOKEN_KEY, token)
}

export function getUserName() {
  return localStorage.getItem(USER_NAME_KEY) || ''
}

export function setUserName(userName) {
  localStorage.setItem(USER_NAME_KEY, userName || '')
}

export function getRole() {
  return localStorage.getItem(USER_ROLE_KEY) || ''
}

export function setRole(role) {
  localStorage.setItem(USER_ROLE_KEY, role || '')
}

export function clearAuth() {
  localStorage.removeItem(GOODS_TOKEN_KEY)
  localStorage.removeItem(TRADE_TOKEN_KEY)
  localStorage.removeItem(USER_NAME_KEY)
  localStorage.removeItem(USER_ROLE_KEY)
  // 清理拆分前的旧登录态，避免升级后残留
  localStorage.removeItem('admin_token')
  localStorage.removeItem('admin_user_id')
}
