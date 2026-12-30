import { goodsRequest } from '@/utils/request'

export function fetchOperationLogs(params = {}) {
  return goodsRequest.get('/operation-log/list', { params })
}
