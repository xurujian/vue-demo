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
const keyword = ref('')
const stockFilter = ref('all')
const currentPage = ref(1)
const pageSize = ref(12)
const totalGoods = ref(0)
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

const filteredGoods = computed(() => goodsList.value)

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

function handlePageChange(page) {
  currentPage.value = page
  loadGoods()
}

function handlePageSizeChange(size) {
  pageSize.value = size
  currentPage.value = 1
  loadGoods()
}

function handleFilterChange() {
  currentPage.value = 1
  loadGoods()
}

function isOverStock(goods) {
  return selectedIds.value.has(goods.id) && submitQuantity(goods) > (Number(goods.stock) || 0)
}

async function loadGoods() {
  loading.value = true
  try {
    const res = await fetchOnSaleGoods({
      page: currentPage.value,
      size: pageSize.value,
      keyword: keyword.value.trim(),
      stockFilter: stockFilter.value
    })
    const pageData = res.data || {}
    goodsList.value = Array.isArray(pageData) ? pageData : (pageData.records || [])
    totalGoods.value = Number(pageData.total || goodsList.value.length)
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

function toggleCardSelection(goods, checked) {
  if (checked) {
    if (!selectedIds.value.has(goods.id)) {
      selectedGoods.value = [...selectedGoods.value, goods]
    }
  } else {
    selectedGoods.value = selectedGoods.value.filter((item) => item.id !== goods.id)
  }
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
  selectedGoods.value = []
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
          <div>
            <span class="page-title">商品商城</span>
            <span class="header-tip">选择商品，加入购物车或批量下单</span>
          </div>
          <div class="header-actions">
            <el-input
              v-model="keyword"
              clearable
              @keyup.enter="handleFilterChange"
              @clear="handleFilterChange"
              placeholder="搜索商品名称或描述"
              class="goods-search"
            />
            <el-segmented v-model="stockFilter" @change="handleFilterChange" :options="[
              { label: '全部', value: 'all' },
              { label: '有库存', value: 'stock' },
              { label: '售罄', value: 'soldout' }
            ]" />
            <el-button type="primary" plain @click="loadGoods">刷新商品</el-button>
          </div>
        </div>
      </template>

      <div v-loading="loading" class="goods-grid">
        <article
          v-for="goods in filteredGoods"
          :key="goods.id"
          class="goods-card"
          :class="{ selected: selectedIds.has(goods.id), soldout: goods.stock <= 0 }"
          role="checkbox"
          :aria-checked="selectedIds.has(goods.id)"
          :tabindex="goods.stock > 0 ? 0 : -1"
          @click="goods.stock > 0 && toggleCardSelection(goods, !selectedIds.has(goods.id))"
          @keydown.enter="goods.stock > 0 && toggleCardSelection(goods, !selectedIds.has(goods.id))"
          @keydown.space.prevent="goods.stock > 0 && toggleCardSelection(goods, !selectedIds.has(goods.id))"
        >
          <div class="goods-card-media">
            <el-carousel
              v-if="toImageList(goods.images).length > 1"
              height="180px"
              :interval="3200"
              indicator-position="none"
              arrow="hover"
            >
              <el-carousel-item v-for="(url, index) in toImageList(goods.images)" :key="`${index}-${url}`">
                <img :src="resolveImageUrl(url)" class="goods-card-image" alt="商品图片" />
              </el-carousel-item>
            </el-carousel>
            <img
              v-else-if="toImageList(goods.images).length === 1"
              :src="resolveImageUrl(toImageList(goods.images)[0])"
              class="goods-card-image"
              alt="商品图片"
            />
            <div v-else class="goods-card-empty">暂无商品图片</div>
            <el-tag class="stock-tag" :type="goods.stock > 0 ? 'success' : 'danger'" effect="dark">
              {{ goods.stock > 0 ? `库存 ${goods.stock}` : '已售罄' }}
            </el-tag>
          </div>

          <div class="goods-card-body">
            <div class="goods-card-title-row">
              <el-checkbox
                :model-value="selectedIds.has(goods.id)"
                :disabled="goods.stock <= 0"
                @click.stop
              @change="(checked) => toggleCardSelection(goods, checked)"
              />
              <h3>{{ goods.goodsName }}</h3>
            </div>
            <p class="goods-description">{{ goods.description || '优质商品，欢迎选购' }}</p>
            <div class="goods-card-bottom">
              <div class="goods-price">￥{{ Number(goods.price).toFixed(2) }}</div>
              <el-input-number
                v-model="quantities[goods.id]"
                :min="1"
                :max="goods.stock > 0 ? goods.stock : 1"
                :disabled="goods.stock <= 0 || !selectedIds.has(goods.id)"
                size="small"
                controls-position="right"
                @click.stop
              />
            </div>
            <el-button
              class="cart-button"
              type="primary"
              :disabled="goods.stock <= 0"
              @click.stop="handleAddToCart(goods)"
            >加入购物车</el-button>
          </div>
        </article>

        <el-empty v-if="filteredGoods.length === 0 && !loading" description="没有找到匹配商品" :image-size="80" />
      </div>

      <div v-if="totalGoods > 0" class="goods-pagination">
        <el-pagination
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :total="totalGoods"
          :page-sizes="[12, 24, 48]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="handlePageChange"
          @size-change="handlePageSizeChange"
        />
      </div>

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
.order-create :deep(.el-card) { border: none; border-radius: 8px; }
.order-create :deep(.el-card__header) { padding: 16px 20px; }

.page-title {
  display: block;
  margin-bottom: 3px;
  font-size: 18px;
  font-weight: 700;
  color: #303133;
}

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

.goods-search { width: 220px; }

.header-tip {
  font-size: 13px;
  color: #909399;
}

.goods-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 16px;
  min-height: 220px;
}

.goods-card {
  overflow: hidden;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  background: #ffffff;
  transition: border-color 0.2s, box-shadow 0.2s, transform 0.2s;
  cursor: pointer;
}

.goods-card:hover {
  transform: translateY(-2px);
  border-color: #c0c4cc;
  box-shadow: 0 8px 22px rgba(31, 45, 61, 0.08);
}

.goods-card.selected {
  border-color: #409eff;
  box-shadow: 0 0 0 1px #409eff inset;
  cursor: pointer;
}

.goods-card.soldout { opacity: 0.72; cursor: not-allowed; }
.goods-card:focus-visible { outline: 2px solid #409eff; outline-offset: 2px; }
.goods-card :deep(.el-input-number),
.goods-card :deep(.el-button),
.goods-card :deep(.el-checkbox) { cursor: pointer; }

.goods-card-media {
  position: relative;
  height: 180px;
  background: #f5f7fa;
}

.goods-card-image {
  width: 100%;
  height: 180px;
  display: block;
  object-fit: cover;
}

.goods-card-empty {
  height: 180px;
  display: grid;
  place-items: center;
  color: #a8abb2;
  background: linear-gradient(135deg, #f5f7fa, #ebeef5);
}

.stock-tag {
  position: absolute;
  right: 10px;
  bottom: 10px;
}

.goods-card-body {
  padding: 14px;
}

.goods-card-title-row {
  display: grid;
  grid-template-columns: 18px 1fr;
  align-items: start;
  gap: 6px;
}

.goods-card-title-row h3 {
  margin: 0;
  min-height: 42px;
  font-size: 15px;
  line-height: 1.4;
  color: #303133;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
}

.goods-description {
  min-height: 38px;
  margin: 8px 0 10px;
  color: #909399;
  font-size: 12px;
  line-height: 1.6;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
}

.goods-card-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.goods-price {
  color: #f56c6c;
  font-size: 18px;
  font-weight: 700;
}

.cart-button { width: 100%; margin-top: 12px; }

.address-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 16px;
  padding: 12px 16px;
  background-color: #f5f7fa;
  border-radius: 6px;
}

.goods-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
  padding: 12px 0 2px;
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

@media (max-width: 760px) {
  .card-header { align-items: flex-start; }
  .header-actions { width: 100%; }
  .goods-search { flex: 1; width: auto; }
  .goods-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .goods-pagination { justify-content: center; overflow-x: auto; }
  .submit-bar { align-items: flex-end; }
}

@media (max-width: 520px) {
  .goods-grid { grid-template-columns: 1fr; }
  .goods-card-media,
  .goods-card-image,
  .goods-card-empty { height: 210px; }
  .header-actions { flex-wrap: wrap; }
  .goods-search { width: 100%; }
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
