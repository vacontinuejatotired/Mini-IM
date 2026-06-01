import http from './http.js'

/**
 * 查询消息追踪信息。
 * @param {string} msgId 消息 ID
 * @returns {Promise<Object>} TraceResult
 */
export function getTrace(msgId) {
  return http.get(`/trace/${encodeURIComponent(msgId)}`)
}