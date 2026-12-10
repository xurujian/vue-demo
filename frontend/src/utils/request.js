import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearAuth, getGoodsToken, getTradeToken } from '@/utils/auth'

/**
 * 创建指向指定后端的请求实例：
 * - goodsRequest -> 商品后台 goods-admin（/api 代理，8080）
 * - tradeRequest -> 交易系统 trade-server（/trade 代理，8081）
 * 两个系统独立登录，各自携带自己的 token 请求头。
 */
function createRequest(baseURL, tokenGetter) {
  const instance = axios.create({
    baseURL,
    timeout: 10000
  })

  // 请求拦截器：自动携带该后端签名认可的 token 请求头
  instance.interceptors.request.use((config) => {
    const token = tokenGetter()
    if (token) {
      config.headers.token = token
    }
    return config
  })

  // 响应拦截器：统一处理 Result 结构 { code, msg, data }
  instance.interceptors.response.use(
    (response) => {
      const res = response.data
      if (res.code !== 200) {
        // silent：轮询类请求失败不弹提示，避免刷屏
        if (!response.config.silent) {
          ElMessage.error(res.msg || '请求失败')
        }
        return Promise.reject(new Error(res.msg || '请求失败'))
      }
      return res
    },
    async (error) => {
      const status = error.response?.status
      // Spring Security 未认证时返回 401/403，清理本地登录态并回到登录页
      if (status === 401 || status === 403) {
        ElMessage.error('登录状态已失效，请重新登录')
        clearAuth()
        // 动态导入，避免与 store、router 产生循环依赖
        const { default: router } = await import('@/router')
        router.replace('/login')
      } else if (!error.config?.silent) {
        ElMessage.error(error.response?.data?.msg || error.message || '网络异常')
      }
      return Promise.reject(error)
    }
  )

  return instance
}

/** 商品后台请求实例（goods-admin） */
export const goodsRequest = createRequest('/api', getGoodsToken)

/** 交易系统请求实例（trade-server） */
export const tradeRequest = createRequest('/trade', getTradeToken)

export default goodsRequest
