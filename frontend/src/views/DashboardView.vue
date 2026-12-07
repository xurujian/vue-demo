<script setup>
import { computed } from 'vue'
import { useUserStore } from '@/store/user'

const userStore = useUserStore()

const ROLE_TEXT = { ROOT: '超级管理员', ADMIN: '后台用户', USER: '普通用户' }
const roleText = computed(() => ROLE_TEXT[userStore.role] || userStore.role || '-')

const tokenPreview = computed(() => {
  if (!userStore.goodsToken) {
    return '无'
  }
  return userStore.goodsToken.length > 24 ? `${userStore.goodsToken.slice(0, 24)}...` : userStore.goodsToken
})

const apiList = [
  {
    method: 'POST',
    path: '/api/login',
    desc: '商品后台登录，签发独立 token（Redis 缓存 1 小时）',
    needToken: '否'
  },
  {
    method: 'POST',
    path: '/trade/login',
    desc: '交易系统登录，与商品后台登录态隔离',
    needToken: '否'
  },
  {
    method: 'GET',
    path: '/api/menu/tree',
    desc: '当前用户可见菜单树（按角色与授权过滤）',
    needToken: '是'
  },
  {
    method: 'GET',
    path: '/api/goods/list',
    desc: '商品列表（含下架商品，支持名称搜索）',
    needToken: '是'
  },
  {
    method: 'POST',
    path: '/api/goods/status',
    desc: '商品上架 / 下架切换',
    needToken: '是'
  },
  {
    method: 'POST',
    path: '/api/user/grant',
    desc: '超级管理员授予用户后台菜单权限',
    needToken: '是（ROOT）'
  },
  {
    method: 'POST',
    path: '/trade/order/create',
    desc: '下单：校验库存后原子扣减，生成订单与明细',
    needToken: '是'
  },
  {
    method: 'GET',
    path: '/trade/order/list',
    desc: '订单列表，含收货地址、商品明细与售后信息',
    needToken: '是'
  },
  {
    method: 'POST',
    path: '/trade/order/refund',
    desc: '申请仅退款 / 退货退款，成功后恢复库存',
    needToken: '是'
  },
  {
    method: 'GET',
    path: '/trade/address/list',
    desc: '我的收货地址（默认地址在前）',
    needToken: '是'
  }
]
</script>

<template>
  <div class="dashboard">
    <el-card shadow="never">
      <template #header>账号信息</template>
      <el-descriptions :column="1" border>
        <el-descriptions-item label="用户名">{{ userStore.displayName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ roleText }}</el-descriptions-item>
        <el-descriptions-item label="商品后台 Token">{{ tokenPreview }}</el-descriptions-item>
        <el-descriptions-item label="登录状态">
          <el-tag type="success">已登录</el-tag>
        </el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never" class="api-card">
      <template #header>后端接口对照</template>
      <el-table :data="apiList" border stripe>
        <el-table-column prop="method" label="方法" width="90">
          <template #default="{ row }">
            <el-tag :type="row.method === 'POST' ? 'warning' : 'success'">{{ row.method }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="path" label="路径" width="200" />
        <el-table-column prop="desc" label="说明" />
        <el-table-column prop="needToken" label="携带 token" width="100" />
      </el-table>
      <p class="tip">
        所有请求由 axios 拦截器自动在请求头携带 token，登录过期（401/403）时自动跳回登录页。
      </p>
    </el-card>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.api-card .tip {
  margin: 12px 0 0;
  font-size: 13px;
  color: #909399;
}
</style>
