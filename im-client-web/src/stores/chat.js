import { defineStore } from 'pinia'
import { ref, computed, watch } from 'vue'
import wsManager from '../ws/index.js'

const SESSION_KEY = 'mini-im-session'

export const useChatStore = defineStore('chat', () => {
  /* ---------- 状态 ---------- */

  // 当前用户
  const currentUser = ref(null)   // { uid, nickname, token }

  // 连接状态
  const connectionStatus = ref('disconnected')

  // 联系人列表
  const contacts = ref([])

  // 当前选中的联系人 UID
  const activeUid = ref(null)

  // 消息 Map: key = sessionKey (uid1_uid2), value = ImMessage[]
  const messages = ref({})

  /* ---------- 计算属性 ---------- */

  const activeContact = computed(() =>
    contacts.value.find(c => c.uid === activeUid.value) || null
  )

  const activeMessages = computed(() => {
    if (!activeUid.value || !currentUser.value) return []
    const key = buildSessionKey(currentUser.value.uid, activeUid.value)
    return messages.value[key] || []
  })

  const isConnected = computed(() => connectionStatus.value === 'connected')

  /* ---------- localStorage 持久化 ---------- */

  function saveSession() {
    if (currentUser.value) {
      localStorage.setItem(SESSION_KEY, JSON.stringify({
        uid: currentUser.value.uid,
        nickname: currentUser.value.nickname,
        token: currentUser.value.token,
        contacts: contacts.value,
      }))
    }
  }

  function loadSession() {
    const raw = localStorage.getItem(SESSION_KEY)
    if (!raw) return null
    try {
      return JSON.parse(raw)
    } catch {
      localStorage.removeItem(SESSION_KEY)
      return null
    }
  }

  function clearSession() {
    localStorage.removeItem(SESSION_KEY)
  }

  /* 自动持久化（currentUser 变化时保存） */
  watch(currentUser, (val) => {
    if (val) saveSession()
  }, { deep: true })

  /* ---------- 操作 ---------- */

  /** 登录成功后初始化 */
  async function initSession(user) {
    currentUser.value = user
    connectionStatus.value = 'connecting'
    saveSession()

    wsManager.connect(user.token)

    // 等待 AUTH 的 ACK
    const unsub = wsManager.on('ack', (msg) => {
      wsManager.setAuthenticated()
      connectionStatus.value = 'connected'
      unsub()
    })

    // 超时保护
    setTimeout(() => {
      if (connectionStatus.value === 'connecting') {
        connectionStatus.value = 'disconnected'
      }
    }, 10000)
  }

  /** 从 localStorage 恢复会话 */
  async function restoreSession() {
    const saved = loadSession()
    if (!saved || !saved.token) return false

    currentUser.value = {
      uid: saved.uid,
      nickname: saved.nickname,
      token: saved.token,
    }
    // 恢复联系人列表
    if (saved.contacts) {
      contacts.value = saved.contacts
    }
    // 重新连接 WebSocket
    connectionStatus.value = 'connecting'

    wsManager.connect(saved.token)

    return new Promise((resolve) => {
      const unsub = wsManager.on('ack', () => {
        wsManager.setAuthenticated()
        connectionStatus.value = 'connected'
        unsub()
        resolve(true)
      })
      // 15 秒超时 → 认为 token 过期
      setTimeout(() => {
        if (connectionStatus.value === 'connecting') {
          connectionStatus.value = 'disconnected'
          logout() // 清理过期 session
          resolve(false)
        }
      }, 15000)
    })
  }

  /** 退出登录 */
  function logout() {
    wsManager.disconnect()
    currentUser.value = null
    connectionStatus.value = 'disconnected'
    contacts.value = []
    activeUid.value = null
    messages.value = {}
    clearSession()
  }

  /** 添加/更新联系人 */
  function upsertContact(uid, nickname) {
    const existing = contacts.value.find(c => c.uid === uid)
    if (existing) {
      existing.nickname = nickname || existing.nickname
      saveSession()
      return existing
    }
    const contact = { uid, nickname: nickname || `用户${uid}`, unread: 0, lastMsg: '' }
    contacts.value.push(contact)
    saveSession()
    return contact
  }

  /** 获取或创建会话 key */
  function getSessionKey(uid1, uid2) {
    return buildSessionKey(uid1, uid2)
  }

  /** 选择联系人 */
  function selectContact(uid) {
    const contact = contacts.value.find(c => c.uid === uid)
    if (contact) {
      contact.unread = 0
    }
    activeUid.value = uid
  }

  /** 添加收到的新消息 */
  function pushMessage(msg) {
    if (!currentUser.value) return

    const key = msg.sessionKey || buildSessionKey(msg.fromUid, msg.toUid)
    if (!messages.value[key]) {
      messages.value[key] = []
    }

    // 去重（通过 msgId）
    if (messages.value[key].some(m => m.msgId === msg.msgId)) {
      return
    }

    messages.value[key].push({
      ...msg,
      timestamp: msg.timestamp || Date.now(),
    })

    // 更新联系人最近消息
    const otherUid = msg.fromUid === currentUser.value.uid ? msg.toUid : msg.fromUid
    const contact = contacts.value.find(c => c.uid === otherUid)
    if (contact) {
      contact.lastMsg = msg.content
      // 未读计数
      if (activeUid.value !== otherUid) {
        contact.unread++
      }
    }
  }

  /** 发送消息 */
  function sendMessage(toUid, content) {
    if (!currentUser.value) return false

    if (!isConnected.value) {
      console.warn('[Chat] 未连接，无法发送')
      return false
    }

    const msgId = crypto.randomUUID?.() || Date.now() + '-' + Math.random().toString(36).slice(2, 8)
    const msg = {
      msgId,
      type: 'CHAT',
      fromUid: currentUser.value.uid,
      toUid,
      content,
      timestamp: Date.now(),
    }

    // 乐观渲染
    pushMessage(msg)
    return wsManager.sendChat(toUid, content)
  }

  /** 消息已确认（ACK），更新 seqId */
  function confirmAck(ackMsg) {
    for (const key in messages.value) {
      const list = messages.value[key]
      const found = list.find(m => m.msgId === ackMsg.msgId)
      if (found) {
        found.seqId = ackMsg.seqId
        found.confirmed = true
        break
      }
    }
  }

  return {
    currentUser,
    connectionStatus,
    contacts,
    activeUid,
    messages,
    activeContact,
    activeMessages,
    isConnected,
    initSession,
    restoreSession,
    logout,
    upsertContact,
    getSessionKey,
    selectContact,
    pushMessage,
    sendMessage,
    confirmAck,
  }
})

function buildSessionKey(uid1, uid2) {
  const min = Math.min(uid1, uid2)
  const max = Math.max(uid1, uid2)
  return `${min}_${max}`
}
