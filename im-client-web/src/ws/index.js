/**
 * Mini-IM WebSocket 管理器
 *
 * 职责：
 *  - 连接 / 重连 WebSocket
 *  - 鉴权（AUTH）
 *  - 心跳（PING/PONG）
 *  - 消息收发与事件分发
 */
const RECONNECT_DELAY = 3000
const MAX_RECONNECT_ATTEMPTS = 20
const PING_INTERVAL = 30000

class WSManager {
  constructor() {
    this.ws = null
    this.token = null
    this.connected = false
    this.authenticated = false

    this._reconnectTimer = null
    this._reconnectCount = 0
    this._pingTimer = null
    this._listeners = {}
    this._destroyed = false
  }

  /* ---------- 事件订阅 ---------- */

  on(event, fn) {
    if (!this._listeners[event]) this._listeners[event] = []
    this._listeners[event].push(fn)
    return () => {
      this._listeners[event] = this._listeners[event].filter((f) => f !== fn)
    }
  }

  _emit(event, ...args) {
    this._listeners[event]?.forEach((fn) => fn(...args))
  }

  /* ---------- 生命周期 ---------- */

  connect(token) {
    // 重置销毁标志，支持重新连接（退出后再次登录的场景）
    this._destroyed = false
    this.token = token
    this._doConnect()
  }

  disconnect() {
    this._destroyed = true
    this._clearTimers()
    if (this.ws) {
      this.ws.onclose = null
      this.ws.close()
      this.ws = null
    }
    this.connected = false
    this.authenticated = false
  }

  _doConnect() {
    this._clearTimers()

    const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    const host = location.host
    const url = `${protocol}//${host}/ws`

    this.ws = new WebSocket(url)

    this.ws.onopen = () => {
      this.connected = true
      this._reconnectCount = 0
      this._emit('connected')

      // 发送鉴权
      this._send({
        msgId: this._genId(),
        type: 'AUTH',
        content: this.token,
        timestamp: Date.now(),
      })
    }

    this.ws.onmessage = (event) => {
      try {
        const msg = JSON.parse(event.data)
        this._handleMessage(msg)
      } catch (e) {
        console.error('[WS] 消息解析失败:', e, '原始数据:', event.data)
      }
    }

    this.ws.onclose = (event) => {
      console.warn('[WS] 连接关闭: code=%s, reason=%s, wasClean=%s', event.code, event.reason, event.wasClean)
      this.connected = false
      this.authenticated = false
      this._emit('disconnected')

      if (!this._destroyed) {
        this._scheduleReconnect()
      }
    }

    this.ws.onerror = (event) => {
      console.error('[WS] 连接错误:', event)
      // onclose 会随后触发，无需重复处理
    }
  }

  _handleMessage(msg) {
    switch (msg.type) {
      case 'ACK':
        // 首次收到 ACK 说明 AUTH 成功（连接后的第一条消息服务端回的是 AUTH ACK）
        if (!this.authenticated) {
          this.setAuthenticated()
        }
        this._emit('ack', msg)
        break

      case 'CHAT':
        this._emit('chat', msg)
        break

      case 'READ':
        this._emit('read', msg)
        break

      case 'PONG':
        break

      case 'SYSTEM':
        this._emit('system', msg)
        break

      default:
        console.warn('[WS] 未知消息类型:', msg.type, msg)
    }
  }

  /* ---------- 鉴权完成回调（由外部确认 ACK 后调用） ---------- */

  setAuthenticated() {
    this.authenticated = true
    this._startPing()
    this._emit('authenticated')
  }

  /* ---------- 发送消息 ---------- */

  sendChat(toUid, content, msgId) {
    return this._send({
      msgId: msgId || this._genId(),
      type: 'CHAT',
      toUid,
      content,
      timestamp: Date.now(),
    })
  }

  sendPull(uid1, uid2, seqId) {
    return this._send({
      msgId: this._genId(),
      type: 'PULL',
      content: JSON.stringify({ uid1, uid2, seqId }),
      timestamp: Date.now(),
    })
  }

  /** 发送已读回执：通知对方我已读到哪个 seqId */
  sendRead({ toUid, sessionKey, seqId }) {
    return this._send({
      msgId: 'read-' + this._genId(),
      type: 'READ',
      toUid,
      content: JSON.stringify({ sessionKey, seqId }),
      timestamp: Date.now(),
    })
  }

  _send(data) {
    if (!this.ws || this.ws.readyState !== WebSocket.OPEN) {
      console.warn('[WS] 未连接，无法发送')
      return false
    }
    this.ws.send(JSON.stringify(data))
    return true
  }

  /* ---------- 心跳 ---------- */

  _startPing() {
    this._stopPing()
    this._pingTimer = setInterval(() => {
      if (this.ws?.readyState === WebSocket.OPEN) {
        this.ws.send(
          JSON.stringify({
            msgId: 'ping-' + Date.now(),
            type: 'PING',
            timestamp: Date.now(),
          }),
        )
      }
    }, PING_INTERVAL)
  }

  _stopPing() {
    if (this._pingTimer) {
      clearInterval(this._pingTimer)
      this._pingTimer = null
    }
  }

  /* ---------- 重连 ---------- */

  _scheduleReconnect() {
    this._stopPing()
    this._clearTimers()

    if (this._reconnectCount >= MAX_RECONNECT_ATTEMPTS) {
      this._emit('reconnect_failed')
      return
    }

    this._reconnectCount++
    this._emit('reconnecting', this._reconnectCount)

    this._reconnectTimer = setTimeout(() => {
      this._doConnect()
    }, RECONNECT_DELAY)
  }

  /* ---------- 工具 ---------- */

  _genId() {
    return crypto.randomUUID ? crypto.randomUUID() : Date.now() + '-' + Math.random().toString(36).slice(2, 8)
  }

  _clearTimers() {
    if (this._reconnectTimer) {
      clearTimeout(this._reconnectTimer)
      this._reconnectTimer = null
    }
    this._stopPing()
  }
}

// 单例
const wsManager = new WSManager()
export default wsManager
