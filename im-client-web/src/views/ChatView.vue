<template>
  <div class="chat-layout">
    <!-- 顶部初始连接加载条 -->
    <div v-if="store.loadingHistory" class="top-loading-bar">
      <div class="loading-bar-inner" />
      <span class="loading-bar-text">正在拉取历史消息...</span>
    </div>

    <!-- 左侧 DM 列表 -->
    <aside class="sidebar">
      <!-- 用户资料 -->
      <div class="user-card">
        <div class="user-avatar">
          {{ store.currentUser?.nickname?.charAt(0).toUpperCase() || '?' }}
        </div>
        <div class="user-meta">
          <div class="user-name">{{ store.currentUser?.nickname }}</div>
          <div class="user-sub">
            <span class="status-indicator" :class="connClass" />
            {{ connText }}
          </div>
        </div>
        <button class="btn-icon logout-btn" title="退出登录" @click="handleLogout">
          <svg
            width="18"
            height="18"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
            <polyline points="16 17 21 12 16 7" />
            <line x1="21" y1="12" x2="9" y2="12" />
          </svg>
        </button>
      </div>

      <!-- 联系人面板 -->
      <ContactPanel />

      <!-- 底部调试入口 -->
      <div class="sidebar-footer">
        <button class="debug-link" @click="$emit('open-trace')">
          <svg
            width="14"
            height="14"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
          >
            <circle cx="12" cy="12" r="10" />
            <polyline points="12 6 12 12 16 14" />
          </svg>
          消息追踪
          <span class="debug-badge">DEBUG</span>
        </button>
      </div>
    </aside>

    <!-- 主聊天区 -->
    <main class="main-area">
      <MessagePanel />
    </main>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { ElMessageBox } from 'element-plus'
import { useChatStore, ConnectionState } from '../stores/chat.js'
import ContactPanel from '../components/ContactPanel.vue'
import MessagePanel from '../components/MessagePanel.vue'

const emit = defineEmits(['logout', 'open-trace'])
const store = useChatStore()

const STATUS_CLASS = {
  [ConnectionState.CONNECTED]: 'online',
  [ConnectionState.CONNECTING]: 'connecting',
  [ConnectionState.AUTHENTICATING]: 'connecting',
  [ConnectionState.RECONNECTING]: 'connecting',
  [ConnectionState.DISCONNECTED]: 'offline',
}

const STATUS_LABEL = {
  [ConnectionState.CONNECTED]: '已连接',
  [ConnectionState.CONNECTING]: '连接中...',
  [ConnectionState.AUTHENTICATING]: '鉴权中...',
  [ConnectionState.RECONNECTING]: '重连中...',
  [ConnectionState.DISCONNECTED]: '未连接',
}

const connClass = computed(() => STATUS_CLASS[store.connectionStatus] || 'offline')
const connText = computed(() => STATUS_LABEL[store.connectionStatus] || '未连接')

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定退出登录？', '提示', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'info',
      center: true,
      roundButton: true,
    })
    store.logout()
    emit('logout')
  } catch {
    /* 取消 */
  }
}
</script>

<style scoped>
.chat-layout {
  height: 100%;
  display: flex;
  background: var(--bg-primary);
}

/* ---------- 侧边栏 ---------- */
.sidebar {
  width: 320px;
  display: flex;
  flex-direction: column;
  background: var(--bg-secondary);
  border-right: 1px solid var(--border);
  flex-shrink: 0;
}

/* ---------- 用户卡片 ---------- */
.user-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  border-bottom: 1px solid var(--border);
}

.user-avatar {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-full);
  background: var(--accent);
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.user-meta {
  flex: 1;
  min-width: 0;
}

.user-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.3;
}

.user-sub {
  font-size: 12px;
  color: var(--text-secondary);
  display: flex;
  align-items: center;
  gap: 5px;
}

/* 状态指示器 */
.status-indicator {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.status-indicator.online {
  background: var(--success);
  box-shadow: 0 0 6px var(--success);
}

.status-indicator.connecting {
  background: var(--warning);
  animation: pulse 1s infinite;
}

.status-indicator.offline {
  background: var(--text-muted);
}

.logout-btn {
  color: var(--text-muted);
  flex-shrink: 0;
}

.logout-btn:hover {
  color: var(--danger);
  background: rgba(244, 33, 46, 0.1);
}

/* ---------- 主聊天区 ---------- */
.main-area {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.3;
  }
}

/* ---------- 底部调试入口 ---------- */
.sidebar-footer {
  padding: 8px 12px;
  border-top: 1px solid var(--border);
}

.debug-link {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;
  padding: 8px 12px;
  border-radius: var(--radius);
  font-size: 12px;
  color: var(--text-muted);
  transition: all var(--transition);
}

.debug-link:hover {
  background: var(--bg-hover);
  color: var(--text-secondary);
}

.debug-badge {
  padding: 0 6px;
  border-radius: var(--radius-sm);
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 9px;
  font-weight: 600;
  letter-spacing: 0.3px;
  margin-left: auto;
}

/* ---------- 顶部初始连接加载条 ---------- */
.top-loading-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 16px;
  background: var(--accent-soft);
  font-size: 12px;
  color: var(--accent);
  flex-shrink: 0;
}

.loading-bar-inner {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--accent);
  animation: loadingPulse 1s infinite;
}

.loading-bar-text {
  font-weight: 500;
}

@keyframes loadingPulse {
  0%,
  100% {
    opacity: 1;
    transform: scale(1);
  }
  50% {
    opacity: 0.4;
    transform: scale(0.8);
  }
}
</style>
