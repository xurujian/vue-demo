import { goodsRequest } from '@/utils/request'

/**
 * 上传商品图片：POST /file/upload（multipart/form-data，字段名 file，goods-admin）
 * 返回 { code, msg, data: '/uploads/goods/...' }
 */
export function uploadGoodsImage(file) {
  const formData = new FormData()
  formData.append('file', file)
  return goodsRequest.post('/file/upload', formData, { timeout: 60000 })
}
