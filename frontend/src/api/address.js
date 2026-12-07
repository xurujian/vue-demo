import { tradeRequest } from '@/utils/request'

/**
 * 我的收货地址列表：GET /address/list（默认地址在前）
 */
export function fetchAddressList() {
  return tradeRequest.get('/address/list')
}

/**
 * 新增 / 修改收货地址：POST /address/save
 * 请求体 { id?, receiverName, receiverPhone, receiverAddress, isDefault }
 */
export function saveAddress(data) {
  return tradeRequest.post('/address/save', data)
}

/**
 * 删除收货地址：POST /address/delete?id=
 */
export function deleteAddress(id) {
  return tradeRequest.post('/address/delete', null, { params: { id } })
}
