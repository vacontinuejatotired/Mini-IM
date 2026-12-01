<template>
  <div class="trace-page">
    <!-- 顶部栏 -->
    <header class="trace-header">
      <button class="btn-icon back-btn" title="返回" @click="$emit('close')">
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
          <line x1="19" y1="12" x2="5" y2="12" />
          <polyline points="12 19 5 12 12 5" />
        </svg>
      </button>
      <div class="trace-title">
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
          <circle cx="12" cy="12" r="10" />
          <polyline points="12 6 12 12 16 14" />
        </svg>
        消息追踪
      </div>
      <span class="trace-badge">DEBUG</span>
    </header>

    <!-- 查询区 -->
    <div class="trace-search">
      <div class="search-row">
        <input
          v-model="msgId"
          class="search-input"
          placeholder="输入消息 msgId 查询流转状态..."
          @keyup.enter="doSearch"
        />
        <button class="btn btn-primary" :disabled="!msgId.trim() || loading" @click="doSearch">
          <span v-if="loading" class="btn-spinner" />
          <span v-else>查询</span>
        </button>
      </div>
      <p class="search-hint">消息 ID 在发送消息后前端生成，可在右下角 hover 查看 seqId 附近</p>
    </div>

    <!-- 最近消息面板 -->
    <div v-if="!loading && !result && !error" class="recent-panel">
      <div class="recent-header" @click="panelCollapsed = !panelCollapsed">
        <svg
          width="16"
          height="16"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
          :class="['recent-chevron', { collapsed: panelCollapsed }]"
        >
          <polyline points="9 18 15 12 9 6" />
        </svg>
        <span class="recent-title">最近消息</span>
        <span v-if="recentLoading" class="recent-spinner" />
        <span v-else class="recent-count">{{ recentMessages.length }}</span>
      </div>

      <div v-if="!panelCollapsed" class="recent-body">
        <!-- 加载中 -->
        <div v-if="recentLoading" class="recent-loading">正在加载...</div>

        <!-- 空 -->
        <div v-else-if="recentMessages.length === 0" class="recent-empty">暂无消息记录</div>

        <!-- 列表 -->
        <div v-else class="recent-list">
          <div
            v-for="(msg, idx) in recentMessages"
            :key="msg.msgId || idx"
            class="recent-row"
            :title="`点击查询追踪 — ${msg.msgId}`"
            @click="selectRecent(msg.msgId)"
          >
            <span class="recent-id mono">{{ msg.msgId.slice(0, 12) }}…</span>
            <span class="recent-arrow">{{ msg.fromUid }}→{{ msg.toUid }}</span>
            <span class="recent-preview">{{ msg.contentPreview ?? '—' }}</span>
            <span class="recent-time">{{ shortTime(msg.createdAt) }}</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 错误状态 -->
    <div v-if="error" class="trace-error">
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
        <circle cx="12" cy="12" r="10" />
        <line x1="15" y1="9" x2="9" y2="15" />
        <line x1="9" y1="9" x2="15" y2="15" />
      </svg>
      <span>{{ error }}</span>
    </div>

    <!-- 结果 -->
    <div v-if="result" class="trace-result">
      <!-- 元数据卡片 -->
      <div class="meta-card">
        <div class="meta-row">
          <span class="meta-label">消息 ID</span>
          <code class="meta-value mono">{{ result.msgId }}</code>
          <button class="btn-icon copy-btn" title="复制 msgId" @click="copyMsgId">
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
              <rect x="9" y="9" width="13" height="13" rx="2" ry="2" />
              <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" />
            </svg>
          </button>
        </div>

        <!-- 消息内容（从 CONTENT 追踪事件提取） -->
        <div v-if="messageContent !== null" class="content-section">
          <div class="content-label">消息内容</div>
          <div class="content-body">{{ messageContent }}</div>
        </div>

        <div class="meta-grid">
          <div class="meta-item">
            <span class="meta-label">发送者</span>
            <span class="meta-value">{{ result.fromUid ?? '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">接收者</span>
            <span class="meta-value">{{ result.toUid ?? '-' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label">当前状态</span>
            <span class="state-tag" :class="stateClass(result.currentState)">
              {{ result.currentState }}
            </span>
          </div>
          <div class="meta-item">
            <span class="meta-label">事件数</span>
            <span class="meta-value">{{ result.states.length }}</span>
          </div>
        </div>
      </div>

      <!-- 时序图 -->
      <div class="timeline">
        <div class="timeline-header">
          <h3>事件时序</h3>
          <span class="timeline-total">{{ result.states.length }} 个事件</span>
        </div>

        <div class="timeline-list">
          <div v-for="(event, idx) in result.states" :key="idx" class="timeline-item" :class="stateClass(event.state)">
            <!-- 时间轴节点 -->
            <div class="tl-node">
              <div class="tl-dot" />
              <div v-if="idx < result.states.length - 1" class="tl-line" />
            </div>

            <!-- 内容 -->
            <div class="tl-content">
              <div class="tl-top">
                <span class="tl-state">{{ event.state }}</span>
                <span class="tl-component">{{ event.component }}</span>
              </div>
              <div v-if="event.detail" class="tl-detail">{{ event.detail }}</div>
              <div class="tl-time">{{ formatTime(event.timestamp) }}</div>
            </div>

            <!-- 耗时 -->
            <div v-if="idx > 0" class="tl-duration">
              <span class="duration-badge">+{{ calcDuration(result.states[idx - 1].timestamp, event.timestamp) }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 空状态 -->
    <div v-if="!result && !error && !loading" class="trace-empty">
      <svg
        width="48"
        height="48"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.5"
        stroke-linecap="round"
        stroke-linejoin="round"
        style="color: var(--text-muted); opacity: 0.3"
      >
        <circle cx="12" cy="12" r="10" />
        <polyline points="12 6 12 12 16 14" />
      </svg>
      <p>输入消息 ID 查看追踪信息</p>
      <p class="empty-hint">消息流转每个阶段的耗时和状态一目了然</p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { getTrace, getRecentMessages } from '../api/trace.js'

defineEmits(['close'])

const msgId = ref('')
const loading = ref(false)
const error = ref('')
const result = ref(null)

// 最近消息面板
const recentMessages = ref([])
const recentLoading = ref(false)
const panelCollapsed = ref(false)

// 从追踪事件中提取消息内容
const messageContent = computed(() => {
  if (!result.value?.states) return null
  const contentEvent = result.value.states.find((e) => e.state === 'CONTENT')
  return contentEvent?.detail ?? null
})

async function doSearch() {
  const id = msgId.value.trim()
  if (!id) return

  loading.value = true
  error.value = ''
  result.value = null

  try {
    const data = await getTrace(id)
    result.value = data
  } catch (e) {
    error.value = e.message || '查询失败'
  } finally {
    loading.value = false
  }
}

/** 加载最近消息列表 */
async function loadRecentMessages() {
  recentLoading.value = true
  try {
    recentMessages.value = await getRecentMessages(20)
  } catch (e) {
    // 静默失败，不影响主流程
  } finally {
    recentLoading.value = false
  }
}

/** 点击最近消息行 → 填入 msgId 并触发查询 */
function selectRecent(msgIdStr) {
  msgId.value = msgIdStr
  doSearch()
}

/** 格式化时间戳为短字符串 */
function shortTime(ts) {
  if (!ts) return ''
  // ts 来自后端 format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"))
  return ts.substring(5) // 去掉 "MM-dd " 前缀，只留 "HH:mm:ss"
}

function copyMsgId() {
  if (!result.value) return
  navigator.clipboard
    .writeText(result.value.msgId)
    .then(() => {
      ElMessage.success('已复制 msgId')
    })
    .catch(() => {
      ElMessage.warning('复制失败，请手动复制')
    })
}

function stateClass(state) {
  if (!state) return ''
  // 成功态
  if (state === '已投递' || state === '已发送ACK') return 'state-success'
  // 失败态
  if (state === '处理失败' || state === '路由失败' || state === '投递失败' || state === '超时') return 'state-danger'
  // 进行中
  if (state === '已持久化' || state === '解码完成' || state === '已路由') return 'state-info'
  return 'state-default'
}

function formatTime(ts) {
  const d = new Date(ts)
  const pad = (n) => String(n).padStart(2, '0')
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}.${String(d.getMilliseconds()).padStart(3, '0')}`
}

function calcDuration(prev, cur) {
  const diff = cur - prev
  if (diff < 1000) return `${diff}ms`
  return `${(diff / 1000).toFixed(1)}s`
}

// 页面加载后自动拉取最近消息
onMounted(() => {
  loadRecentMessages()
})
</script>

<style scoped>
.trace-page {
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--bg-primary);
  overflow: hidden;
}

/* ══════ 顶部栏 ══════ */
.trace-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 20px;
  border-bottom: 1px solid var(--border);
  background: var(--bg-secondary);
}

.trace-title {
  flex: 1;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
  display: flex;
  align-items: center;
  gap: 8px;
}

.trace-badge {
  padding: 2px 10px;
  border-radius: var(--radius-full);
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.back-btn {
  width: 34px;
  height: 34px;
}

/* ══════ 查询区 ══════ */
.trace-search {
  padding: 20px 20px 16px;
  border-bottom: 1px solid var(--border);
}

.search-row {
  display: flex;
  gap: 10px;
}

.search-input {
  flex: 1;
  height: 42px;
  font-family: var(--font);
  font-size: 14px;
}

.search-hint {
  margin-top: 8px;
  font-size: 12px;
  color: var(--text-muted);
}

.btn-spinner {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(255, 255, 255, 0.3);
  border-top-color: #fff;
  border-radius: 50%;
  animation: spin 0.6s linear infinite;
  display: inline-block;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

/* ══════ 错误 ══════ */
.trace-error {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 16px 20px 0;
  padding: 12px 16px;
  border-radius: var(--radius);
  background: rgba(244, 33, 46, 0.08);
  color: var(--danger);
  font-size: 13px;
}

/* ══════ 结果区 ══════ */
.trace-result {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
}

/* ══════ 元数据卡片 ══════ */
.meta-card {
  background: var(--bg-secondary);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 16px 20px;
  margin-bottom: 20px;
}

.meta-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border);
  margin-bottom: 12px;
}

/* ══════ 消息内容 ══════ */
.content-section {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 12px 16px;
  margin-bottom: 12px;
}

.content-label {
  font-size: 11px;
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.3px;
  margin-bottom: 6px;
}

.content-body {
  font-size: 14px;
  color: var(--text-primary);
  line-height: 1.55;
  word-break: break-word;
  white-space: pre-wrap;
  font-family: 'SF Mono', 'Fira Code', 'Cascadia Code', monospace;
}

.mono {
  font-family: 'SF Mono', 'Fira Code', 'Cascadia Code', monospace;
  font-size: 13px;
  color: var(--accent);
  word-break: break-all;
  font-weight: 500;
}

.copy-btn {
  flex-shrink: 0;
  color: var(--text-muted);
}

.copy-btn:hover {
  color: var(--text-primary);
}

.meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.meta-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.meta-label {
  font-size: 11px;
  color: var(--text-muted);
  text-transform: uppercase;
  letter-spacing: 0.3px;
}

.meta-value {
  font-size: 14px;
  color: var(--text-primary);
  font-weight: 500;
}

/* 状态标签 */
.state-tag {
  display: inline-flex;
  align-items: center;
  padding: 2px 10px;
  border-radius: var(--radius-full);
  font-size: 12px;
  font-weight: 600;
}

.state-tag.state-success {
  background: rgba(0, 186, 124, 0.12);
  color: var(--success);
}

.state-tag.state-danger {
  background: rgba(244, 33, 46, 0.12);
  color: var(--danger);
}

.state-tag.state-info {
  background: rgba(255, 107, 53, 0.12);
  color: var(--accent);
}

.state-tag.state-default {
  background: var(--bg-surface);
  color: var(--text-secondary);
}

/* ══════ 时序图 ══════ */
.timeline-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.timeline-header h3 {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.timeline-total {
  font-size: 12px;
  color: var(--text-muted);
}

.timeline-list {
  display: flex;
  flex-direction: column;
}

.timeline-item {
  display: flex;
  gap: 12px;
  padding-bottom: 4px;
  position: relative;
}

/* 节点 */
.tl-node {
  display: flex;
  flex-direction: column;
  align-items: center;
  width: 20px;
  flex-shrink: 0;
}

.tl-dot {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: var(--bg-surface);
  border: 2px solid var(--text-muted);
  flex-shrink: 0;
  margin-top: 3px;
}

.timeline-item.state-success .tl-dot {
  background: var(--success);
  border-color: var(--success);
  box-shadow: 0 0 8px rgba(0, 186, 124, 0.3);
}

.timeline-item.state-danger .tl-dot {
  background: var(--danger);
  border-color: var(--danger);
  box-shadow: 0 0 8px rgba(244, 33, 46, 0.3);
}

.timeline-item.state-info .tl-dot {
  background: var(--accent);
  border-color: var(--accent);
  box-shadow: 0 0 8px rgba(255, 107, 53, 0.3);
}

.tl-line {
  width: 2px;
  flex: 1;
  background: var(--border);
  min-height: 24px;
}

/* 内容 */
.tl-content {
  flex: 1;
  min-width: 0;
  padding-bottom: 16px;
}

.tl-top {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 2px;
}

.tl-state {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.timeline-item.state-success .tl-state {
  color: var(--success);
}
.timeline-item.state-danger .tl-state {
  color: var(--danger);
}
.timeline-item.state-info .tl-state {
  color: var(--accent);
}

.tl-component {
  font-size: 11px;
  color: var(--text-muted);
  padding: 1px 8px;
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
}

.tl-detail {
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 2px;
  font-family: 'SF Mono', 'Fira Code', 'Cascadia Code', monospace;
}

.tl-time {
  font-size: 11px;
  color: var(--text-muted);
}

/* 耗时 */
.tl-duration {
  width: 60px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  padding-bottom: 16px;
}

.duration-badge {
  font-size: 10px;
  color: var(--text-muted);
  font-family: 'SF Mono', 'Fira Code', monospace;
  padding: 1px 6px;
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
}

/* ══════ 空状态 ══════ */
.trace-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--text-secondary);
  font-size: 14px;
}

.empty-hint {
  font-size: 12px;
  color: var(--text-muted);
}

/* ══════ 最近消息面板 ══════ */
.recent-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-bottom: 1px solid var(--border);
}

.recent-header {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  cursor: pointer;
  user-select: none;
  background: var(--bg-secondary);
  border-bottom: 1px solid var(--border);
  flex-shrink: 0;
}

.recent-header:hover {
  background: var(--bg-surface);
}

.recent-chevron {
  transition: transform 0.2s;
  color: var(--text-muted);
}

.recent-chevron.collapsed {
  transform: rotate(-90deg);
}

.recent-title {
  flex: 1;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.recent-spinner {
  width: 14px;
  height: 14px;
  border: 2px solid var(--border);
  border-top-color: var(--accent);
  border-radius: 50%;
  animation: spin 0.6s linear infinite;
}

.recent-count {
  font-size: 11px;
  color: var(--text-muted);
  padding: 0 6px;
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
}

.recent-body {
  flex: 1;
  overflow-y: auto;
}

.recent-loading,
.recent-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 20px;
  font-size: 13px;
  color: var(--text-muted);
}

.recent-list {
  display: flex;
  flex-direction: column;
}

.recent-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 20px;
  cursor: pointer;
  transition: background 0.15s;
  border-bottom: 1px solid var(--border);
  min-height: 36px;
}

.recent-row:hover {
  background: var(--bg-surface);
}

.recent-row:active {
  background: var(--accent-soft);
}

.recent-id {
  width: 100px;
  flex-shrink: 0;
  font-size: 12px;
  color: var(--accent);
}

.recent-arrow {
  width: 52px;
  flex-shrink: 0;
  font-size: 11px;
  color: var(--text-muted);
  font-family: 'SF Mono', 'Fira Code', monospace;
}

.recent-preview {
  flex: 1;
  font-size: 13px;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  min-width: 0;
}

.recent-time {
  width: 64px;
  flex-shrink: 0;
  font-size: 11px;
  color: var(--text-muted);
  text-align: right;
  font-family: 'SF Mono', 'Fira Code', monospace;
}
</style>
