import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 开发代理：按微服务前缀转发，rewrite 去掉 /api/xxx 前缀
export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: {
      '/api/user': {
        target: 'http://localhost:8101',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api\/user/, '')
      },
      '/api/product': {
        target: 'http://localhost:8102',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api\/product/, '')
      },
      '/api/purchase': {
        target: 'http://localhost:8103',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api\/purchase/, '')
      },
      '/api/inventory': {
        target: 'http://localhost:8104',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api\/inventory/, '')
      },
      '/api/report': {
        target: 'http://localhost:8105',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api\/report/, '')
      }
    }
  }
})
