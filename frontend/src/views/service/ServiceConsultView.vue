<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import ServiceChatMessages from '@/components/ServiceChatMessages.vue'
import { fetchServiceMessages, openServiceTicket, sendServiceMessage } from '@/api/service'

const loading = ref(false)
const sending = ref(false)
const content = ref('')
const ticket = ref(null)
const messages = ref([])
let pollTimer = null

// AI 自动回复期间显示「AI 正在输入」占位
const aiTyping = computed(() => sending.value)
const needHuman = computed(() => ticket.value?.needHuman === 1)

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
  if (!ticket.value) {
    return
  }
  try {
    const res = await fetchServiceMessages(ticket.value.id, afterId || 0, true)
    appendMessages(res.data || [])
  } catch {
    // 轮询错误静默，避免刷屏
  }
}

async function ensureTicket() {
  loading.value = true
  try {
    // 每个用户复用最近一个会话，进入页面即可看到历史咨询记录
    const res = await openServiceTicket({})
    ticket.value = res.data
    await loadMessages(0)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

async function handleSend() {
  const text = content.value.trim()
  if (!text) {
    ElMessage.warning('请填写咨询内容')
    return
  }
  if (!ticket.value || sending.value) {
    return
  }
  sending.value = true
  content.value = ''
  try {
    const res = await sendServiceMessage({ ticketId: ticket.value.id, content: text })
    appendMessages(res.data?.messages || [])
    if (ticket.value) {
      ticket.value.needHuman = res.data?.needHuman ?? ticket.value.needHuman
    }
  } catch {
    // 发送失败回填内容，方便重试
    content.value = text
  } finally {
    sending.value = false
  }
}

function handleTransfer() {
  content.value = '转人工'
  handleSend()
}

onMounted(async () => {
  await ensureTicket()
  // 2 秒增量拉取，及时拿到 AI / 人工客服的新回复
  pollTimer = setInterval(() => loadMessages(lastMessageId()), 2000)
})

onBeforeUnmount(() => {
  if (pollTimer) {
    clearInterval(pollTimer)
  }
})
</script>

<template>
  <div class="service-consult">
    <el-card shadow="never" class="consult-card">
      <template #header>
        <div class="card-header">
          <div class="header-left">
            <span>客服管理</span>
            <el-tag v-if="needHuman" size="small" type="warning" effect="plain">已转人工，客服会尽快回复</el-tag>
          </div>
          <span class="header-tip">AI 助手自动回复，遇到问题可直接提问；需要人工可点击「转人工」</span>
        </div>
      </template>

      <div v-loading="loading" class="chat-body">
        <ServiceChatMessages
          :messages="messages"
          :typing="aiTyping"
          empty-text="有问题随时问我，AI 助手会立即回复"
        />
      </div>

      <div class="chat-input">
        <el-input
          v-model="content"
          type="textarea"
          :rows="2"
          maxlength="500"
          show-word-limit
          resize="none"
          placeholder="请输入问题，Enter 发送，Shift + Enter 换行"
          @keydown.enter.exact.prevent="handleSend"
        />
        <div class="input-actions">
          <el-button link type="warning" :disabled="!ticket || sending" @click="handleTransfer">转人工</el-button>
          <el-button type="primary" :loading="sending" :disabled="!ticket" @click="handleSend">发送</el-button>
        </div>
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.consult-card {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 160px);
  min-height: 460px;
}

.consult-card :deep(.el-card__body) {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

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

.header-tip {
  font-size: 12px;
  color: #909399;
}

.chat-body {
  flex: 1;
  min-height: 0;
}

.chat-input {
  margin-top: 10px;
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 8px;
}
</style>
