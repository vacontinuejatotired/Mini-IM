<template>
  <div class="contact-panel">
    <!-- 面板头部 -->
    <div class="panel-header">
      <span class="panel-title">会话</span>
      <el-button
        circle
        size="small"
        :icon="Plus"
        @click="showAddDialog = true"
      />
    </div>

    <!-- 搜索 -->
    <div class="search-box">
      <el-input
        v-model="searchQuery"
        placeholder="搜索联系人..."
        :prefix-icon="Search"
        size="small"
        clearable
      />
    </div>

    <!-- 联系人列表 -->
    <div class="contact-list" v-if="filteredContacts.length > 0">
      <div
        v-for="contact in filteredContacts"
        :key="contact.uid"
        class="contact-item"
        :class="{ active: store.activeUid === contact.uid }"
        @click="store.selectContact(contact.uid)"
      >
        <!-- 头像 -->
        <div class="avatar" :class="{ online: true }">
          {{ contact.nickname.charAt(0).toUpperCase() }}
        </div>

        <!-- 信息 -->
        <div class="contact-info">
          <div class="contact-name">
            <span class="name">{{ contact.nickname }}</span>
            <span class="uid">#{{ contact.uid }}</span>
          </div>
          <div class="contact-msg" v-if="contact.lastMsg">
            {{ contact.lastMsg }}
          </div>
        </div>

        <!-- 未读标记 -->
        <div class="contact-meta">
          <el-badge :value="contact.unread" :hidden="!contact.unread" class="badge" />
        </div>
      </div>
    </div>

    <!-- 空状态 -->
    <div class="empty-state" v-else>
      <MessageBox style="width:40px;height:40px;color:var(--text-muted)" />
      <p>{{ searchQuery ? '没有匹配的联系人' : '暂无会话' }}</p>
      <p class="empty-hint" v-if="!searchQuery">点击右上角 + 添加联系人</p>
    </div>

    <!-- 添加联系人对话框 -->
    <el-dialog
      v-model="showAddDialog"
      title="添加联系人"
      width="340px"
      :close-on-click-modal="false"
    >
      <el-form @submit.prevent>
        <el-form-item label="用户 ID">
          <el-input
            v-model.number="newContactUid"
            type="number"
            placeholder="输入对方用户 ID"
            @keyup.enter="addContact"
          />
        </el-form-item>
        <el-form-item label="昵称（可选）">
          <el-input v-model="newContactNick" placeholder="显示名称" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showAddDialog = false">取消</el-button>
        <el-button type="primary" @click="addContact">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { Plus, Search, MessageBox } from '@element-plus/icons-vue'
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
  return store.contacts.filter(c =>
    c.nickname.toLowerCase().includes(q) ||
    String(c.uid).includes(q)
  )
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
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--bg-secondary);
  border-right: 1px solid var(--border);
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 16px 12px;
}

.panel-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
}

.search-box {
  padding: 0 12px 8px;
}

.search-box :deep(.el-input__wrapper) {
  background: var(--bg-tertiary) !important;
  border-radius: 20px;
}

.contact-list {
  flex: 1;
  overflow-y: auto;
  padding: 4px 8px;
}

.contact-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border-radius: var(--radius);
  cursor: pointer;
  transition: background 0.15s;
}

.contact-item:hover {
  background: var(--bg-hover);
}

.contact-item.active {
  background: var(--accent-soft);
}

.avatar {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--accent), #8b5cf6);
  color: #fff;
  font-size: 16px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  position: relative;
}

.avatar.online::after {
  content: '';
  position: absolute;
  bottom: 1px;
  right: 1px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  background: var(--success);
  border: 2px solid var(--bg-secondary);
}

.contact-info {
  flex: 1;
  min-width: 0;
}

.contact-name {
  display: flex;
  align-items: baseline;
  gap: 6px;
  margin-bottom: 2px;
}

.name {
  font-size: 14px;
  font-weight: 500;
  color: var(--text-primary);
}

.uid {
  font-size: 11px;
  color: var(--text-muted);
}

.contact-msg {
  font-size: 12px;
  color: var(--text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.contact-meta {
  flex-shrink: 0;
}

.badge :deep(.el-badge__content) {
  background: var(--danger);
  border: none;
  font-size: 11px;
}

.empty-state {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--text-muted);
  font-size: 13px;
}

.empty-hint {
  font-size: 12px;
  color: var(--text-muted);
  opacity: 0.7;
}
</style>
