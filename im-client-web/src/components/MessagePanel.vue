<template>
  <div class="message-panel" ref="panelRef">
    <!-- 空状态 -->
    <div class="empty-chat" v-if="!store.activeContact">
      <div class="empty-icon">
        <ChatDotSquare style="width:64px;height:64px;color:var(--text-muted)" />
      </div>
      <p class="empty-title">选择一个联系人开始聊天</p>
      <p class="empty-desc">左侧点击或添加联系人</p>
    </div>

    <!-- 消息列表 -->
    <template v-else>
      <!-- 会话头部 -->
      <div class="chat-header">
        <div class="chat-with">
          <div class="avatar-sm">
            {{ store.activeContact.nickname.charAt(0).toUpperCase() }}
          </div>
          <div>
            <div class="chat-name">{{ store.activeContact.nickname }}</div>
            <div class="chat-uid">UID: {{ store.activeContact.uid }}</div>
          </div>
        </div>
        <div class="header-status">
          <span class="status-dot" />
          {{ store.isConnected ? '在线' : '离线' }}
        </div>
      </div>

      <!-- 消息列表 -->
      <div class="msg-list" ref="msgListRef">
        <div
          v-for="msg in store.activeMessages"
          :key="msg.msgId"
          class="msg-row"
          :class="isMe(msg) ? 'me' : 'you'"
        >
          <div class="bubble-wrapper">
            <div class="bubble" :class="{ confirmed: msg.confirmed }">
              {{ msg.content }}
            </div>
            <div class="msg-meta">
              <span class="msg-time">{{ formatTime(msg.timestamp) }}</span>
              <span v-if="msg.seqId" class="msg-seq">#{{ msg.seqId }}</span>
              <span v-if="isMe(msg) && !msg.confirmed" class="msg-pending">发送中...</span>
              <span v-if="isMe(msg) && msg.confirmed" class="msg-done">✓ 已送达</span>
            </div>
          </div>
        </div>
      </div>

      <!-- 输入区 -->
      <MessageInput @send="handleSend" />
    </template>
  </div>
</template>

<script setup>
import { ref, nextTick, watch } from 'vue'
import { ChatDotSquare } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useChatStore } from '../stores/chat.js'
import MessageInput from './MessageInput.vue'

const store = useChatStore()
const msgListRef = ref(null)
const panelRef = ref(null)

const isMe = (msg) => msg.fromUid === store.currentUser?.uid

function formatTime(ts) {
  const d = new Date(ts)
  const now = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  const hm = `${pad(d.getHours())}:${pad(d.getMinutes())}`

  // 今天
  if (d.toDateString() === now.toDateString()) return hm
  // 今年
  if (d.getFullYear() === now.getFullYear()) {
    return `${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${hm}`
  }
  return `${d.getFullYear()}/${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${hm}`
}

function handleSend(content) {
  if (!store.activeContact) {
    ElMessage.warning('请先选择联系人')
    return
  }
  store.sendMessage(store.activeContact.uid, content)
}

// 自动滚动到底部
watch(
  () => store.activeMessages?.length,
  async () => {
    await nextTick()
    if (msgListRef.value) {
      msgListRef.value.scrollTop = msgListRef.value.scrollHeight
    }
  }
)
</script>

<style scoped>
.message-panel {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--bg-primary);
}

/* 空状态 */
.empty-chat {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
}

.empty-icon {
  opacity: 0.3;
}

.empty-title {
  font-size: 16px;
  color: var(--text-muted);
  font-weight: 500;
}

.empty-desc {
  font-size: 13px;
  color: var(--text-muted);
  opacity: 0.6;
}

/* 会话头部 */
.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  border-bottom: 1px solid var(--border);
  background: var(--bg-secondary);
}

.chat-with {
  display: flex;
  align-items: center;
  gap: 10px;
}

.avatar-sm {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--accent), #8b5cf6);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

.chat-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.chat-uid {
  font-size: 11px;
  color: var(--text-muted);
}

.header-status {
  font-size: 12px;
  color: var(--success);
  display: flex;
  align-items: center;
  gap: 6px;
}

.status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--success);
}

/* 消息列表 */
.msg-list {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.msg-row {
  display: flex;
  animation: slideIn 0.25s ease-out;
}

.msg-row.me {
  justify-content: flex-end;
}

.bubble-wrapper {
  max-width: 66%;
}

.bubble {
  padding: 10px 16px;
  border-radius: 18px;
  font-size: 14px;
  line-height: 1.55;
  word-break: break-word;
  white-space: pre-wrap;
  position: relative;
}

.msg-row.me .bubble {
  background: linear-gradient(135deg, var(--accent), #6d8cff);
  color: #fff;
  border-bottom-right-radius: 4px;
}

.msg-row.you .bubble {
  background: var(--bg-tertiary);
  color: var(--text-primary);
  border-bottom-left-radius: 4px;
}

.msg-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 3px;
  padding: 0 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.msg-row.me .msg-meta {
  justify-content: flex-end;
}

.msg-seq {
  color: var(--accent);
  font-family: monospace;
  font-size: 10px;
}

.msg-pending {
  color: var(--warning);
  font-size: 11px;
}

.msg-done {
  color: var(--success);
  font-size: 11px;
}
</style>
