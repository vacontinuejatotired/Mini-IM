import { defineStore } from 'pinia'
import { ref, computed, watch } from 'vue'
import wsManager from '../ws/index.js'
import { MessageCache } from './cache.js'

const SESSION_KEY = 'mini-im-session'

// 连接状态枚举（不再硬编码中文，UI 层根据状态决定展示）
const ConnectionState = {
  DISCONNECTED: 'disconnected',
  CONNECTING: 'connecting', // WebSocket 正在建立
  AUTHENTICATING: 'authenticating', // 已连接，等待 ACK
  CONNECTED: 'connected', // 鉴权通过
  RECONNECTING: 'reconnecting', // 断线重连中
}

export { ConnectionState }

export const useChatStore = defineStore('chat', () => {
  /* ---------- 状态 ---------- */

  const currentUser = ref(null)
  const connectionStatus = ref(ConnectionState.DISCONNECTED)
  const contacts = ref([])
  const activeUid = ref(null)
  const messages = ref({})
  /** 是否正在拉取历史消息（首次连接时） */
  const loadingHistory = ref(false)
  /** 历史拉取超时定时器 */
  let _pullLoadingTimer = null
  /** 已读回执去重：记录上次发送的 (otherUid → seqId)，相同 seqId 跳过 */
  const _lastReadSent = new Map()
  /** 已读回执防抖定时器：连续调用时只发送最后一次（PULL 批量返回场景） */
  const _readTimers = new Map()

  // 全局 wsManager 事件监听器（只需注册一次）
  let wsHandlersInitialized = false

  /* ---------- 计算属性 ---------- */

  const activeContact = computed(() => contacts.value.find((c) => c.uid === activeUid.value) || null)

  const activeMessages = computed(() => {
    if (!activeUid.value || !currentUser.value) return []
    const key = buildSessionKey(currentUser.value.uid, activeUid.value)
    return messages.value[key] || []
  })

  const isConnected = computed(() => connectionStatus.value === ConnectionState.CONNECTED)

  /* ---------- localStorage 持久化 ---------- */

  function saveSession() {
    if (currentUser.value) {
      localStorage.setItem(
        SESSION_KEY,
        JSON.stringify({
          uid: currentUser.value.uid,
          nickname: currentUser.value.nickname,
          token: currentUser.value.token,
          contacts: contacts.value,
        }),
      )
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

  watch(
    currentUser,
    (val) => {
      if (val) saveSession()
    },
    { deep: true },
  )

  /* ---------- wsManager 事件绑定 ---------- */

  function initWSHandlers() {
    if (wsHandlersInitialized) return
    wsHandlersInitialized = true

    // WebSocket 连接已建立（TCP 层面），等待 AUTH 鉴权
    wsManager.on('connected', () => {
      connectionStatus.value = ConnectionState.AUTHENTICATING
    })

    // AUTH 鉴权成功
    wsManager.on('authenticated', async () => {
      connectionStatus.value = ConnectionState.CONNECTED

      // 从 IndexedDB 加载缓存消息 + 拉取增量
      if (currentUser.value) {
        const uid = currentUser.value.uid
        const contactList = contacts.value
        if (contactList.length > 0) {
          loadingHistory.value = true
          console.log('[Chat] 开始历史加载 contacts=', contactList.length)
        }
        for (const contact of contactList) {
          const key = buildSessionKey(uid, contact.uid)
          const cached = await MessageCache.loadSessionMessages(key)
          if (cached?.length) {
            if (!messages.value[key]) messages.value[key] = []
            const existingIds = new Set(messages.value[key].map((m) => m.msgId))
            for (const m of cached) {
              if (!existingIds.has(m.msgId)) {
                // 从缓存恢复的消息：有 seqId 说明已确认送达
                if (m.seqId != null && m.confirmed == null) {
                  m.confirmed = true
                }
                messages.value[key].push(m)
                existingIds.add(m.msgId)
              }
            }
          }
          const maxSeqId = await MessageCache.getMaxSeqId(key)
          wsManager.sendPull(uid, contact.uid, maxSeqId)

          // 补发已读回执（READ 消息丢失兜底）
          if (maxSeqId > 0) {
            _lastReadSent.set(contact.uid, maxSeqId)
            console.log('[Chat] 初始READ: contactUid=%s, seqId=%s', contact.uid, maxSeqId)
            wsManager.sendRead({ toUid: contact.uid, sessionKey: key, seqId: maxSeqId })
          }
        }
        // 所有 PULL 发出后，延迟清除加载状态（给服务端留响应时间）
        if (_pullLoadingTimer) clearTimeout(_pullLoadingTimer)
        _pullLoadingTimer = setTimeout(
          () => {
            loadingHistory.value = false
          },
          Math.min(contactList.length * 800 + 2000, 6000),
        )
      }
    })

    // WebSocket 断开
    wsManager.on('disconnected', () => {
      // 如果当前是已连接或鉴权中状态，才切换为断开
      // （避免覆盖 "connecting" 状态）
      if (
        connectionStatus.value === ConnectionState.CONNECTED ||
        connectionStatus.value === ConnectionState.AUTHENTICATING
      ) {
        connectionStatus.value = ConnectionState.DISCONNECTED
      }
    })

    // 收到聊天消息（来自其他用户）
    wsManager.on('chat', (msg) => {
      pushMessage(msg)
      // 如果发信人是当前聊天对象，自动发送已读回执
      if (msg.fromUid && msg.fromUid !== currentUser.value?.uid && activeUid.value === msg.fromUid) {
        sendReadReceipt(msg.fromUid)
      }
    })

    // 收到 ACK（服务端确认消息已落库）
    wsManager.on('ack', (msg) => {
      confirmAck(msg)
    })

    // 收到已读回执（对方已读了我的消息）
    wsManager.on('read', (msg) => {
      try {
        const { seqId, sessionKey } = JSON.parse(msg.content)
        console.log('[Chat] READ 收到:', { seqId, sessionKey, listKey: messages.value[sessionKey]?.length })
        if (!sessionKey) {
          console.warn('[Chat] READ 跳过: sessionKey 为空')
          return
        }
        const list = messages.value[sessionKey]
        if (!list) {
          console.warn('[Chat] READ 跳过: 会话', sessionKey, '不存在于 messages 中')
          return
        }
        let marked = 0
        for (const m of list) {
          //判断消息是否是当前用户发送的
          if (m.fromUid === currentUser.value.uid && m.seqId != null && m.seqId <= seqId) {
            if (!m.read) {
              console.log('[Chat] READ 标记已读:', { msgId: m.msgId, seqId: m.seqId, readSeqId: seqId })
              m.read = true
              marked++
              MessageCache.saveMessage({ ...m, uid: currentUser.value.uid }).catch((e) =>
                console.warn('[Chat] READ 缓存持久化失败:', e),
              )
            }
            //日志，后续删除
            else{
              console.log('[Chat] READ 早就已读:', { msgId: m.msgId, seqId: m.seqId, readSeqId: seqId })
            }
          }
        }
        console.log('[Chat] READ 处理完成: 标记了', marked, '条消息')
        if (marked === 0) {
          console.warn('[Chat] READ 无匹配:', {
            sessionKey,
            seqId,
            uid: currentUser.value?.uid,
            msgs: list.map((m) => ({
              msgId: m.msgId,
              fromUid: m.fromUid,
              seqId: m.seqId,
              confirmed: m.confirmed,
              read: m.read,
            })),
          })
        }
      } catch (e) {
        console.warn('[Chat] READ 解析失败:', e, 'content:', msg.content)
      }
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
      let timeoutId = null
      const unsub = wsManager.on('authenticated', () => {
        unsub()
        if (timeoutId) clearTimeout(timeoutId)
        resolve(true)
      })
      timeoutId = setTimeout(() => {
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
    if (currentUser.value) {
      MessageCache.clear(currentUser.value.uid)
    }
    currentUser.value = null
    connectionStatus.value = ConnectionState.DISCONNECTED
    contacts.value = []
    activeUid.value = null
    messages.value = {}
    loadingHistory.value = false
    if (_pullLoadingTimer) {
      clearTimeout(_pullLoadingTimer)
      _pullLoadingTimer = null
    }
    _lastReadSent.clear()
    for (const timer of _readTimers.values()) clearTimeout(timer)
    _readTimers.clear()
    clearSession()
  }

  function upsertContact(uid, nickname) {
    const existing = contacts.value.find((c) => c.uid === uid)
    if (existing) {
      existing.nickname = nickname || existing.nickname
      saveSession()
      return existing
    }
    const contact = { uid, nickname: nickname || `用户${uid}`, unread: 0, lastMsg: '' }
    contacts.value.push(contact)
    saveSession()

    // 新增联系人时，若已认证则异步加载缓存 + 拉取历史
    if (isConnected.value && currentUser.value) {
      _triggerContactHistoryLoad(uid)
    }

    return contact
  }

  /** 新增联系人后异步加载缓存 + 拉取历史消息 */
  async function _triggerContactHistoryLoad(uid) {
    if (!currentUser.value) return
    const myUid = currentUser.value.uid
    const key = buildSessionKey(myUid, uid)

    // 从 IndexedDB 加载缓存
    const cached = await MessageCache.loadSessionMessages(key)
    if (cached?.length) {
      if (!messages.value[key]) messages.value[key] = []
      const existingIds = new Set(messages.value[key].map((m) => m.msgId))
      for (const m of cached) {
        if (!existingIds.has(m.msgId)) {
          if (m.seqId != null && m.confirmed == null) {
            m.confirmed = true
          }
          messages.value[key].push(m)
          existingIds.add(m.msgId)
        }
      }
    }

    // 拉取增量 + 补发已读回执
    const maxSeqId = await MessageCache.getMaxSeqId(key)
    // 如果 authenticated 循环还在跑，它会负责 PULL 这个新联系人
    // 这里再发一次就是重复，所以跳过
    if (!loadingHistory.value) {
      wsManager.sendPull(myUid, uid, maxSeqId)
    }
    if (maxSeqId > 0) {
      _lastReadSent.set(uid, maxSeqId)
      wsManager.sendRead({ toUid: uid, sessionKey: key, seqId: maxSeqId })
    }
  }

  function selectContact(uid) {
    const contact = contacts.value.find((c) => c.uid === uid)
    if (contact) {
      contact.unread = 0
    }
    activeUid.value = uid

    // 发送已读回执通知对方
    sendReadReceipt(uid)
  }

  function pushMessage(msg) {
    if (!currentUser.value) {
      return
    }

    // 写入本地缓存（异步，不等待）
    MessageCache.saveMessage({ ...msg, uid: currentUser.value.uid }).catch((e) =>
      console.warn('[Chat] 缓存写入失败:', e),
    )

    const key = msg.sessionKey || buildSessionKey(msg.fromUid, msg.toUid)
    // 确保 sessionKey 在消息对象上存在（供后续 saveMessage 使用）
    msg.sessionKey = key
    if (!messages.value[key]) {
      messages.value[key] = []
    }

    if (messages.value[key].some((m) => m.msgId === msg.msgId)) {
      return
    }

    messages.value[key].push({
      ...msg,
      timestamp: msg.timestamp ?? Date.now(),
      confirmed: msg.confirmed ?? msg.seqId != null,
    })

    const otherUid = msg.fromUid === currentUser.value.uid ? msg.toUid : msg.fromUid
    let contact = contacts.value.find((c) => c.uid === otherUid)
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
    const sessionKey = buildSessionKey(currentUser.value.uid, toUid)
    const msg = {
      msgId,
      type: 'CHAT',
      fromUid: currentUser.value.uid,
      toUid,
      sessionKey,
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
      const foundMsg = list.find((m) => m.msgId === ackMsg.msgId)
      if (foundMsg) {
        foundMsg.seqId = ackMsg.seqId
        foundMsg.confirmed = true
        // 持久化到缓存，保证刷新后状态不丢失
        MessageCache.saveMessage({ ...foundMsg, uid: currentUser.value.uid }).catch((e) =>
          console.warn('[Chat] ACK 缓存持久化失败:', e),
        )
        found = true
        break
      }
    }
    if (!found) {
      console.warn('[Chat] ACK 未匹配:', ackMsg.msgId)
    }
  }

  /** 向对方发送已读回执，通知对方我已读到最大 seqId */
  function sendReadReceipt(otherUid) {
    if (!currentUser.value || !isConnected.value) return
    const key = buildSessionKey(currentUser.value.uid, otherUid)
    const list = messages.value[key]
    if (!list?.length) return

    // 找到该会话中已确认的最大 seqId（排除 pending 消息）
    let maxSeqId = 0
    for (const m of list) {
      if (m.fromUid === currentUser.value.uid) continue // 只考虑收到的消息
      if (m.seqId != null && m.seqId > maxSeqId) {
        maxSeqId = m.seqId
      }
    }
    if (maxSeqId > 0) {
      const lastSeqId = _lastReadSent.get(otherUid)
      if (lastSeqId === maxSeqId) {
        console.log('[Chat] sendReadReceipt 去重跳过: uid=%s, seqId=%s (已发过)', otherUid, maxSeqId)
        return
      }
      // 防抖：100ms 内连续调用只发最后一次
      // PULL 批量返回时每条消息都会触发 sendReadReceipt，防抖把多条合并为一条
      const timer = _readTimers.get(otherUid)
      if (timer) clearTimeout(timer)
      _readTimers.set(otherUid, setTimeout(() => {
        _lastReadSent.set(otherUid, maxSeqId)
        _readTimers.delete(otherUid)
        console.log('[Chat] sendReadReceipt 发送: uid=%s, seqId=%s (防抖后)', otherUid, maxSeqId)
        wsManager.sendRead({ toUid: otherUid, sessionKey: key, seqId: maxSeqId })
      }, 100))
    }
  }

  return {
    // 状态
    currentUser,
    connectionStatus,
    contacts,
    activeUid,
    messages,
    loadingHistory,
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
    sendReadReceipt,
  }
})

function buildSessionKey(uid1, uid2) {
  const min = Math.min(uid1, uid2)
  const max = Math.max(uid1, uid2)
  return `${min}_${max}`
}
