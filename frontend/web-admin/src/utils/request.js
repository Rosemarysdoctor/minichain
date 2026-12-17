import axios from 'axios'
import { ElMessage } from 'element-plus'

// 统一 axios 封装：baseURL /api，网关返回 { code, message, data }
const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 请求拦截器：从 sessionStorage 取 token 放入 Authorization
request.interceptors.request.use((config) => {
  const token = sessionStorage.getItem('token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

// 响应拦截器：code !== 0 统一报错；401 跳登录
request.interceptors.response.use(
  (response) => {
    const res = response.data
    if (res.code !== 0) {
      ElMessage.error(res.message || '请求失败')
      if (res.code === 401) {
        sessionStorage.removeItem('token')
        sessionStorage.removeItem('userInfo')
        window.location.href = '/login'
      }
      return Promise.reject(new Error(res.message || '请求失败'))
    }
    return res
  },
  (error) => {
    ElMessage.error(error.message || '网络异常')
    return Promise.reject(error)
  }
)

export default request
