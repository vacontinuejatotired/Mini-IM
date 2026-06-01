<template>
  <div class="message-input">
    <div class="input-wrapper">
      <el-input
        ref="inputRef"
        v-model="content"
        type="textarea"
        :rows="2"
        :autosize="{ minRows: 2, maxRows: 6 }"
        :placeholder="inputPlaceholder"
        :disabled="!isConnected"
        @keydown.enter.exact="onSend"
        @keydown.shift.enter="onShiftEnter"
      />
    </div>
    <div class="input-actions">
      <span class="input-tip">{{ isConnected ? 'Enter 发送' : '等待连接...' }}</span>
      <el-button
        type="primary"
        :disabled="!content.trim() || !isConnected"
        @click="onSend"
      >
        <Promotion style="margin-right:4px;width:16px;height:16px" /> 发送
      </el-button>
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { Promotion } from '@element-plus/icons-vue'
import { useChatStore } from '../stores/chat.js'

const emit = defineEmits(['send'])
const store = useChatStore()

const content = ref('')
const inputRef = ref(null)

const isConnected = computed(() => store.isConnected)
const inputPlaceholder = computed(() =>
  isConnected.value
    ? '输入消息，Enter 发送，Shift+Enter 换行'
    : 'WebSocket 未连接，请等待...'
)

function onSend() {
  const text = content.value.trim()
  if (!text || !isConnected.value) return
  emit('send', text)
  content.value = ''
  inputRef.value?.focus()
}

function onShiftEnter() {
  // textarea 默认行为插入换行
}
</script>

<style scoped>
.message-input {
  padding: 12px 20px 16px;
  border-top: 1px solid var(--border);
  background: var(--bg-secondary);
}

.input-wrapper {
  margin-bottom: 8px;
}

.input-wrapper :deep(.el-textarea__inner) {
  background: var(--bg-tertiary);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  color: var(--text-primary);
  font-size: 14px;
  line-height: 1.5;
  padding: 10px 14px;
  resize: none;
}

.input-wrapper :deep(.el-textarea__inner:focus) {
  border-color: var(--accent);
}

.input-wrapper :deep(.el-textarea__inner:disabled) {
  opacity: 0.5;
  cursor: not-allowed;
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.input-tip {
  font-size: 12px;
  color: var(--text-muted);
}
</style>
