import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/login', name: 'Login', component: () => import('../views/Login.vue') },
  {
    path: '/',
    component: () => import('../layout/AdminLayout.vue'),
    redirect: '/dashboard',
    children: [
      { path: 'dashboard', name: 'Dashboard', component: () => import('../views/Dashboard.vue'), meta: { title: '数据大屏' } },
      { path: 'sku', name: 'SkuList', component: () => import('../views/SkuList.vue'), meta: { title: 'SKU 商品管理' } },
      { path: 'purchase', name: 'PurchaseOrder', component: () => import('../views/PurchaseOrder.vue'), meta: { title: '采购单管理' } },
      { path: 'inbound-receipt', name: 'InboundReceipt', component: () => import('../views/InboundReceipt.vue'), meta: { title: '待收货' } },
      { path: 'outbound', name: 'Outbound', component: () => import('../views/Outbound.vue'), meta: { title: '出库单管理' } },
      { path: 'supplier', name: 'Supplier', component: () => import('../views/Supplier.vue'), meta: { title: '供应商管理' } },
      { path: 'inventory', name: 'Inventory', component: () => import('../views/Inventory.vue'), meta: { title: '库存查询' } },
      { path: 'inventory-log', name: 'InventoryLog', component: () => import('../views/InventoryLog.vue'), meta: { title: '库存流水' } },
      { path: 'warehouse', name: 'Warehouse', component: () => import('../views/Warehouse.vue'), meta: { title: '仓库管理' } },
      { path: 'stock-alert', name: 'StockAlert', component: () => import('../views/StockAlert.vue'), meta: { title: '库存预警' } }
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
    return '/dashboard'
  }
})

export default router
