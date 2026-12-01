import http from './http.js'

/**
 * 查询消息追踪信息。
 * @param {string} msgId 消息 ID
 * @returns {Promise<Object>} TraceResult
 */
export function getTrace(msgId) {
  return http.get(`/trace/${encodeURIComponent(msgId)}`)
}

/**
 * 获取最近 N 条消息列表（Trace 调试面板用）。
 * @param {number} [limit=20] 最大条数
 * @returns {Promise<Array<Object>>} RecentMessageVO 数组
 */
export function getRecentMessages(limit = 20) {
  return http.get(`/trace/recent?limit=${limit}`)
}
