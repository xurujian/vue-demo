<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import ServiceChatMessages from '@/components/ServiceChatMessages.vue'
import { fetchServiceMessages, openServiceTicket, sendServiceMessage } from '@/api/service'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  // 从订单页打开时可带入关联订单（仅创建会话时生效）
  orderId: { type: Number, default: null },
  orderNo: { type: String, default: '' }
})

const emit = defineEmits(['update:modelValue'])

const loading = ref(false)
const sending = ref(false)
const content = ref('')
const ticket = ref(null)
const messages = ref([])
let pollTimer = null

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
    // 轮询错误静默，避免弹窗刷屏
  }
}

async function ensureTicket() {
  loading.value = true
  try {
    const res = await openServiceTicket({ orderId: props.orderId || null })
    ticket.value = res.data
    await loadMessages(0)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

function startPolling() {
  stopPolling()
  // 2 秒增量拉取，及时拿到 AI/客服的新回复
  pollTimer = setInterval(() => loadMessages(lastMessageId()), 2000)
}

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

async function handleSend() {
  const text = content.value.trim()
  if (!text) {
    ElMessage.warning('请填写消息内容')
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

function close() {
  emit('update:modelValue', false)
}

function handleClosed() {
  content.value = ''
  sending.value = false
}

watch(
  () => props.modelValue,
  async (visible) => {
    if (visible) {
      await ensureTicket()
      startPolling()
    } else {
      stopPolling()
    }
  }
)

onBeforeUnmount(stopPolling)
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="在线客服"
    width="620px"
    :close-on-click-modal="false"
    @update:model-value="close"
    @closed="handleClosed"
  >
    <div class="service-body" v-loading="loading">
      <div class="service-tip">
        <span>AI 助手实时回复；如需人工，可点击「转人工」或直接发送</span>
        <el-tag v-if="orderNo" size="small" type="info" effect="plain">关联订单：{{ orderNo }}</el-tag>
        <el-tag v-if="needHuman" size="small" type="warning" effect="plain">已转人工</el-tag>
      </div>

      <div class="chat-box">
        <ServiceChatMessages
          :messages="messages"
          :typing="aiTyping"
          empty-text="有问题随时问我，AI 助手会立即回复"
        />
      </div>

      <div class="input-bar">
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
          <el-button link type="warning" :disabled="!ticket || sending" @click="handleTransfer">
            转人工
          </el-button>
          <el-button type="primary" :loading="sending" :disabled="!ticket" @click="handleSend">
            发送
          </el-button>
        </div>
      </div>
    </div>

    <template #footer>
      <el-button @click="close">关闭</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.service-tip {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  margin-bottom: 10px;
  font-size: 13px;
  line-height: 1.6;
  color: #909399;
}

.chat-box {
  height: 360px;
}

.input-bar {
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
