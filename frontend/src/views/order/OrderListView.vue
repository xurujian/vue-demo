<script setup>
import { onMounted, onUnmounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { createAlipayPayment, fetchOrderList, fetchPayStatus, refundOrder, returnOrder } from '@/api/order'
import { resolveImageUrl, toImageList } from '@/utils/image'
import ServiceChatDialog from '@/components/ServiceChatDialog.vue'

const PAY_STATUS_PAID = 2
const PAY_METHOD_TEXT = { ALIPAY: '支付宝' }

const loading = ref(false)
const orderList = ref([])
const totalOrders = ref(0)
const currentPage = ref(1)
const pageSize = ref(10)
const payingId = ref(null)
const checking = ref(false)
const payDialogVisible = ref(false)
const pendingOrder = ref(null)

// 客服咨询对话框（可从订单行带入关联订单）
const serviceVisible = ref(false)
const serviceOrder = ref(null)

function openService(row) {
  serviceOrder.value = { id: row.id, orderNo: row.orderNo }
  serviceVisible.value = true
}

// 支付状态轮询定时器
let pollTimer = null

const statusMap = {
  1: { text: '待支付', type: 'warning' },
  2: { text: '已支付', type: 'success' },
  3: { text: '已取消', type: 'info' },
  4: { text: '已超时', type: 'danger' },
  5: { text: '已退款', type: 'danger' },
  6: { text: '已退货', type: 'warning' }
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

function handlePageChange(page) {
  currentPage.value = page
  loadOrders()
}

function handlePageSizeChange(size) {
  pageSize.value = size
  currentPage.value = 1
  loadOrders()
}

function statusOf(status) {
  return statusMap[status] || { text: '未知', type: 'info' }
}

function payMethodOf(method) {
  return PAY_METHOD_TEXT[method] || method || '-'
}

// 汇总订单内所有商品图片（去重，保持商品顺序）
function orderImages(row) {
  const seen = new Set()
  const list = []
  for (const item of row.items || []) {
    for (const url of toImageList(item.images)) {
      if (!seen.has(url)) {
        seen.add(url)
        list.push(url)
      }
    }
  }
  return list
}

// 取商品明细的封面图（第一张）
function itemCover(item) {
  return toImageList(item.images)[0] || ''
}

async function loadOrders() {
  loading.value = true
  try {
    const res = await fetchOrderList({ page: currentPage.value, size: pageSize.value })
    const pageData = res.data || {}
    orderList.value = Array.isArray(pageData) ? pageData : (pageData.records || [])
    totalOrders.value = Number(pageData.total || orderList.value.length)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

async function handlePay(row) {
  // 必须在点击事件中同步打开窗口，等接口返回后再打开会被浏览器拦截
  const payWindow = window.open('', '_blank')
  if (!payWindow) {
    ElMessage.warning('浏览器拦截了支付窗口，请允许弹窗后重试')
    return
  }

  payingId.value = row.id
  try {
    const res = await createAlipayPayment(row.id)
    payWindow.document.write(res.data.payHtml)
    payWindow.document.close()

    pendingOrder.value = row
    payDialogVisible.value = true
    startPolling(row.id)
  } catch {
    payWindow.close()
  } finally {
    payingId.value = null
  }
}

function startPolling(orderId) {
  stopPolling()
  pollTimer = setInterval(() => checkPayStatus(orderId, true), 3000)
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

async function checkPayStatus(orderId, silent) {
  if (checking.value) {
    return
  }
  checking.value = true
  try {
    const res = await fetchPayStatus(orderId)
    if (res.data && res.data.status === PAY_STATUS_PAID) {
      stopPolling()
      payDialogVisible.value = false
      ElMessage.success('支付成功')
      await loadOrders()
    } else if (!silent) {
      ElMessage.info('暂未查询到支付结果，请完成支付后再试')
    }
  } catch {
    // 查询异常时停止轮询，避免反复报错，关闭弹窗后可手动刷新列表
    stopPolling()
  } finally {
    checking.value = false
  }
}

function handlePaidManually() {
  if (pendingOrder.value) {
    checkPayStatus(pendingOrder.value.id, false)
  }
}

function handlePayDialogClose() {
  stopPolling()
}

const AFTER_SALE_TEXT = { REFUND: '退款', RETURN: '退货' }

// 申请仅退款 / 退货退款：填写原因后调交易系统接口，成功后刷新列表
async function handleAfterSale(row, type) {
  const label = AFTER_SALE_TEXT[type] || '售后'
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt(
      type === 'REFUND'
        ? '仅退款提交后订单将关闭，商品库存自动恢复，请填写退款原因'
        : '退货退款提交后订单将关闭，商品库存自动恢复，请填写退货原因',
      `申请${label}`,
      {
        confirmButtonText: '提交申请',
        cancelButtonText: '取消',
        inputPlaceholder: `请输入${label}原因`,
        inputValidator: (val) => (val && val.trim() ? true : `请填写${label}原因`),
        type: 'warning'
      }
    )
    reason = value.trim()
  } catch {
    return
  }

  try {
    if (type === 'REFUND') {
      await refundOrder({ orderId: row.id, reason })
    } else {
      await returnOrder({ orderId: row.id, reason })
    }
    ElMessage.success(`${label}申请已提交`)
    await loadOrders()
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

onMounted(loadOrders)
onUnmounted(stopPolling)
</script>

<template>
  <div class="order-list">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>订单列表（共 {{ totalOrders }} 笔）</span>
          <el-button link type="primary" @click="loadOrders">刷新</el-button>
        </div>
      </template>

      <el-table v-loading="loading" :data="orderList" border stripe>
        <el-table-column type="expand">
          <template #default="{ row }">
            <div class="expand-panel">
              <el-table :data="row.items" border size="small">
                <el-table-column label="图片" width="80">
                  <template #default="{ row: item }">
                    <el-image
                      v-if="itemCover(item)"
                      :src="resolveImageUrl(itemCover(item))"
                      :preview-src-list="toImageList(item.images).map(resolveImageUrl)"
                      fit="cover"
                      preview-teleported
                      hide-on-click-modal
                      class="item-thumb"
                    />
                    <div v-else class="item-thumb thumb-empty">暂无</div>
                  </template>
                </el-table-column>
                <el-table-column prop="goodsName" label="商品名称" min-width="150" />
                <el-table-column label="单价" width="100">
                  <template #default="{ row: item }">￥{{ Number(item.price).toFixed(2) }}</template>
                </el-table-column>
                <el-table-column prop="quantity" label="数量" width="80" />
                <el-table-column label="小计" width="110">
                  <template #default="{ row: item }">￥{{ Number(item.subtotal).toFixed(2) }}</template>
                </el-table-column>
                <template #empty>
                  <el-empty description="该订单暂无商品明细" :image-size="60" />
                </template>
              </el-table>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="商品图片" width="140">
          <template #default="{ row }">
            <div v-if="orderImages(row).length" class="thumb-stack">
              <el-image
                v-for="(url, index) in orderImages(row).slice(0, 3)"
                :key="`${index}-${url}`"
                :src="resolveImageUrl(url)"
                :preview-src-list="orderImages(row).map(resolveImageUrl)"
                :initial-index="index"
                fit="cover"
                preview-teleported
                hide-on-click-modal
                class="order-thumb"
              />
              <span v-if="orderImages(row).length > 3" class="thumb-more">
                +{{ orderImages(row).length - 3 }}
              </span>
            </div>
            <div v-else class="order-thumb thumb-empty">暂无</div>
          </template>
        </el-table-column>
        <el-table-column prop="orderNo" label="订单号" min-width="200" />
        <el-table-column prop="username" label="下单用户" width="100" />
        <el-table-column label="收货信息" min-width="200">
          <template #default="{ row }">
            <template v-if="row.receiverName">
              <div class="receiver-cell">{{ row.receiverName }} {{ row.receiverPhone }}</div>
              <div class="receiver-address">{{ row.receiverAddress }}</div>
            </template>
            <span v-else class="text-muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="售后信息" min-width="160">
          <template #default="{ row }">
            <template v-if="row.refundType">
              <el-tag :type="row.status === 6 ? 'warning' : 'danger'" effect="plain" size="small">
                {{ row.refundType === 'RETURN' ? '退货退款' : '仅退款' }}
              </el-tag>
              <div class="refund-reason">{{ row.refundReason || '-' }}</div>
            </template>
            <span v-else class="text-muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="订单金额" width="110">
          <template #default="{ row }">
            <span class="amount">￥{{ Number(row.totalAmount).toFixed(2) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusOf(row.status).type">{{ statusOf(row.status).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="支付方式" width="90">
          <template #default="{ row }">{{ payMethodOf(row.payMethod) }}</template>
        </el-table-column>
        <el-table-column label="支付时间" width="165">
          <template #default="{ row }">{{ formatTime(row.payTime) }}</template>
        </el-table-column>
        <el-table-column label="下单时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="客服" width="80" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openService(row)">咨询</el-button>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 1"
              type="primary"
              link
              :loading="payingId === row.id"
              @click="handlePay(row)"
            >去支付</el-button>
            <template v-else-if="row.status === 2">
              <el-button type="danger" link @click="handleAfterSale(row, 'REFUND')">退款</el-button>
              <el-button type="warning" link @click="handleAfterSale(row, 'RETURN')">退货</el-button>
            </template>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无订单，去「订单下单」创建一笔吧" :image-size="80" />
        </template>
      </el-table>

      <div v-if="totalOrders > 0" class="order-pagination">
        <el-pagination
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :total="totalOrders"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="handlePageChange"
          @size-change="handlePageSizeChange"
        />
      </div>
    </el-card>

    <el-dialog
      v-model="payDialogVisible"
      title="支付宝支付"
      width="420px"
      :close-on-click-modal="false"
      @closed="handlePayDialogClose"
    >
      <div v-if="pendingOrder" class="pay-dialog">
        <p>已在新窗口打开支付宝收银台，请使用沙箱买家账号完成支付。</p>
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="订单号">{{ pendingOrder.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="支付金额">
            <span class="amount">￥{{ Number(pendingOrder.totalAmount).toFixed(2) }}</span>
          </el-descriptions-item>
        </el-descriptions>
        <p class="pay-tip">支付完成后本页会自动更新订单状态；若支付窗口被关闭，可重新发起支付。</p>
      </div>
      <template #footer>
        <el-button @click="payDialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="checking" @click="handlePaidManually">我已完成支付</el-button>
      </template>
    </el-dialog>

    <ServiceChatDialog
      v-model="serviceVisible"
      :order-id="serviceOrder ? serviceOrder.id : null"
      :order-no="serviceOrder ? serviceOrder.orderNo : ''"
    />
  </div>
</template>

<style scoped>
.order-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

@media (max-width: 760px) {
  .order-pagination { justify-content: center; overflow-x: auto; }
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.expand-panel {
  padding: 8px 24px;
}

.thumb-stack {
  display: flex;
  align-items: center;
  gap: 6px;
}

.order-thumb {
  width: 40px;
  height: 40px;
  border-radius: 4px;
  display: block;
  cursor: zoom-in;
}

.item-thumb {
  width: 44px;
  height: 44px;
  border-radius: 4px;
  display: block;
  cursor: zoom-in;
}

.thumb-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #c0c4cc;
  background-color: #f5f7fa;
  border: 1px dashed #dcdfe6;
  cursor: default;
}

.thumb-more {
  font-size: 12px;
  color: #909399;
}

.amount {
  color: #f56c6c;
  font-weight: 600;
}

.receiver-cell {
  font-size: 13px;
  color: #303133;
}

.receiver-address {
  margin-top: 2px;
  font-size: 12px;
  line-height: 1.4;
  color: #909399;
  word-break: break-all;
}

.refund-reason {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: #909399;
  word-break: break-all;
}

.text-muted {
  color: #c0c4cc;
}

.pay-dialog p {
  margin: 0 0 12px;
  line-height: 1.6;
  color: #606266;
}

.pay-dialog .pay-tip {
  margin: 12px 0 0;
  font-size: 12px;
  color: #909399;
}
</style>
