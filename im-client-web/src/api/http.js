import axios from 'axios'

const http = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

// 响应拦截器：解包 Result 包装
http.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body.code === 0) {
      return body.data
    }
    return Promise.reject(new Error(body.message || '请求失败'))
  },
  (err) => {
    const msg = err.response?.data?.message || err.message || '网络错误'
    return Promise.reject(new Error(msg))
  },
)

export default http
