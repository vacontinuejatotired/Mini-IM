import { defineStore } from 'pinia'
import { ref, computed, watch } from 'vue'
import wsManager from '../ws/index.js'

const SESSION_KEY = 'mini-im-session'

// 连接状态枚举（不再硬编码中文，UI 层根据状态决定展示）
const ConnectionState = {
  DISCONNECTED: 'disconnected',
  CONNECTING: 'connecting',      // WebSocket 正在建立
  AUTHENTICATING: 'authenticating', // 已连接，等待 ACK
  CONNECTED: 'connected',        // 鉴权通过
  RECONNECTING: 'reconnecting',  // 断线重连中
}

export { ConnectionState }

export const useChatStore = defineStore('chat', () => {
  /* ---------- 状态 ---------- */

  const currentUser = ref(null)
  const connectionStatus = ref(ConnectionState.DISCONNECTED)
  const contacts = ref([])
  const activeUid = ref(null)
  const messages = ref({})

  // 全局 wsManager 事件监听器（只需注册一次）
  let wsHandlersInitialized = false

  /* ---------- 计算属性 ---------- */

  const activeContact = computed(() =>
    contacts.value.find(c => c.uid === activeUid.value) || null
  )

  const activeMessages = computed(() => {
    if (!activeUid.value || !currentUser.value) return []
    const key = buildSessionKey(currentUser.value.uid, activeUid.value)
    return messages.value[key] || []
  })

  const isConnected = computed(() => connectionStatus.value === ConnectionState.CONNECTED)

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

  watch(currentUser, (val) => {
    if (val) saveSession()
  }, { deep: true })

  /* ---------- wsManager 事件绑定 ---------- */

  function initWSHandlers() {
    if (wsHandlersInitialized) return
    wsHandlersInitialized = true

    // WebSocket 连接已建立（TCP 层面），等待 AUTH 鉴权
    wsManager.on('connected', () => {
      connectionStatus.value = ConnectionState.AUTHENTICATING
    })

    // AUTH 鉴权成功
    wsManager.on('authenticated', () => {
      connectionStatus.value = ConnectionState.CONNECTED
    })

    // WebSocket 断开
    wsManager.on('disconnected', () => {
      // 如果当前是已连接或鉴权中状态，才切换为断开
      // （避免覆盖 "connecting" 状态）
      if (connectionStatus.value === ConnectionState.CONNECTED
        || connectionStatus.value === ConnectionState.AUTHENTICATING) {
        connectionStatus.value = ConnectionState.DISCONNECTED
      }
    })

    // 收到聊天消息（来自其他用户）
    wsManager.on('chat', (msg) => {
      console.log('[TRACE] chat.js(chat事件): 当前位置=chat.js, msgId=%s, fromUid=%s, 接下来=pushMessage() 加入消息列表', msg.msgId, msg.fromUid)
      pushMessage(msg)
    })

    // 收到 ACK（服务端确认消息已落库）
    wsManager.on('ack', (msg) => {
      console.log('[TRACE] chat.js(ack事件): 当前位置=chat.js, msgId=%s, 接下来=confirmAck() 标记已确认', msg.msgId)
      confirmAck(msg)
    })

    // 正在重连
    wsManager.on('reconnecting', () => {
      connectionStatus.value = ConnectionState.RECONNECTING
    })

    // 重连失败（不再尝试）
    wsManager.on('reconnect_failed', () => {
      connectionStatus.value = ConnectionState.DISCONNECTED
    })
  }

  /* ---------- 操作 ---------- */

  function startConnection(token) {
    initWSHandlers()
    connectionStatus.value = ConnectionState.CONNECTING
    wsManager.connect(token)
  }

  /** 登录成功后初始化 */
  async function initSession(user) {
    currentUser.value = user
    saveSession()
    startConnection(user.token)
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
    if (saved.contacts) {
      contacts.value = saved.contacts
    }

    startConnection(saved.token)

    // 等待 AUTH 的 ACK（最多 15 秒）
    return new Promise((resolve) => {
      const unsub = wsManager.on('authenticated', () => {
        unsub()
        resolve(true)
      })
      setTimeout(() => {
        unsub()
        if (!currentUser.value) return
        // 超时 → token 过期，清理
        logout()
        resolve(false)
      }, 15000)
    })
  }

  /** 退出登录 */
  function logout() {
    wsManager.disconnect()
    currentUser.value = null
    connectionStatus.value = ConnectionState.DISCONNECTED
    contacts.value = []
    activeUid.value = null
    messages.value = {}
    clearSession()
  }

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

  function selectContact(uid) {
    const contact = contacts.value.find(c => c.uid === uid)
    if (contact) {
      contact.unread = 0
    }
    activeUid.value = uid
  }

  function pushMessage(msg) {
    if (!currentUser.value) {
      console.warn('[TRACE] pushMessage: 当前位置=chat.js, 未登录, 丢弃消息 msgId=%s', msg.msgId)
      return
    }

    const key = msg.sessionKey || buildSessionKey(msg.fromUid, msg.toUid)
    if (!messages.value[key]) {
      messages.value[key] = []
    }

    if (messages.value[key].some(m => m.msgId === msg.msgId)) {
      console.log('[TRACE] pushMessage: 当前位置=chat.js, msgId=%s 已在消息列表, 去重跳过', msg.msgId)
      return
    }

    console.log('[TRACE] pushMessage: 当前位置=chat.js, msgId=%s, sessionKey=%s, fromUid=%s, toUid=%s, content=%s, 接下来=添加到messages列表 + 更新联系人',
      msg.msgId, key, msg.fromUid, msg.toUid, msg.content)

    messages.value[key].push({
      ...msg,
      timestamp: msg.timestamp || Date.now(),
    })

    const otherUid = msg.fromUid === currentUser.value.uid ? msg.toUid : msg.fromUid
    let contact = contacts.value.find(c => c.uid === otherUid)
    // 来自陌生人的消息自动添加联系人
    if (!contact) {
      contact = upsertContact(otherUid, `用户${otherUid}`)
    }
    contact.lastMsg = msg.content
    if (activeUid.value !== otherUid) {
      contact.unread++
    }
  }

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

    pushMessage(msg)
    return wsManager.sendChat(toUid, content, msgId)
  }

  function confirmAck(ackMsg) {
    let found = false
    for (const key in messages.value) {
      const list = messages.value[key]
      const foundMsg = list.find(m => m.msgId === ackMsg.msgId)
      if (foundMsg) {
        foundMsg.seqId = ackMsg.seqId
        foundMsg.confirmed = true
        found = true
        console.log('[TRACE] confirmAck: 当前位置=chat.js, msgId=%s, seqId=%s, 标记confirmed=true', ackMsg.msgId, ackMsg.seqId)
        break
      }
    }
    if (!found) {
      console.warn('[TRACE] confirmAck: 当前位置=chat.js, msgId=%s 未在本地消息列表中找到，可能已丢失', ackMsg.msgId)
    }
  }

  return {
    // 状态
    currentUser,
    connectionStatus,
    contacts,
    activeUid,
    messages,
    // 计算
    activeContact,
    activeMessages,
    isConnected,
    // 操作
    initSession,
    restoreSession,
    logout,
    upsertContact,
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
