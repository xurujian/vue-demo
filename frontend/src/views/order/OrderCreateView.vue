<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElNotification } from 'element-plus'
import { fetchOnSaleGoods } from '@/api/goods'
import { createOrder } from '@/api/order'
import { fetchAddressList } from '@/api/address'
import { resolveImageUrl, toImageList } from '@/utils/image'
import { addToCart, clearCart } from '@/utils/cart'

const router = useRouter()

const loading = ref(false)
const submitting = ref(false)
const goodsList = ref([])
const tableRef = ref()
// 勾选的商品参与批量下单
const selectedGoods = ref([])
// 商品 id -> 购买数量
const quantities = reactive({})

// 收货地址
const addressList = ref([])
const addressLoading = ref(false)
const selectedAddressId = ref(null)

const selectedIds = computed(() => new Set(selectedGoods.value.map((goods) => goods.id)))

// 实际下单数量：输入框被清空时按 1 件提交，校验与提交使用同一口径
function submitQuantity(goods) {
  return quantities[goods.id] || 1
}

const totalQuantity = computed(() =>
  selectedGoods.value.reduce((sum, goods) => sum + submitQuantity(goods), 0)
)

const totalAmount = computed(() =>
  selectedGoods.value.reduce((sum, goods) => sum + Number(goods.price) * submitQuantity(goods), 0)
)

// 勾选行中购买数量超出库存的商品，用于实时提醒与提交拦截
const overStockGoods = computed(() => selectedGoods.value.filter(isOverStock))

function isOverStock(goods) {
  return selectedIds.value.has(goods.id) && submitQuantity(goods) > (Number(goods.stock) || 0)
}

