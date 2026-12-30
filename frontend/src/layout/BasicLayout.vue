<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as Icons from '@element-plus/icons-vue'
import { fetchMenuTree } from '@/api/menu'
import { useUserStore } from '@/store/user'
import ServiceChatDialog from '@/components/ServiceChatDialog.vue'
import { fetchAddressList } from '@/api/address'
import { createOrder } from '@/api/order'
import { clearCart, loadCart, saveCart } from '@/utils/cart'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

// 后端菜单接口不可用时的兜底菜单（普通用户只看下单相关）
const orderOnlyMenus = [
  {
    id: 7,
    menuName: '订单管理',
    path: '/order',
    icon: 'Document',
    children: [
      { id: 14, menuName: '订单下单', path: '/order/create', icon: 'ShoppingCart', children: [] },
      { id: 8, menuName: '订单列表', path: '/order/list', icon: 'Tickets', children: [] },
      { id: 15, menuName: '收货地址', path: '/order/address', icon: 'Location', children: [] }
    ]
  }
]

const defaultMenus = [
  { id: 12, menuName: '首页', path: '/dashboard', icon: 'HomeFilled', children: [] },
  {
    id: 5,
    menuName: '商品管理',
    path: '/goods',
    icon: 'Goods',
    children: [
      { id: 6, menuName: '商品列表', path: '/goods/list', icon: 'List', children: [] },
      { id: 13, menuName: '商品上架', path: '/goods/publish', icon: 'Plus', children: [] }
    ]
  },
  {
    id: 7,
    menuName: '订单管理',
    path: '/order',
    icon: 'Document',
    children: [
      { id: 14, menuName: '订单下单', path: '/order/create', icon: 'ShoppingCart', children: [] },
      { id: 8, menuName: '订单列表', path: '/order/list', icon: 'Tickets', children: [] },
      { id: 15, menuName: '收货地址', path: '/order/address', icon: 'Location', children: [] }
    ]
  },
  {
    id: 20,
    menuName: '休闲游戏',
    path: '/jiping',
    icon: 'MagicStick',
    children: [
      { id: 21, menuName: '抓鬼试炼', path: '/jiping/jiping', icon: 'Aim', children: [] },
      { id: 22, menuName: '火柴人格斗', path: '/game/stick-fight', icon: 'Lightning', children: [] },
      { id: 23, menuName: '贪吃蛇', path: '/game/snake', icon: 'ForkSpoon', children: [] },
      { id: 24, menuName: '俄罗斯方块', path: '/game/tetris', icon: 'Grid', children: [] },
      { id: 25, menuName: '扫雷', path: '/game/minesweeper', icon: 'Bell', children: [] },
      { id: 26, menuName: '象棋对局', path: '/game/xiangqi', icon: 'MagicStick', children: [] }
    ]
  },
  {
    id: 16,
    menuName: '客服管理',
    path: '/service/manage',
    icon: 'Service',
    children: []
  },
  {
    id: 1,
    menuName: '系统管理',
    path: '/system',
    icon: 'Setting',
    children: [
      { id: 2, menuName: '用户管理', path: '/system/user', icon: 'User', children: [] },
      { id: 27, menuName: '操作日志', path: '/system/operation-log', icon: 'Document', children: [] }
    ]
  }
]

const menus = ref([])
const serviceVisible = ref(false)
const cartVisible = ref(false)
const cartItems = ref(loadCart())
const cartAddressList = ref([])
const cartAddressId = ref(null)
const cartSubmitting = ref(false)

const cartCount = computed(() => cartItems.value.reduce((sum, item) => sum + Number(item.quantity || 0), 0))
const cartAmount = computed(() => cartItems.value.reduce((sum, item) => sum + Number(item.price || 0) * Number(item.quantity || 0), 0))

function refreshCart() {
  cartItems.value = loadCart()
}

function updateCartQuantity(item, quantity) {
  item.quantity = Math.max(1, Math.min(Number(item.stock) || 1, Number(quantity) || 1))
  saveCart(cartItems.value)
}

function removeCartItem(goodsId) {
  cartItems.value = cartItems.value.filter((item) => item.goodsId !== goodsId)
  saveCart(cartItems.value)
}

