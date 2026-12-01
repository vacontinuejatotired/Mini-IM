/**
 * 消息缓存存储层 — 统一的数据持久化接口。
 *
 * 架构：
 *   IndexedDB (Dexie)  ← 主存储，按 sessionKey 分片，每会话上限 200 条
 *   sessionStorage     ← 降级方案，仅缓存当前会话最近 50 条
 *
 * 使用方式：
 *   import { MessageCache } from '../stores/cache.js'
 *   await MessageCache.saveMessage(msg)
 *   const msgs = await MessageCache.loadSessionMessages(sessionKey)
 *
 * 解耦原则：
 *   - 不依赖 Pinia / wsManager，纯数据存取
 *   - 上层（chat.js）负责业务逻辑：何时读写、去重合并
 */

import Dexie from 'dexie'

// ──────────────────────────────────────────────
// IndexedDB 可用性探测
// ──────────────────────────────────────────────

let _dexieAvailable = true

function probeIndexedDB() {
  try {
    const req = indexedDB.open('__dexie-probe__')
    req.onerror = () => {
      _dexieAvailable = false
    }
    req.onsuccess = () => {
      indexedDB.deleteDatabase('__dexie-probe__')
      _dexieAvailable = true
    }
  } catch {
    _dexieAvailable = false
  }
}
probeIndexedDB()

function isDexieAvailable() {
  return _dexieAvailable && !!indexedDB
}

// ──────────────────────────────────────────────
// Dexie 数据库定义（懒初始化）
// ──────────────────────────────────────────────

let db = null

function getDB() {
  if (db) return db
  db = new Dexie('mini-im-cache')
  db.version(1).stores({
    messages: '++id, [uid+sessionKey], msgId, timestamp',
  })
  return db
}

// ──────────────────────────────────────────────
// sessionStorage 降级
// ──────────────────────────────────────────────

const FALLBACK_SESSION_LIMIT = 50
const FALLBACK_PREFIX = 'mini-im-cache:'

function fallbackKey(sessionKey) {
  return FALLBACK_PREFIX + sessionKey
}

function fallbackSave(sessionKey, messages) {
  try {
    // 只存最近 N 条
    const sliced = messages.slice(-FALLBACK_SESSION_LIMIT)
    sessionStorage.setItem(fallbackKey(sessionKey), JSON.stringify(sliced))
  } catch (e) {
    console.warn('[Cache] fallbackSave 存储失败（首次）:', e)
    // sessionStorage 满时丢弃最旧的一半
    try {
      const sliced = messages.slice(-Math.floor(FALLBACK_SESSION_LIMIT / 2))
      sessionStorage.setItem(fallbackKey(sessionKey), JSON.stringify(sliced))
    } catch (e) {
      console.warn('[Cache] fallbackSave 降级也失败:', e)
    }
  }
}

function fallbackLoad(sessionKey) {
  try {
    const raw = sessionStorage.getItem(fallbackKey(sessionKey))
    return raw ? JSON.parse(raw) : []
  } catch (e) {
    console.warn('[Cache] fallbackLoad 读取失败:', e)
    return []
  }
}

// ──────────────────────────────────────────────
// 消息缓存上限
// ──────────────────────────────────────────────

const MAX_MSGS_PER_SESSION = 200

// ──────────────────────────────────────────────
// 导出接口
// ──────────────────────────────────────────────

