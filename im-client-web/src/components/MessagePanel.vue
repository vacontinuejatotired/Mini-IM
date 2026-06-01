<template>
  <div class="message-panel">
    <!-- 空状态 — 未选中会话 -->
    <div class="empty-state" v-if="!store.activeContact">
      <div class="empty-icon">
        <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">
          <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/>
        </svg>
      </div>
      <p class="empty-title">选择一个联系人</p>
      <p class="empty-desc">从左侧选择会话开始聊天</p>
    </div>

    <!-- 会话界面 -->
    <template v-else>
      <!-- 会话头部 -->
      <div class="chat-header">
        <div class="chat-with">
          <div class="chat-avatar">
            {{ store.activeContact.nickname.charAt(0).toUpperCase() }}
          </div>
          <div class="chat-info">
            <div class="chat-name">{{ store.activeContact.nickname }}</div>
            <div class="chat-sub">
              <span class="chat-dot" :class="store.isConnected ? 'online' : 'offline'" />
              {{ store.isConnected ? '在线' : '离线' }}
              <span class="chat-uid">UID {{ store.activeContact.uid }}</span>
            </div>
          </div>
        </div>
      </div>

      <!-- 消息列表 -->
      <div class="msg-list" ref="msgListRef">
        <div
          v-for="msg in store.activeMessages"
          :key="msg.msgId"
          class="msg-row"
          :class="isMe(msg) ? 'sent' : 'received'"
        >
          <!-- 对方消息显示头像 -->
          <div class="msg-avatar" v-if="!isMe(msg)">
            {{ store.activeContact.nickname.charAt(0).toUpperCase() }}
          </div>

          <div class="msg-body">
            <div class="msg-bubble">
              {{ msg.content }}
            </div>
            <div class="msg-meta">
              <span class="msg-time">{{ formatTime(msg.timestamp) }}</span>
              <span v-if="msg.seqId" class="msg-seq">#{{ msg.seqId }}</span>
              <span v-if="isMe(msg) && msg.confirmed" class="msg-status sent">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor"><polyline points="20 6 9 17 4 12"/></svg>
              </span>
              <span v-if="isMe(msg) && !msg.confirmed" class="msg-status pending">
                <svg width="14" height="14" viewBox="0 0 24 24" fill="currentColor" opacity="0.5"><circle cx="12" cy="12" r="10"/></svg>
              </span>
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
import { useChatStore } from '../stores/chat.js'
import MessageInput from './MessageInput.vue'

const store = useChatStore()
const msgListRef = ref(null)

const isMe = (msg) => msg.fromUid === store.currentUser?.uid

function formatTime(ts) {
  const d = new Date(ts)
  const now = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  const hm = `${pad(d.getHours())}:${pad(d.getMinutes())}`

  if (d.toDateString() === now.toDateString()) return hm
  if (d.getFullYear() === now.getFullYear()) {
    return `${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${hm}`
  }
  return `${d.getFullYear()}/${pad(d.getMonth() + 1)}/${pad(d.getDate())} ${hm}`
}

function handleSend(content) {
  if (!store.activeContact) return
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

/* ══════ 空状态 ══════ */
.empty-state {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
}

.empty-icon {
  opacity: 0.25;
  color: var(--text-muted);
  margin-bottom: 4px;
}

.empty-title {
  font-size: 16px;
  color: var(--text-secondary);
  font-weight: 500;
}

.empty-desc {
  font-size: 13px;
  color: var(--text-muted);
}

/* ══════ 会话头部 ══════ */
.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 20px;
  border-bottom: 1px solid var(--border);
  background: var(--bg-secondary);
}

.chat-with {
  display: flex;
  align-items: center;
  gap: 10px;
}

.chat-avatar {
  width: 36px;
  height: 36px;
  border-radius: var(--radius-full);
  background: var(--accent);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.chat-info {
  line-height: 1.3;
}

.chat-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.chat-sub {
  font-size: 12px;
  color: var(--text-secondary);
  display: flex;
  align-items: center;
  gap: 5px;
}

.chat-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.chat-dot.online {
  background: var(--success);
}

.chat-dot.offline {
  background: var(--text-muted);
}

.chat-uid {
  color: var(--text-muted);
}

/* ══════ 消息列表 ══════ */
.msg-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.msg-row {
  display: flex;
  gap: 8px;
  max-width: 70%;
  animation: slideIn 0.2s ease-out;
}

.msg-row.sent {
  align-self: flex-end;
  flex-direction: row-reverse;
}

.msg-row.received {
  align-self: flex-start;
}

/* 消息头像 */
.msg-avatar {
  width: 28px;
  height: 28px;
  border-radius: var(--radius-full);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 11px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-top: 4px;
}

.msg-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.msg-row.sent .msg-body {
  align-items: flex-end;
}

/* 气泡 */
.msg-bubble {
  padding: 10px 16px;
  font-size: 14px;
  line-height: 1.55;
  word-break: break-word;
  white-space: pre-wrap;
  position: relative;
}

.msg-row.sent .msg-bubble {
  background: var(--accent);
  color: #fff;
  border-radius: 18px 18px 4px 18px;
}

.msg-row.received .msg-bubble {
  background: var(--bg-surface);
  color: var(--text-primary);
  border-radius: 18px 18px 18px 4px;
  border: 1px solid var(--border);
}

/* Meta */
.msg-meta {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 0 4px;
  font-size: 11px;
  color: var(--text-muted);
  opacity: 0;
  transition: opacity var(--transition);
}

.msg-row:hover .msg-meta {
  opacity: 1;
}

.msg-row.sent .msg-meta {
  justify-content: flex-end;
}

.msg-seq {
  font-family: monospace;
  font-size: 10px;
}

.msg-status {
  display: inline-flex;
}

.msg-status.sent {
  color: var(--success);
}

.msg-status.pending {
  color: var(--text-muted);
}
</style>
