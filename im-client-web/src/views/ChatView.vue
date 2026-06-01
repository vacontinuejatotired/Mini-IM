<template>
  <div class="chat-layout">
    <!-- 侧边栏 -->
    <aside class="sidebar">
      <!-- 用户信息 -->
      <div class="user-profile">
        <div class="user-avatar">
          {{ store.currentUser?.nickname?.charAt(0).toUpperCase() || '?' }}
        </div>
        <div class="user-info">
          <div class="user-name">{{ store.currentUser?.nickname }}</div>
          <div class="user-uid">UID: {{ store.currentUser?.uid }}</div>
        </div>
        <el-tooltip content="退出登录" placement="bottom">
          <el-button
            circle
            size="small"
            :icon="SwitchButton"
            class="logout-btn"
            @click="handleLogout"
          />
        </el-tooltip>
      </div>

      <!-- 连接状态 -->
      <div class="conn-bar" :class="connClass">
        <span class="conn-dot" />
        <span class="conn-text">{{ connText }}</span>
      </div>

      <!-- 联系人 -->
      <ContactPanel />
    </aside>

    <!-- 主聊天区 -->
    <main class="main-area">
      <MessagePanel />
    </main>
  </div>
</template>

<script setup>
import { computed, onMounted, onUnmounted } from 'vue'
import { SwitchButton } from '@element-plus/icons-vue'
import { ElMessageBox, ElMessage } from 'element-plus'
import { useChatStore, ConnectionState } from '../stores/chat.js'
import wsManager from '../ws/index.js'
import ContactPanel from '../components/ContactPanel.vue'
import MessagePanel from '../components/MessagePanel.vue'

const emit = defineEmits(['logout'])
const store = useChatStore()

// 连接状态 → CSS 类名映射
const STATUS_CLASS = {
  [ConnectionState.CONNECTED]: 'online',
  [ConnectionState.CONNECTING]: 'connecting',
  [ConnectionState.AUTHENTICATING]: 'connecting',
  [ConnectionState.RECONNECTING]: 'connecting',
  [ConnectionState.DISCONNECTED]: 'offline',
}

// 连接状态 → 展示文本映射
const STATUS_LABEL = {
  [ConnectionState.CONNECTED]: '已连接',
  [ConnectionState.CONNECTING]: '连接中...',
  [ConnectionState.AUTHENTICATING]: '鉴权中...',
  [ConnectionState.RECONNECTING]: '重连中...',
  [ConnectionState.DISCONNECTED]: '未连接',
}

const connClass = computed(() =>
  STATUS_CLASS[store.connectionStatus] || 'offline'
)

const connText = computed(() =>
  STATUS_LABEL[store.connectionStatus] || '未连接'
)

// 注册 WebSocket 事件
const unsubscribes = []

onMounted(() => {
  // 收到聊天消息
  unsubscribes.push(
    wsManager.on('chat', (msg) => {
      store.pushMessage(msg)
    })
  )

  // 消息 ACK 确认
  unsubscribes.push(
    wsManager.on('ack', (msg) => {
      store.confirmAck(msg)
    })
  )

  // 系统/错误消息 → 展示给用户
  unsubscribes.push(
    wsManager.on('system', (msg) => {
      let text = msg.content
      // 尝试解析 JSON 格式的 error
      try {
        const parsed = JSON.parse(msg.content)
        text = parsed.message || parsed.code || text
      } catch { /* 纯文本 */ }
      ElMessage.error('系统消息: ' + text)
    })
  )

  // 连接状态变化
  unsubscribes.push(
    wsManager.on('disconnected', () => {
      ElMessage.warning('WebSocket 已断开，正在重连...')
    })
  )

  unsubscribes.push(
    wsManager.on('reconnecting', (attempt) => {
      if (attempt > 1) {
        ElMessage.info(`正在重连 (第 ${attempt} 次)...`)
      }
    })
  )

  unsubscribes.push(
    wsManager.on('reconnect_failed', () => {
      ElMessage.error('重连失败，请刷新页面重新登录')
    })
  )
})

onUnmounted(() => {
  unsubscribes.forEach(fn => fn())
})

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定退出登录？', '提示', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'info',
    })
    store.logout()
    emit('logout')
  } catch {
    // 取消
  }
}
</script>

<style scoped>
.chat-layout {
  height: 100%;
  display: flex;
  background: var(--bg-primary);
}

.sidebar {
  width: 300px;
  display: flex;
  flex-direction: column;
  background: var(--bg-secondary);
  border-right: 1px solid var(--border);
  flex-shrink: 0;
}

.user-profile {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px;
  border-bottom: 1px solid var(--border);
}

.user-avatar {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--accent), #8b5cf6);
  color: #fff;
  font-size: 17px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.user-info {
  flex: 1;
  min-width: 0;
}

.user-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.user-uid {
  font-size: 11px;
  color: var(--text-muted);
}

.logout-btn {
  flex-shrink: 0;
}

.conn-bar {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  font-size: 12px;
  border-bottom: 1px solid var(--border);
}

.conn-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.conn-bar.online {
  color: var(--success);
}
.conn-bar.online .conn-dot {
  background: var(--success);
  box-shadow: 0 0 6px var(--success);
}

.conn-bar.connecting {
  color: var(--warning);
}
.conn-bar.connecting .conn-dot {
  background: var(--warning);
  animation: pulse 1s infinite;
}

.conn-bar.offline {
  color: var(--text-muted);
}
.conn-bar.offline .conn-dot {
  background: var(--text-muted);
}

@keyframes pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.3; }
}

.main-area {
  flex: 1;
  min-width: 0;
}
</style>
