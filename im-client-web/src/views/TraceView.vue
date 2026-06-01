<template>
  <div class="trace-page">
    <!-- 顶部栏 -->
    <header class="trace-header">
      <button class="btn-icon back-btn" @click="$emit('close')" title="返回">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <line x1="19" y1="12" x2="5" y2="12"/><polyline points="12 19 5 12 12 5"/>
        </svg>
      </button>
      <div class="trace-title">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>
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

    <!-- 错误状态 -->
    <div class="trace-error" v-if="error">
      <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
        <circle cx="12" cy="12" r="10"/><line x1="15" y1="9" x2="9" y2="15"/><line x1="9" y1="9" x2="15" y2="15"/>
      </svg>
      <span>{{ error }}</span>
    </div>

    <!-- 结果 -->
    <div class="trace-result" v-if="result">
      <!-- 元数据卡片 -->
      <div class="meta-card">
        <div class="meta-row">
          <span class="meta-label">消息 ID</span>
          <code class="meta-value mono">{{ result.msgId }}</code>
          <button class="btn-icon copy-btn" @click="copyMsgId" title="复制 msgId">
            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <rect x="9" y="9" width="13" height="13" rx="2" ry="2"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/>
            </svg>
          </button>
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
          <div
            v-for="(event, idx) in result.states"
            :key="idx"
            class="timeline-item"
            :class="stateClass(event.state)"
          >
            <!-- 时间轴节点 -->
            <div class="tl-node">
              <div class="tl-dot" />
              <div class="tl-line" v-if="idx < result.states.length - 1" />
            </div>

            <!-- 内容 -->
            <div class="tl-content">
              <div class="tl-top">
                <span class="tl-state">{{ event.state }}</span>
                <span class="tl-component">{{ event.component }}</span>
              </div>
              <div class="tl-detail" v-if="event.detail">{{ event.detail }}</div>
              <div class="tl-time">{{ formatTime(event.timestamp) }}</div>
            </div>

            <!-- 耗时 -->
            <div class="tl-duration" v-if="idx > 0">
              <span class="duration-badge">+{{ calcDuration(result.states[idx - 1].timestamp, event.timestamp) }}</span>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 空状态 -->
    <div class="trace-empty" v-if="!result && !error && !loading">
      <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" style="color:var(--text-muted);opacity:0.3;">
        <circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>
      </svg>
      <p>输入消息 ID 查看追踪信息</p>
      <p class="empty-hint">消息流转每个阶段的耗时和状态一目了然</p>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getTrace } from '../api/trace.js'

defineEmits(['close'])

const msgId = ref('')
const loading = ref(false)
const error = ref('')
const result = ref(null)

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

function copyMsgId() {
  if (!result.value) return
  navigator.clipboard.writeText(result.value.msgId).then(() => {
    ElMessage.success('已复制 msgId')
  }).catch(() => {
    ElMessage.warning('复制失败，请手动复制')
  })
}

function stateClass(state) {
  if (!state) return ''
  const s = state.toUpperCase()
  if (s === 'DELIVERED_TO_USER' || s === 'ACK_SENT') return 'state-success'
  if (s === 'FAILED' || s === 'TIMEOUT') return 'state-danger'
  if (s === 'PERSISTED' || s === 'DECODED' || s === 'ROUTED') return 'state-info'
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
  to { transform: rotate(360deg); }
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

.timeline-item.state-success .tl-state { color: var(--success); }
.timeline-item.state-danger .tl-state { color: var(--danger); }
.timeline-item.state-info .tl-state { color: var(--accent); }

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
</style>