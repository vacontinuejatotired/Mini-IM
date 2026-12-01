<template>
  <div class="message-input">
    <div class="input-area">
      <textarea
        ref="textareaRef"
        v-model="content"
        :placeholder="inputPlaceholder"
        :disabled="!isConnected"
        rows="1"
        @input="autoResize"
        @keydown.enter.exact.prevent="onSend"
        @keydown.shift.enter="$nextTick(() => autoResize())"
      />
      <button class="send-btn" :disabled="!content.trim() || !isConnected" title="发送" @click="onSend">
        <svg
          width="20"
          height="20"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <line x1="22" y1="2" x2="11" y2="13" />
          <polygon points="22 2 15 22 11 13 2 9 22 2" />
        </svg>
      </button>
    </div>
    <div class="input-hint">
      <span>{{ isConnected ? 'Enter 发送 · Shift+Enter 换行' : 'WebSocket 未连接' }}</span>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, nextTick } from 'vue'
import { useChatStore } from '../stores/chat.js'

const emit = defineEmits(['send'])
const store = useChatStore()

const content = ref('')
const textareaRef = ref(null)

const isConnected = computed(() => store.isConnected)
const inputPlaceholder = computed(() => (isConnected.value ? '发送消息...' : '等待连接...'))

function autoResize() {
  const el = textareaRef.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = Math.min(el.scrollHeight, 120) + 'px'
}

function onSend(e) {
  if (e && e.type === 'keydown' && e.shiftKey) return
  const text = content.value.trim()
  if (!text || !isConnected.value) return
  emit('send', text)
  content.value = ''
  nextTick(() => {
    if (textareaRef.value) {
      textareaRef.value.style.height = 'auto'
    }
  })
}
</script>

<style scoped>
.message-input {
  padding: 12px 20px 16px;
  border-top: 1px solid var(--border);
  background: var(--bg-secondary);
}

.input-area {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 8px 8px 8px 16px;
  transition:
    border-color var(--transition),
    box-shadow var(--transition);
}

.input-area:focus-within {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft);
}

.input-area textarea {
  flex: 1;
  border: none;
  background: transparent;
  color: var(--text-primary);
  font-size: 14px;
  line-height: 1.5;
  outline: none;
  resize: none;
  padding: 6px 0;
  max-height: 120px;
  font-family: var(--font);
}

.input-area textarea::placeholder {
  color: var(--text-muted);
}

.input-area textarea:disabled {
  opacity: 0.4;
}

.send-btn {
  width: 36px;
  height: 36px;
  border-radius: var(--radius-full);
  background: var(--accent);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: all var(--transition);
}

.send-btn:hover:not(:disabled) {
  background: var(--accent-hover);
  transform: scale(1.05);
}

.send-btn:disabled {
  background: var(--bg-active);
  color: var(--text-muted);
}

.input-hint {
  display: flex;
  justify-content: flex-end;
  margin-top: 4px;
  padding: 0 4px;
}

.input-hint span {
  font-size: 11px;
  color: var(--text-muted);
}
</style>