async function loadGoods() {
  loading.value = true
  try {
    const res = await fetchOnSaleGoods()
    goodsList.value = res.data || []
    goodsList.value.forEach((goods) => {
      if (quantities[goods.id] === undefined) {
        quantities[goods.id] = 1
      }
    })
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

async function loadAddresses() {
  addressLoading.value = true
  try {
    const res = await fetchAddressList()
    addressList.value = res.data || []
    const defaultAddress = addressList.value.find((item) => item.isDefault === 1)
    const target = defaultAddress || addressList.value[0]
    // 已选地址被删除时回退到默认地址
    if (!addressList.value.some((item) => item.id === selectedAddressId.value)) {
      selectedAddressId.value = target ? target.id : null
    }
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    addressLoading.value = false
  }
}

function handleSelectionChange(rows) {
  selectedGoods.value = rows
}

function handleAddToCart(goods) {
  if (goods.stock <= 0) {
    ElMessage.warning('该商品已售罄')
    return
  }
  addToCart(goods, submitQuantity(goods))
  ElMessage.success(`已加入购物车：${goods.goodsName}`)
}

// 取消全部勾选并恢复默认数量
function clearSelection() {
  tableRef.value?.clearSelection()
  goodsList.value.forEach((goods) => {
    quantities[goods.id] = 1
  })
}

async function handleSubmit() {
  if (selectedGoods.value.length === 0) {
    ElMessage.warning('请先勾选要购买的商品')
    return
  }

  // 勾选商品中存在库存数量不足的直接阻断，不发起下单请求；后端仍会做一次最终校验
  if (overStockGoods.value.length) {
    const detail = overStockGoods.value
      .map((goods) => `【${goods.goodsName}】当前库存 ${goods.stock} 件，下单 ${submitQuantity(goods)} 件`)
      .join('、')
    ElMessage.warning(`库存数量不足，${detail}，请调整后重试`)
    return
  }

  const address = addressList.value.find((item) => item.id === selectedAddressId.value)
  if (!address) {
    ElMessage.warning('请先选择收货地址，没有地址可先到「收货地址」页面新增')
    return
  }

  const items = selectedGoods.value.map((goods) => ({
    goodsId: goods.id,
    quantity: submitQuantity(goods)
  }))

  submitting.value = true
  try {
    const res = await createOrder({ items, addressId: address.id })
    clearCart()
    ElNotification.success({
      title: '下单成功',
      message: `订单号：${res.data.orderNo}，订单金额：￥${Number(res.data.totalAmount).toFixed(2)}`,
      duration: 5000
    })
    router.push('/order/list')
  } catch {
    // 业务错误已由请求拦截器提示，失败后刷新商品库存
    await loadGoods()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadGoods()
  loadAddresses()
})
</script>

<template>
  <div class="order-create">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>订单下单</span>
          <div class="header-actions">
            <span class="header-tip">勾选商品即可批量下单</span>
            <el-button link type="primary" @click="loadGoods">刷新商品</el-button>
          </div>
        </div>
      </template>

      <el-table
        ref="tableRef"
        v-loading="loading"
        :data="goodsList"
        border
        stripe
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="45" :selectable="(row) => row.stock > 0" />
        <el-table-column label="商品图片" width="130">
          <template #default="{ row }">
            <el-carousel
              v-if="toImageList(row.images).length > 1"
              class="goods-carousel"
              height="84px"
              :interval="3000"
              indicator-position="none"
              arrow="never"
            >
              <el-carousel-item v-for="(url, index) in toImageList(row.images)" :key="`${index}-${url}`">
                <img :src="resolveImageUrl(url)" class="goods-image" alt="商品图片" />
              </el-carousel-item>
            </el-carousel>
            <img
              v-else-if="toImageList(row.images).length === 1"
              :src="resolveImageUrl(toImageList(row.images)[0])"
              class="goods-image goods-image-single"
              alt="商品图片"
            />
            <div v-else class="goods-image-empty">暂无图片</div>
          </template>
        </el-table-column>
        <el-table-column prop="goodsName" label="商品名称" min-width="150" />
        <el-table-column label="单价" width="110">
          <template #default="{ row }">￥{{ Number(row.price).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column label="库存" width="80">
          <template #default="{ row }">
            <el-tag :type="row.stock > 0 ? 'success' : 'danger'" effect="plain">{{ row.stock }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="购买数量" width="180">
          <template #default="{ row }">
            <el-input-number
              v-model="quantities[row.id]"
              :min="1"
              :max="row.stock > 0 ? row.stock : 1"
              :disabled="row.stock <= 0 || !selectedIds.has(row.id)"
              :class="{ 'quantity-over': isOverStock(row) }"
              size="small"
              controls-position="right"
            />
            <div v-if="row.stock > 0" class="quantity-tip" :class="{ 'quantity-warning': isOverStock(row) }">
              {{ isOverStock(row) ? `库存数量不足，仅剩 ${row.stock} 件` : `库存上限 ${row.stock} 件` }}
            </div>
            <div v-else class="quantity-tip">已售罄</div>
          </template>
        </el-table-column>
        <el-table-column label="购物车" width="110" fixed="right">
          <template #default="{ row }">
            <el-button
              type="primary"
              size="small"
              plain
              :disabled="row.stock <= 0"
              @click="handleAddToCart(row)"
            >加入购物车</el-button>
          </template>
        </el-table-column>
        <el-table-column label="小计" width="120">
          <template #default="{ row }">
            <span v-if="selectedIds.has(row.id)">
              ￥{{ (Number(row.price) * submitQuantity(row)).toFixed(2) }}
            </span>
            <span v-else class="text-muted">-</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无可购买的已上架商品" :image-size="80" />
        </template>
      </el-table>

      <div v-loading="addressLoading" class="address-bar">
        <span class="address-label">收货地址：</span>
        <el-select
          v-if="addressList.length"
          v-model="selectedAddressId"
          placeholder="请选择收货地址"
          class="address-select"
        >
          <el-option
            v-for="item in addressList"
            :key="item.id"
            :value="item.id"
            :label="`${item.receiverName} ${item.receiverPhone} ${item.receiverAddress}`"
          >
            <div class="address-option">
              <span class="address-receiver">{{ item.receiverName }} {{ item.receiverPhone }}</span>
              <el-tag v-if="item.isDefault === 1" type="success" effect="plain" size="small">默认</el-tag>
            </div>
            <div class="address-detail">{{ item.receiverAddress }}</div>
          </el-option>
        </el-select>
        <el-tag v-else type="warning" effect="plain">暂无收货地址，请先新增</el-tag>
        <el-button link type="primary" @click="router.push('/order/address')">管理收货地址</el-button>
      </div>

      <div class="submit-bar">
        <div class="summary">
          已勾选 <span class="count">{{ selectedGoods.length }}</span> 款，共
          <span class="count">{{ totalQuantity }}</span> 件，合计：
          <span class="amount">￥{{ totalAmount.toFixed(2) }}</span>
          <span v-if="overStockGoods.length" class="over-stock-tip">
            有 {{ overStockGoods.length }} 款商品库存数量不足，无法下单
          </span>
        </div>
        <div class="actions">
          <el-button @click="clearSelection">清空勾选</el-button>
          <el-button type="primary" :loading="submitting" @click="handleSubmit">批量下单</el-button>
        </div>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-tip {
  font-size: 13px;
  color: #909399;
}

.address-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 16px;
  padding: 12px 16px;
  background-color: #f5f7fa;
  border-radius: 4px;
}

.address-label {
  font-size: 14px;
  color: #606266;
}

.address-select {
  width: 420px;
  max-width: 100%;
}

.address-option {
  display: flex;
  align-items: center;
  gap: 8px;
}

.address-receiver {
  font-weight: 600;
  color: #303133;
}

.address-detail {
  font-size: 12px;
  line-height: 1.4;
  color: #909399;
}

.submit-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 16px;
}

.summary {
  font-size: 14px;
  color: #606266;
}

.summary .count {
  color: #409eff;
  font-weight: 600;
}

.summary .amount {
  color: #f56c6c;
  font-size: 18px;
  font-weight: 600;
}

.actions {
  display: flex;
  gap: 8px;
}

.text-muted {
  color: #c0c4cc;
}

.quantity-tip {
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.4;
  color: #909399;
}

.quantity-warning {
  color: #f56c6c;
}

.quantity-over :deep(.el-input__wrapper) {
  box-shadow: 0 0 0 1px #f56c6c inset;
}

.over-stock-tip {
  margin-left: 12px;
  color: #f56c6c;
}

.goods-carousel {
  width: 100px;
  border-radius: 4px;
  overflow: hidden;
}

.goods-image {
  width: 100px;
  height: 84px;
  object-fit: cover;
  display: block;
  border-radius: 4px;
}

.goods-image-single {
  height: 84px;
}

.goods-image-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100px;
  height: 84px;
  font-size: 12px;
  color: #c0c4cc;
  background-color: #f5f7fa;
  border: 1px dashed #dcdfe6;
  border-radius: 4px;
}
</style>
