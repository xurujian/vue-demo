/**
 * 图片地址处理工具
 */

/**
 * 把后端返回的相对地址（/uploads/...）转换为前端可访问地址
 * 开发环境统一走 Vite 的 /api 代理
 */
export function resolveImageUrl(path) {
  if (!path) {
    return ''
  }
  if (/^(https?:)?\/\//i.test(path) || path.startsWith('data:') || path.startsWith('blob:')) {
    return path
  }
  const normalized = path.startsWith('/') ? path : `/${path}`
  return normalized.startsWith('/api/') ? normalized : `/api${normalized}`
}

/**
 * 兼容后端返回数组或 JSON 字符串两种形式的图片列表
 */
export function toImageList(images) {
  if (Array.isArray(images)) {
    return images.filter(Boolean)
  }
  if (typeof images === 'string' && images.trim()) {
    try {
      const parsed = JSON.parse(images)
      return Array.isArray(parsed) ? parsed.filter(Boolean) : []
    } catch {
      return images
        .split(',')
        .map((item) => item.trim())
        .filter(Boolean)
    }
  }
  return []
}

/**
 * 取商品封面图（列表第一张）
 */
export function coverImage(images) {
  const list = toImageList(images)
  return list.length ? list[0] : ''
}