async function clearCartItems() {
  if (!cartItems.value.length) return
  try {
    await ElMessageBox.confirm('确定清空购物车吗？', '提示', {
      confirmButtonText: '清空',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }
  clearCart()
  cartItems.value = []
  ElMessage.success('购物车已清空')
}

async function openCart() {
  refreshCart()
  cartVisible.value = true
  try {
    const res = await fetchAddressList()
    cartAddressList.value = res.data || []
    const defaultAddress = cartAddressList.value.find((item) => item.isDefault === 1)
    const target = defaultAddress || cartAddressList.value[0]
    if (!cartAddressList.value.some((item) => item.id === cartAddressId.value)) {
      cartAddressId.value = target?.id || null
    }
  } catch {
    cartAddressList.value = []
  }
}

async function submitCart() {
  if (!cartItems.value.length) {
    ElMessage.warning('购物车为空')
    return
  }
  if (!cartAddressId.value) {
    ElMessage.warning('请先选择收货地址')
    return
  }

  const invalid = cartItems.value.find((item) => item.quantity > item.stock)
  if (invalid) {
    ElMessage.warning(`【${invalid.goodsName}】库存不足，请调整数量`)
    return
  }

  cartSubmitting.value = true
  try {
    await createOrder({
      items: cartItems.value.map((item) => ({ goodsId: item.goodsId, quantity: item.quantity })),
      addressId: cartAddressId.value
    })
    clearCart()
    cartItems.value = []
    cartVisible.value = false
    ElMessage.success('下单成功，购物车已清空')
    router.push('/order/list')
  } finally {
    cartSubmitting.value = false
  }
}

const pageTitle = computed(() => route.meta.title || '')

// 面包屑：一级菜单名 / 当前页面名
const breadcrumb = computed(() => {
  for (const menu of menus.value) {
    const child = (menu.children || []).find((item) => item.path === route.path)
    if (child) {
      return [menu.menuName, child.menuName]
    }
    if (menu.path === route.path) {
      return [menu.menuName]
    }
  }
  return [pageTitle.value]
})

function iconOf(name) {
  return (name && Icons[name]) || Icons.Menu
}

onMounted(async () => {
  window.addEventListener('xvexi-cart-change', refreshCart)
  // 只有超级管理员有完整菜单兜底；其余角色始终不含商品管理/系统管理
  const fallbackMenus = userStore.isRoot ? defaultMenus : orderOnlyMenus
  try {
    const res = await fetchMenuTree()
    menus.value = res.data && res.data.length ? res.data : fallbackMenus
  } catch {
    // 菜单接口异常时使用兜底菜单，保证导航可用
    menus.value = fallbackMenus
  }
})

onBeforeUnmount(() => {
  window.removeEventListener('xvexi-cart-change', refreshCart)
})

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定退出登录吗？', '提示', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }

  await userStore.logout()
  ElMessage.success('已退出登录')
  router.replace('/login')
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="200px" class="layout-aside">
      <div class="brand">交易系统</div>
      <el-menu
        :default-active="route.path"
        router
        unique-opened
        class="layout-menu"
        background-color="#001529"
        text-color="rgba(255, 255, 255, 0.72)"
        active-text-color="#ffffff"
      >
        <template v-for="menu in menus" :key="menu.id">
          <el-sub-menu v-if="menu.children && menu.children.length" :index="menu.path">
            <template #title>
              <el-icon><component :is="iconOf(menu.icon)" /></el-icon>
              <span>{{ menu.menuName }}</span>
            </template>
            <el-menu-item v-for="child in menu.children" :key="child.id" :index="child.path">
              <el-icon><component :is="iconOf(child.icon)" /></el-icon>
              <span>{{ child.menuName }}</span>
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="menu.path">
            <el-icon><component :is="iconOf(menu.icon)" /></el-icon>
            <span>{{ menu.menuName }}</span>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>

    <el-container class="layout-body">
      <el-header class="layout-header">
        <div class="header-left">
          <el-breadcrumb separator="/">
            <el-breadcrumb-item v-for="(item, index) in breadcrumb" :key="index">{{ item }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <el-badge v-if="userStore.isOrderOnly" :value="cartCount" :hidden="cartCount === 0" class="cart-badge">
            <el-button type="warning" plain @click="openCart">
              <el-icon><component :is="iconOf('ShoppingCart')" /></el-icon>
              购物车
            </el-button>
          </el-badge>
          <el-tag effect="plain">用户：{{ userStore.displayName }}</el-tag>
          <el-button type="danger" plain @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>

      <el-main class="layout-main">
        <router-view />
      </el-main>
    </el-container>

    <!-- 全局客服入口：所有登录用户都可在右下角咨询客服 -->
    <el-button class="service-btn" type="primary" round @click="serviceVisible = true">
      <el-icon><component :is="iconOf('Service')" /></el-icon>
      <span>在线客服</span>
    </el-button>
    <ServiceChatDialog v-model="serviceVisible" />

    <el-drawer
      v-model="cartVisible"
      title="购物车"
      size="430px"
      :with-header="true"
    >
      <div v-if="cartItems.length" class="cart-drawer">
        <div v-for="item in cartItems" :key="item.goodsId" class="cart-row">
          <div class="cart-info">
            <strong>{{ item.goodsName }}</strong>
            <span>￥{{ Number(item.price).toFixed(2) }}</span>
          </div>
          <el-input-number
            :model-value="item.quantity"
            :min="1"
            :max="item.stock"
            size="small"
            controls-position="right"
            @change="(quantity) => updateCartQuantity(item, quantity)"
          />
          <el-button link type="danger" @click="removeCartItem(item.goodsId)">删除</el-button>
        </div>

        <div class="cart-address">
          <span>收货地址</span>
          <el-select v-model="cartAddressId" placeholder="请选择收货地址" style="width: 100%">
            <el-option
              v-for="address in cartAddressList"
              :key="address.id"
              :value="address.id"
              :label="`${address.receiverName} ${address.receiverPhone} ${address.receiverAddress}`"
            />
          </el-select>
        </div>

        <div class="cart-summary">
          <div>共 <b>{{ cartCount }}</b> 件</div>
          <div>合计 <strong>￥{{ cartAmount.toFixed(2) }}</strong></div>
        </div>
        <div class="cart-actions">
          <el-button @click="clearCartItems">清空购物车</el-button>
          <el-button type="primary" :loading="cartSubmitting" @click="submitCart">统一下单</el-button>
        </div>
      </div>
      <el-empty v-else description="购物车为空" :image-size="80" />
    </el-drawer>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100%;
}

.layout-aside {
  display: flex;
  flex-direction: column;
  background-color: #001529;
  overflow: hidden;
}

.brand {
  height: 60px;
  line-height: 60px;
  padding: 0 20px;
  font-size: 17px;
  font-weight: 600;
  color: #ffffff;
  white-space: nowrap;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.layout-menu {
  flex: 1;
  border-right: none;
  overflow-y: auto;
}

.layout-menu :deep(.el-menu) {
  background-color: #000c17;
}

.layout-menu :deep(.el-menu-item.is-active) {
  margin: 4px 8px;
  width: calc(100% - 16px);
  border-radius: 6px;
  background-color: #409eff;
}

.layout-body {
  min-width: 0;
}

.layout-header {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #ffffff;
  padding: 0 20px;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.08);
  z-index: 10;
}

.cart-badge { margin-right: 2px; }
.cart-drawer { display: flex; flex-direction: column; min-height: 100%; }
.cart-row { display: grid; grid-template-columns: 1fr 110px 48px; align-items: center; gap: 8px; padding: 12px 0; border-bottom: 1px solid #ebeef5; }
.cart-info { min-width: 0; display: flex; flex-direction: column; gap: 5px; }
.cart-info strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cart-info span { color: #f56c6c; }
.cart-address { display: grid; gap: 8px; margin-top: 16px; }
.cart-address > span { font-size: 14px; color: #606266; }
.cart-summary { display: flex; align-items: center; justify-content: space-between; margin-top: auto; padding: 18px 0 12px; color: #606266; }
.cart-summary strong { color: #f56c6c; font-size: 20px; }
.cart-actions { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

@media (max-width: 900px) {
  .layout-aside { width: 72px !important; }
  .brand { padding: 0; text-align: center; font-size: 0; }
  .brand::after { content: 'XV'; font-size: 15px; }
  .layout-menu :deep(.el-sub-menu__title span),
  .layout-menu :deep(.el-menu-item span) { display: none; }
  .layout-menu :deep(.el-sub-menu__title),
  .layout-menu :deep(.el-menu-item) { justify-content: center; padding: 0 !important; }
  .layout-main { padding: 12px; }
  .header-right { gap: 6px; }
  .header-right .el-tag { display: none; }
}

@media (max-width: 560px) {
  .layout-header { height: 56px !important; padding: 0 10px; }
  .layout-main { padding: 8px; }
  .cart-badge :deep(.el-button) { width: 38px; padding: 8px; }
  .cart-badge :deep(.el-button span) { display: none; }
  .cart-row { grid-template-columns: 1fr 96px 44px; }
}

:deep(.el-drawer) { max-width: 100vw; }

.layout-main {
  background: linear-gradient(180deg, #f7f8fa 0%, #f2f4f7 100%);
  padding: 20px;
  overflow-y: auto;
}

.service-btn {
  position: fixed;
  right: 28px;
  bottom: 28px;
  z-index: 1000;
  box-shadow: 0 4px 12px rgba(64, 158, 255, 0.35);
}

.service-btn .el-icon {
  margin-right: 4px;
}
</style>