export const MessageCache = {
  /**
   * 保存一条消息到缓存。
   * IndexedDB 不可用时降级到 sessionStorage（仅缓存当前会话）。
   * @param {Object} msg - 消息对象（需含 sessionKey, msgId, uid 等字段）
   * @param {number} msg.uid - 登录用户 ID（用于分区）
   */
  async saveMessage(msg) {
    if (!msg.sessionKey) return

    if (isDexieAvailable()) {
      try {
        const record = {
          uid: msg.uid,
          sessionKey: msg.sessionKey,
          msgId: msg.msgId,
          fromUid: msg.fromUid,
          toUid: msg.toUid,
          seqId: msg.seqId,
          content: msg.content,
          type: msg.type,
          timestamp: msg.timestamp ?? Date.now(),
          confirmed: msg.confirmed ?? false,
          read: msg.read ?? false,
        }
        // 原子更新：不存在则新增，存在则覆盖（消除 find → add 竞态）
        const modified = await getDB().messages.where('msgId').equals(msg.msgId).modify(record)
        if (modified === 0) {
          await getDB().messages.add(record)
        }
        // 超出上限则删最旧
        await trimSession(msg.sessionKey)
      } catch (e) {
        console.warn('[Cache] saveMessage 写入失败:', e)
        // 静默失败，缓存不影响主流程
      }
    } else {
      // sessionStorage 降级
      const msgs = fallbackLoad(msg.sessionKey)
      const idx = msgs.findIndex((m) => m.msgId === msg.msgId)
      if (idx >= 0) {
        // 更新已有记录
        msgs[idx] = { ...msgs[idx], ...msg, confirmed: msg.confirmed ?? false, read: msg.read ?? false }
      } else {
        msgs.push(msg)
      }
      fallbackSave(msg.sessionKey, msgs)
    }
  },

  /**
   * 批量保存消息到缓存。
   */
  async saveMessages(msgs) {
    for (const msg of msgs) {
      await this.saveMessage(msg)
    }
  },

  /**
   * 加载指定会话的缓存消息。
   * @param {string} sessionKey
   * @param {number} [limit=200]
   * @returns {Promise<Array>}
   */
  async loadSessionMessages(sessionKey, limit = MAX_MSGS_PER_SESSION) {
    if (isDexieAvailable()) {
      try {
        return await getDB().messages.where('sessionKey').equals(sessionKey).reverse().limit(limit).reverse().toArray()
      } catch (e) {
        console.warn('[Cache] loadSessionMessages 查询失败:', e)
        return []
      }
    }
    return fallbackLoad(sessionKey).slice(-limit)
  },

  /**
   * 获取指定会话缓存中的最大 seqId。
   * @param {string} sessionKey
   * @returns {Promise<number>}
   */
  async getMaxSeqId(sessionKey) {
    if (isDexieAvailable()) {
      try {
        const last = await getDB().messages.where('sessionKey').equals(sessionKey).last()
        return last?.seqId ?? 0
      } catch (e) {
        console.warn('[Cache] getMaxSeqId 查询失败:', e)
        return 0
      }
    }
    const msgs = fallbackLoad(sessionKey)
    const seqs = msgs.map((m) => m.seqId).filter((s) => s != null)
    return seqs.length ? Math.max(...seqs) : 0
  },

  /**
   * 合并服务端拉取的增量消息到缓存（去重）。
   * @param {string} sessionKey
   * @param {Array} incoming - 服务端返回的消息数组
   */
  async mergeSessionMessages(sessionKey, incoming) {
    if (!incoming?.length) return

    if (isDexieAvailable()) {
      try {
        const table = getDB().messages
        for (const msg of incoming) {
          // 按 msgId 去重
          const exists = await table
            .where('[uid+sessionKey]')
            .equals([msg.uid, sessionKey])
            .and((m) => m.msgId === msg.msgId)
            .first()
          if (!exists) {
            await table.add({
              uid: msg.uid,
              sessionKey,
              msgId: msg.msgId,
              fromUid: msg.fromUid,
              toUid: msg.toUid,
              seqId: msg.seqId,
              content: msg.content,
              type: msg.type,
              timestamp: msg.timestamp ?? Date.now(),
              confirmed: msg.confirmed ?? false,
              read: msg.read ?? false,
            })
          }
        }
        await trimSession(sessionKey)
      } catch (e) {
        console.warn('[Cache] mergeSessionMessages 合并失败:', e)
      }
    } else {
      const msgs = fallbackLoad(sessionKey)
      const existingIds = new Set(msgs.map((m) => m.msgId))
      let changed = false
      for (const msg of incoming) {
        if (!existingIds.has(msg.msgId)) {
          msgs.push(msg)
          changed = true
        }
      }
      if (changed) fallbackSave(sessionKey, msgs)
    }
  },

  /**
   * 清理指定用户的所有缓存（切换用户时调用）。
   * @param {number} uid
   */
  async clear(uid) {
    if (isDexieAvailable()) {
      try {
        await getDB().messages.where('uid').equals(uid).delete()
      } catch (e) {
        console.warn('[Cache] clear 清理失败:', e)
      }
    }
    // sessionStorage 按 sessionKey 隔离，换用户登录时 sessionKey 前缀变化，不强制清理
  },

  /**
   * 当前是否使用 IndexedDB 存储。
   */
  get usingIndexedDB() {
    return isDexieAvailable()
  },
}

// ──────────────────────────────────────────────
// 内部工具
// ──────────────────────────────────────────────

async function trimSession(sessionKey) {
  try {
    const count = await getDB().messages.where('sessionKey').equals(sessionKey).count()
    if (count > MAX_MSGS_PER_SESSION) {
      const excess = count - MAX_MSGS_PER_SESSION
      const toRemove = await getDB()
        .messages.where('sessionKey')
        .equals(sessionKey)
        .orderBy('timestamp')
        .limit(excess)
        .primaryKeys()
      await getDB().messages.bulkDelete(toRemove)
    }
  } catch (e) {
    console.warn('[Cache] trimSession 裁剪失败:', e)
  }
}
