import { goodsRequest, tradeRequest } from '@/utils/request'

/**
 * 商品后台登录：POST /login（goods-admin，8080）
 * 请求体 { username, password }
 * 返回 { token, userId, username, nickname }
 */
export function sendRegisterEmailCode(data) {
  return goodsRequest.post('/register/send-email-code', data)
}

export function sendPasswordResetCode(data) {
  return goodsRequest.post('/password/reset/send-code', data)
}

export function confirmPasswordReset(data) {
  return goodsRequest.post('/password/reset/confirm', data)
}

export function registerGoods(data) {
  return goodsRequest.post('/register', data)
}

export function loginGoods(data) {
  return goodsRequest.post('/login', data)
}

/**
 * 交易系统登录：POST /login（trade-server，8081）
 * 请求体 { username, password }
 * 返回 { token, userId, username, nickname }
 */
export function loginTrade(data) {
  return tradeRequest.post('/login', data)
}

/**
 * 商品后台退出：后端删除 Redis 中的商品后台登录态
 */
export function logoutGoods() {
  return goodsRequest.post('/logout')
}

/**
 * 交易系统退出：后端删除 Redis 中的交易系统登录态
 */
export function logoutTrade() {
  return tradeRequest.post('/logout')
}
