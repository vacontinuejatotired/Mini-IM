import http from './http'

/** 注册 */
export function register(username, password, nickname) {
  return http.post('/user/register', { username, password, nickname })
}

/** 登录，返回 JWT token */
export function login(username, password) {
  return http.post('/user/login', { username, password })
}
