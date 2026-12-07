import { defineStore } from 'pinia'
import { loginGoods, loginTrade, logoutGoods, logoutTrade } from '@/api/auth'
import {
  clearAuth,
  getGoodsToken,
  getRole,
  getTradeToken,
  getUserName,
  setGoodsToken,
  setRole,
  setTradeToken,
  setUserName
} from '@/utils/auth'

export const useUserStore = defineStore('user', {
  state: () => ({
    // 商品后台（goods-admin）登录态
    goodsToken: getGoodsToken(),
    // 交易系统（trade-server）登录态
    tradeToken: getTradeToken(),
    username: getUserName(),
    // ROOT-超级管理员 ADMIN-后台用户 USER-普通用户
    role: getRole()
  }),
  getters: {
    // 两个系统都登录后才视为完整登录态
    isLoggedIn: (state) => Boolean(state.goodsToken && state.tradeToken),
    displayName: (state) => state.username || '',
    isRoot: (state) => state.role === 'ROOT',
    // 普通用户只看下单相关页面
    isOrderOnly: (state) => state.role === 'USER'
  },
  actions: {
    async login(form) {
      // 两个系统各自独立登录：一次提交分别向商品后台和交易系统换取各自的 token
      const [goodsRes, tradeRes] = await Promise.all([loginGoods(form), loginTrade(form)])
      this.goodsToken = goodsRes.data.token
      this.tradeToken = tradeRes.data.token
      this.username = tradeRes.data.nickname || tradeRes.data.username || goodsRes.data.nickname || ''
      // 角色以商品后台为准，交易系统兜底
      this.role = goodsRes.data.role || tradeRes.data.role || 'USER'
      setGoodsToken(this.goodsToken)
      setTradeToken(this.tradeToken)
      setUserName(this.username)
      setRole(this.role)
    },
    async logout() {
      // 两个系统各自注销登录态；任一失败不影响本地清理
      try {
        await Promise.all([
          logoutGoods().catch(() => {}),
          logoutTrade().catch(() => {})
        ])
      } finally {
        this.reset()
      }
    },
    reset() {
      this.goodsToken = ''
      this.tradeToken = ''
      this.username = ''
      this.role = ''
      clearAuth()
    }
  }
})
