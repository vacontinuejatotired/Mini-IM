<template>
  <div class="contact-panel">
    <!-- 搜索 + 添加 -->
    <div class="panel-toolbar">
      <div class="search-wrap">
        <svg
          class="search-icon"
          width="16"
          height="16"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          stroke-linecap="round"
          stroke-linejoin="round"
        >
          <circle cx="11" cy="11" r="8" />
          <line x1="21" y1="21" x2="16.65" y2="16.65" />
        </svg>
        <input v-model="searchQuery" class="search-input" placeholder="搜索联系人..." type="text" />
      </div>
      <button class="btn-icon add-btn" title="添加联系人" @click="showAddDialog = true">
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
          <line x1="12" y1="5" x2="12" y2="19" />
          <line x1="5" y1="12" x2="19" y2="12" />
        </svg>
      </button>
    </div>

    <!-- DM 列表 -->
    <div v-if="filteredContacts.length > 0" class="dm-list">
      <div
        v-for="contact in filteredContacts"
        :key="contact.uid"
        class="dm-item"
        :class="{ active: store.activeUid === contact.uid }"
        @click="store.selectContact(contact.uid)"
      >
        <!-- 头像 -->
        <div class="dm-avatar">{{ contact.nickname.charAt(0).toUpperCase() }}</div>

        <!-- 内容 -->
        <div class="dm-content">
          <div class="dm-top">
            <span class="dm-name">{{ contact.nickname }}</span>
          </div>
          <div v-if="contact.lastMsg" class="dm-preview">
            {{ contact.lastMsg }}
          </div>
        </div>

        <!-- Meta -->
        <div class="dm-meta">
          <span v-if="contact.lastTime" class="dm-time">{{ contact.lastTime }}</span>
          <div v-if="contact.unread" class="dm-unread">{{ contact.unread }}</div>
        </div>
      </div>
    </div>

    <!-- 空状态 -->
    <div v-else class="dm-empty">
      <svg
        width="32"
        height="32"
        viewBox="0 0 24 24"
        fill="none"
        stroke="currentColor"
        stroke-width="1.5"
        stroke-linecap="round"
        stroke-linejoin="round"
        style="color: var(--text-muted); opacity: 0.4"
      >
        <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" />
      </svg>
      <p>{{ searchQuery ? '没有匹配的联系人' : '暂无会话' }}</p>
      <button v-if="!searchQuery" class="link-btn" @click="showAddDialog = true">添加第一个联系人</button>
    </div>

    <!-- 添加联系人对话框 -->
    <el-dialog v-model="showAddDialog" title="添加联系人" width="360px" :close-on-click-modal="false" top="30vh">
      <div class="add-dialog-body">
        <div class="field">
          <label class="field-label">用户 ID</label>
          <input v-model.number="newContactUid" type="number" placeholder="输入对方用户 ID" />
        </div>
        <div class="field">
          <label class="field-label">显示名称</label>
          <input v-model="newContactNick" type="text" placeholder="给自己看的备注名" />
        </div>
      </div>
      <template #footer>
        <button class="btn btn-ghost" @click="showAddDialog = false">取消</button>
        <button class="btn btn-primary" @click="addContact">确认添加</button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { useChatStore } from '../stores/chat.js'

const store = useChatStore()

const searchQuery = ref('')
const showAddDialog = ref(false)
const newContactUid = ref(null)
const newContactNick = ref('')

const filteredContacts = computed(() => {
  if (!searchQuery.value) return store.contacts
  const q = searchQuery.value.toLowerCase()
  return store.contacts.filter((c) => c.nickname.toLowerCase().includes(q) || String(c.uid).includes(q))
})

function addContact() {
  if (!newContactUid.value) {
    ElMessage.warning('请输入用户 ID')
    return
  }
  const uid = Number(newContactUid.value)
  if (uid === store.currentUser?.uid) {
    ElMessage.warning('不能添加自己')
    return
  }
  store.upsertContact(uid, newContactNick.value || `用户${uid}`)
  store.selectContact(uid)
  showAddDialog.value = false
  newContactUid.value = null
  newContactNick.value = ''
  ElMessage.success('已添加联系人')
}
</script>

<style scoped>
.contact-panel {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

/* ---------- 工具栏 ---------- */
.panel-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
}

.search-wrap {
  flex: 1;
  position: relative;
}

.search-icon {
  position: absolute;
  left: 12px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--text-muted);
  pointer-events: none;
}

.search-input {
  width: 100%;
  height: 36px;
  padding: 0 12px 0 36px;
  background: var(--bg-surface);
  border: 1px solid transparent;
  border-radius: var(--radius-full);
  font-size: 13px;
  color: var(--text-primary);
}

.search-input:focus {
  border-color: var(--accent);
  background: var(--bg-hover);
}

.search-input::placeholder {
  color: var(--text-muted);
}

.add-btn {
  flex-shrink: 0;
}

/* ---------- DM 列表 ---------- */
.dm-list {
  flex: 1;
  overflow-y: auto;
  padding: 0 8px 8px;
}

.dm-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--radius);
  cursor: pointer;
  transition: background var(--transition);
  animation: fadeIn 0.2s ease-out;
}

.dm-item:hover {
  background: var(--bg-hover);
}

.dm-item.active {
  background: var(--bg-active);
}

.dm-avatar {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-full);
  background: var(--accent);
  color: #fff;
  font-size: 15px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.dm-content {
  flex: 1;
  min-width: 0;
}

.dm-top {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 2px;
}

.dm-name {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary);
}

.dm-preview {
  font-size: 13px;
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.dm-meta {
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.dm-time {
  font-size: 11px;
  color: var(--text-muted);
}

.dm-unread {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: var(--radius-full);
  background: var(--accent);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

/* ---------- 空状态 ---------- */
.dm-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  padding: 40px 20px;
  text-align: center;
  color: var(--text-muted);
  font-size: 13px;
}

.link-btn {
  color: var(--accent);
  font-size: 13px;
  font-weight: 500;
}

.link-btn:hover {
  color: var(--accent-hover);
}

/* ---------- 添加对话框 ---------- */
.add-dialog-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.add-dialog-body .field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.add-dialog-body .field-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
}

.add-dialog-body input {
  width: 100%;
}
</style>
