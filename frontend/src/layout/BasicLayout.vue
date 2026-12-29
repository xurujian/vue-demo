<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import * as Icons from '@element-plus/icons-vue'
import { fetchMenuTree } from '@/api/menu'
import { useUserStore } from '@/store/user'
import ServiceChatDialog from '@/components/ServiceChatDialog.vue'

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
      { id: 2, menuName: '用户管理', path: '/system/user', icon: 'User', children: [] }
    ]
  }
]

const menus = ref([])
const serviceVisible = ref(false)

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
    <el-aside width="220px" class="layout-aside">
      <div class="brand">Admin 后台管理</div>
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
  background-color: #409eff;
}

.layout-body {
  min-width: 0;
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #ffffff;
  box-shadow: 0 1px 4px rgba(0, 21, 41, 0.08);
  z-index: 10;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.layout-main {
  background-color: #f5f7fa;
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
