import { tradeRequest } from '@/utils/request'

/**
 * 下单：POST /order/create（trade-server）
 * 请求体 { items: [{ goodsId, quantity }], addressId }
 */
export function createOrder(data) {
  return tradeRequest.post('/order/create', data)
}

/**
 * 订单列表：GET /order/list（含收货地址与商品明细）
 */
export function fetchOrderList(params = {}) {
  return tradeRequest.get('/order/list', { params })
}

/**
 * 发起支付宝沙箱支付：POST /order/pay/{id}
 * 返回 { payHtml } 自动提交的支付表单
 */
export function createAlipayPayment(orderId) {
  return tradeRequest.post(`/order/pay/${orderId}`)
}

/**
 * 查询并同步支付状态：GET /order/pay/status/{id}
 */
export function fetchPayStatus(orderId) {
  return tradeRequest.get(`/order/pay/status/${orderId}`)
}

/**
 * 申请仅退款：POST /order/refund
 * 请求体 { orderId, reason }
 */
export function refundOrder(data) {
  return tradeRequest.post('/order/refund', data)
}

/**
 * 申请退货退款：POST /order/return
 * 请求体 { orderId, reason }
 */
export function returnOrder(data) {
  return tradeRequest.post('/order/return', data)
}
