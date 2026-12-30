import { createRouter, createWebHistory } from 'vue-router'
import { getGoodsToken, getRole, getTradeToken } from '@/utils/auth'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { public: true, title: '登录' }
  },
  {
    path: '/',
    component: () => import('@/layout/BasicLayout.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/DashboardView.vue'),
        meta: { title: '首页' }
      },
      {
        path: 'goods/list',
        name: 'goods-list',
        component: () => import('@/views/goods/GoodsListView.vue'),
        meta: { title: '商品列表' }
      },
      {
        path: 'jiping/jiping',
        name: 'jiping-jiping',
        component: () => import('@/views/jiping/jiping.vue'),
        meta: { title: '抓鬼试炼' }
      },
      {
        path: 'game/stick-fight',
        name: 'stick-fight',
        component: () => import('@/views/game/StickFightView.vue'),
        meta: { title: '火柴人格斗' }
      },
      {
        path: 'game/snake',
        name: 'snake-game',
        component: () => import('@/views/game/SnakeView.vue'),
        meta: { title: '贪吃蛇' }
      },
      {
        path: 'game/tetris',
        name: 'tetris-game',
        component: () => import('@/views/game/TetrisView.vue'),
        meta: { title: '俄罗斯方块' }
      },
      {
        path: 'game/minesweeper',
        name: 'minesweeper-game',
        component: () => import('@/views/game/MinesweeperView.vue'),
        meta: { title: '扫雷' }
      },
      {
        path: 'game/xiangqi',
        name: 'xiangqi-game',
        component: () => import('@/views/game/XiangqiView.vue'),
        meta: { title: '象棋对局' }
      },
      {
        path: 'goods/publish',
        name: 'goods-publish',
        component: () => import('@/views/goods/GoodsPublishView.vue'),
        meta: { title: '商品上架' }
      },
      {
        path: 'order/create',
        name: 'order-create',
        component: () => import('@/views/order/OrderCreateView.vue'),
        meta: { title: '订单下单' }
      },
      {
        path: 'order/list',
        name: 'order-list',
        component: () => import('@/views/order/OrderListView.vue'),
        meta: { title: '订单列表' }
      },
      {
        path: 'order/address',
        name: 'order-address',
        component: () => import('@/views/order/AddressView.vue'),
        meta: { title: '收货地址' }
      },
      {
        // 顾客咨询页：进入即可提问，AI 自动回复
        path: 'service/consult',
        name: 'service-consult',
        component: () => import('@/views/service/ServiceConsultView.vue'),
        meta: { title: '客服管理' }
      },
      {
        // 后台人工客服工作台：处理转人工会话
        path: 'service/workbench',
        name: 'service-workbench',
        component: () => import('@/views/service/ServiceManageView.vue'),
        meta: { title: '客服工作台' }
      },
      {
        // 兼容旧客服工作台地址
        path: 'service/manage',
        redirect: '/service/workbench'
      },
      {
        path: 'system/user',
        name: 'system-user',
        component: () => import('@/views/system/UserManageView.vue'),
        meta: { title: '用户管理' }
      },
      {
        path: 'system/operation-log',
        name: 'operation-log',
        component: () => import('@/views/system/OperationLogView.vue'),
        meta: { title: '操作日志' }
      }
    ]
  },
  {
    // 兼容旧的账户管理地址
    path: '/users',
    redirect: '/system/user'
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 交易系统路由（下单/订单/地址）需要交易系统登录态，其余页面需要商品后台登录态
const TRADE_ROUTE_PREFIX = '/order/'
// 普通用户（USER）只允许访问下单相关页面和客服咨询页
const ORDER_ONLY_PATHS = new Set(['/order/create', '/order/list', '/order/address', '/service/consult', '/jiping/jiping', '/game/stick-fight', '/game/snake', '/game/tetris', '/game/minesweeper', '/game/xiangqi'])

// 路由守卫：对应系统未登录时跳转登录页，两个系统都已登录访问登录页则回首页
router.beforeEach((to) => {
  const needTrade = to.path.startsWith(TRADE_ROUTE_PREFIX)
  const token = needTrade ? getTradeToken() : getGoodsToken()
  if (!to.meta.public && !token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && getGoodsToken() && getTradeToken()) {
    // 已登录访问登录页：按角色回各自首页
    return { path: getRole() === 'USER' ? '/order/create' : '/dashboard' }
  }
  // 普通用户只能看下单相关页面与客服咨询页
  if (!to.meta.public && getRole() === 'USER' && !ORDER_ONLY_PATHS.has(to.path)) {
    return { path: '/order/create' }
  }
  const pageTitle = typeof to.meta.title === 'string' ? to.meta.title : ''
  document.title = pageTitle ? `${pageTitle} - 交易系统` : '交易系统'
})

export default router
