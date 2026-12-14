<script setup>
import { nextTick, ref, watch } from 'vue'

const props = defineProps({
  messages: { type: Array, default: () => [] },
  // AI 正在生成回复时的占位气泡
  typing: { type: Boolean, default: false },
  emptyText: { type: String, default: '暂无消息' }
})

const box = ref(null)

function scrollToBottom() {
  nextTick(() => {
    const el = box.value
    if (el) {
      el.scrollTop = el.scrollHeight
    }
  })
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(5, 16) : ''
}

function displayName(msg) {
  if (msg.senderName) {
    return msg.senderName
  }
  if (msg.senderType === 'USER') return '用户'
  if (msg.senderType === 'AI') return 'AI 助手'
  return '客服'
}

watch(() => [props.messages.length, props.typing], scrollToBottom, { immediate: true })
</script>

<template>
  <div ref="box" class="chat-messages">
    <el-empty v-if="!messages.length && !typing" :description="emptyText" :image-size="60" />
    <template v-for="msg in messages" :key="msg.id">
      <div v-if="msg.senderType === 'SYSTEM'" class="system-tip">{{ msg.content }}</div>
      <div v-else class="bubble-row" :class="{ mine: msg.senderType === 'USER' }">
        <div class="bubble-card">
          <div class="bubble-meta">
            <span>{{ displayName(msg) }}</span>
            <span class="bubble-time">{{ formatTime(msg.createTime) }}</span>
          </div>
          <div class="bubble-content">{{ msg.content }}</div>
        </div>
      </div>
    </template>
    <div v-if="typing" class="bubble-row">
      <div class="bubble-card typing-card">
        AI 正在输入<span class="typing-dots">...</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.chat-messages {
  height: 100%;
  padding: 12px;
  overflow-y: auto;
  background-color: #f7f8fa;
  border-radius: 6px;
}

.system-tip {
  margin: 8px auto;
  padding: 4px 10px;
  width: fit-content;
  max-width: 90%;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
  text-align: center;
  background-color: #eef0f3;
  border-radius: 10px;
}

.bubble-row {
  display: flex;
  justify-content: flex-start;
  margin-bottom: 10px;
}

.bubble-row.mine {
  justify-content: flex-end;
}

.bubble-card {
  max-width: 78%;
  padding: 8px 10px;
  background-color: #ffffff;
  border: 1px solid #ebeef5;
  border-radius: 8px;
}

.mine .bubble-card {
  color: #ffffff;
  background-color: #409eff;
  border-color: #409eff;
}

.bubble-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: #909399;
}

.mine .bubble-meta {
  color: rgba(255, 255, 255, 0.85);
}

.bubble-time {
  font-size: 11px;
}

.bubble-content {
  margin-top: 4px;
  font-size: 13px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
}

.typing-card {
  font-size: 13px;
  color: #909399;
}

.typing-dots {
  letter-spacing: 2px;
}
</style>
