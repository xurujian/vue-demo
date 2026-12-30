import { goodsRequest, tradeRequest } from '@/utils/request'

/**
 * 商品列表（含下架商品）：GET /goods/list?keyword=（goods-admin 商品后台）
 */
export function fetchGoodsList(keyword) {
  return goodsRequest.get('/goods/list', { params: { keyword } })
}

/**
 * 已上架商品（下单页展示）：GET /goods/onSale（trade-server 交易系统只读接口）
 */
export function fetchOnSaleGoods(params = {}) {
  return tradeRequest.get('/goods/onSale', { params })
}

/**
 * 上架新商品：POST /goods/add（goods-admin）
 * 请求体 { goodsName, description, price, stock, images: ['/uploads/...'] }
 */
export function addGoods(data) {
  return goodsRequest.post('/goods/add', data)
}

/**
 * 修改商品：POST /goods/update（goods-admin）
 * 请求体 { id, goodsName, description, price, stock, images: ['/uploads/...'] }
 */
export function updateGoods(data) {
  return goodsRequest.post('/goods/update', data)
}

/**
 * 上架 / 下架：POST /goods/status（goods-admin）
 * 请求体 { id, status }，status：1-上架 0-下架
 */
export function updateGoodsStatus(data) {
  return goodsRequest.post('/goods/status', data)
}

/**
 * 删除商品：POST /goods/delete?id=（goods-admin）
 */
export function deleteGoods(id) {
  return goodsRequest.post('/goods/delete', null, { params: { id } })
}
