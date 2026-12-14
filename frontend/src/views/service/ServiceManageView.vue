<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import ServiceChatMessages from '@/components/ServiceChatMessages.vue'
import { fetchServiceMessages, fetchServiceTickets, staffReplyServiceMessage } from '@/api/service'

const loading = ref(false)
const tickets = ref([])
// '' 全部 / 1 待人工
const needHumanFilter = ref('')
const currentTicket = ref(null)
const messages = ref([])
const content = ref('')
const sending = ref(false)
let listTimer = null
let messageTimer = null

const pendingCount = computed(() => tickets.value.filter((item) => item.needHuman === 1).length)

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : '-'
}

function appendMessages(list) {
  if (!list || !list.length) {
    return
  }
  const exists = new Set(messages.value.map((item) => item.id))
  list.forEach((item) => {
    if (!exists.has(item.id)) {
      messages.value.push(item)
    }
  })
}

function lastMessageId() {
  return messages.value.length ? messages.value[messages.value.length - 1].id : 0
}

async function loadMessages(afterId) {
  if (!currentTicket.value) {
    return
  }
  const ticketId = currentTicket.value.id
  try {
    const res = await fetchServiceMessages(ticketId, afterId || 0, true)
    // 防止切换会话后旧请求的结果串台
    if (currentTicket.value?.id !== ticketId) {
      return
    }
    appendMessages(res.data || [])
  } catch {
    // 轮询错误静默
  }
}

async function selectTicket(ticket) {
  currentTicket.value = ticket
  messages.value = []
  await loadMessages(0)
}

async function loadTickets(silent = false) {
  if (!silent) {
    loading.value = true
  }
  try {
    const params = needHumanFilter.value === '' ? {} : { needHuman: 1 }
    const res = await fetchServiceTickets(params, silent)
    const list = res.data || []
    tickets.value = list
    const current = currentTicket.value ? list.find((item) => item.id === currentTicket.value.id) : null
    if (current) {
      currentTicket.value = current
    } else if (list.length) {
      await selectTicket(list[0])
    } else {
      currentTicket.value = null
      messages.value = []
    }
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    if (!silent) {
      loading.value = false
    }
  }
}

async function handleSend() {
  const text = content.value.trim()
  if (!text) {
    ElMessage.warning('请填写回复内容')
    return
  }
  if (!currentTicket.value || sending.value) {
    return
  }
  sending.value = true
  try {
    const res = await staffReplyServiceMessage({ ticketId: currentTicket.value.id, content: text })
    content.value = ''
    appendMessages([res.data])
    currentTicket.value.needHuman = 0
    const item = tickets.value.find((row) => row.id === currentTicket.value.id)
    if (item) {
      item.needHuman = 0
      item.lastMessage = text
      item.lastTime = res.data?.createTime
    }
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    sending.value = false
  }
}

function handleFilterChange() {
  loadTickets()
}

onMounted(() => {
  loadTickets()
  // 会话列表 5 秒刷新；选中会话的消息 2 秒增量刷新
  listTimer = setInterval(() => loadTickets(true), 5000)
  messageTimer = setInterval(() => loadMessages(lastMessageId()), 2000)
})

onBeforeUnmount(() => {
  if (listTimer) clearInterval(listTimer)
  if (messageTimer) clearInterval(messageTimer)
})
</script>

<template>
  <div class="service-manage">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <div class="header-left">
            <span>客服工作台</span>
            <el-tag v-if="pendingCount" type="warning" effect="plain">待人工 {{ pendingCount }} 个会话</el-tag>
          </div>
          <div class="header-actions">
            <el-radio-group v-model="needHumanFilter" @change="handleFilterChange">
              <el-radio-button value="">全部</el-radio-button>
              <el-radio-button :value="1">待人工</el-radio-button>
            </el-radio-group>
            <el-button link type="primary" @click="loadTickets()">刷新</el-button>
          </div>
        </div>
      </template>

      <div class="chat-layout">
        <aside v-loading="loading" class="ticket-list">
          <el-empty v-if="!tickets.length" description="暂无客服会话" :image-size="60" />
          <div
            v-for="item in tickets"
            :key="item.id"
            class="ticket-item"
            :class="{ active: currentTicket?.id === item.id }"
            @click="selectTicket(item)"
          >
            <div class="ticket-top">
              <span class="ticket-user">{{ item.username || `用户${item.userId}` }}</span>
              <el-tag v-if="item.needHuman === 1" size="small" type="warning" effect="plain">待人工</el-tag>
            </div>
            <div class="ticket-last">{{ item.lastMessage || '暂无消息' }}</div>
            <div class="ticket-bottom">
              <span class="ticket-order">{{ item.orderNo ? `订单 ${item.orderNo}` : '未关联订单' }}</span>
              <span class="ticket-time">{{ formatTime(item.lastTime || item.createTime) }}</span>
            </div>
          </div>
        </aside>

        <section class="chat-panel">
          <template v-if="currentTicket">
            <div class="chat-header">
              <div class="chat-title">
                <span class="chat-user">{{ currentTicket.username || `用户${currentTicket.userId}` }}</span>
                <el-tag v-if="currentTicket.orderNo" size="small" type="info" effect="plain">
                  订单 {{ currentTicket.orderNo }}
                </el-tag>
                <el-tag v-if="currentTicket.needHuman === 1" size="small" type="warning" effect="plain">
                  等待人工回复
                </el-tag>
              </div>
              <span class="chat-tip">AI 助手自动接待中，人工回复后交还机器人</span>
            </div>

            <div class="chat-body">
              <ServiceChatMessages :messages="messages" empty-text="暂无消息" />
            </div>

            <div class="chat-input">
              <el-input
                v-model="content"
                type="textarea"
                :rows="2"
                maxlength="500"
                show-word-limit
                resize="none"
                placeholder="输入回复内容，Enter 发送，Shift + Enter 换行"
                @keydown.enter.exact.prevent="handleSend"
              />
              <el-button type="primary" :loading="sending" @click="handleSend">发送</el-button>
            </div>
          </template>
          <el-empty v-else description="选择左侧会话开始回复" />
        </section>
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

.header-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.chat-layout {
  display: flex;
  gap: 12px;
  height: calc(100vh - 215px);
  min-height: 420px;
}

.ticket-list {
  width: 300px;
  overflow-y: auto;
  border-right: 1px solid #ebeef5;
}

.ticket-item {
  padding: 10px 12px;
  border-bottom: 1px solid #f2f3f5;
  cursor: pointer;
  transition: background-color 0.2s;
}

.ticket-item:hover {
  background-color: #f7f8fa;
}

.ticket-item.active {
  background-color: #ecf5ff;
}

.ticket-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.ticket-user {
  font-size: 14px;
  font-weight: 500;
  color: #303133;
}

.ticket-last {
  margin-top: 6px;
  overflow: hidden;
  font-size: 12px;
  color: #909399;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.ticket-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 6px;
  font-size: 12px;
  color: #c0c4cc;
}

.ticket-order {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.chat-panel {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding-bottom: 10px;
  border-bottom: 1px solid #ebeef5;
}

.chat-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.chat-user {
  font-size: 15px;
  font-weight: 600;
  color: #303133;
}

.chat-tip {
  font-size: 12px;
  color: #909399;
}

.chat-body {
  flex: 1;
  min-height: 0;
  padding-top: 10px;
}

.chat-input {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  margin-top: 10px;
}

.chat-panel > .el-empty {
  margin: auto;
}
</style>
