import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue') },
  { path: '/', name: 'Home', component: () => import('../views/Home.vue') },
  { path: '/scan-inbound', name: 'ScanInbound', component: () => import('../views/ScanInbound.vue') },
  { path: '/scan-outbound', name: 'ScanOutbound', component: () => import('../views/ScanOutbound.vue') },
  { path: '/stocktake', name: 'Stocktake', component: () => import('../views/Stocktake.vue') },
  { path: '/loss-report', name: 'LossReport', component: () => import('../views/LossReport.vue') }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 路由守卫：无 token 重定向 /login
router.beforeEach((to) => {
  const token = sessionStorage.getItem('token')
  if (to.path !== '/login' && !token) {
    return '/login'
  }
  if (to.path === '/login' && token) {
    return '/'
  }
})

export default router
