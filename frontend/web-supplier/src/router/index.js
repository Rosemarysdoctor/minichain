import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue') },
  {
    path: '/',
    component: () => import('../layout/SimpleLayout.vue'),
    redirect: '/inbound-apply',
    children: [
      { path: 'inbound-apply', name: 'InboundApply', component: () => import('../views/InboundApply.vue'), meta: { title: '入库申请' } },
      { path: 'statement', name: 'Statement', component: () => import('../views/Statement.vue'), meta: { title: '对账单' } },
      { path: 'supply-stats', name: 'SupplyStats', component: () => import('../views/SupplyStats.vue'), meta: { title: '供货统计' } }
    ]
  }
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
    return '/inbound-apply'
  }
})

export default router
