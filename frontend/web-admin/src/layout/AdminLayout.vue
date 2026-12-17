<template>
  <el-container class="admin-layout">
    <!-- 左侧菜单 -->
    <el-aside width="220px" class="aside">
      <div class="logo">
        <el-icon :size="22"><Box /></el-icon>
        <span>云链 MiniChain</span>
      </div>
      <el-menu :default-active="$route.path" router background-color="#001529" text-color="#bfcbd9" active-text-color="#409EFF">
        <el-menu-item index="/dashboard">
          <el-icon><DataBoard /></el-icon><span>数据大屏</span>
        </el-menu-item>
        <el-menu-item index="/sku">
          <el-icon><Goods /></el-icon><span>SKU 商品管理</span>
        </el-menu-item>
        <el-menu-item index="/purchase">
          <el-icon><ShoppingCart /></el-icon><span>采购单管理</span>
        </el-menu-item>
        <el-menu-item index="/inbound-receipt">
          <el-icon><Van /></el-icon><span>待收货</span>
        </el-menu-item>
        <el-menu-item index="/outbound">
          <el-icon><Sell /></el-icon><span>出库单管理</span>
        </el-menu-item>
        <el-menu-item index="/supplier">
          <el-icon><Van /></el-icon><span>供应商管理</span>
        </el-menu-item>
        <el-menu-item index="/inventory">
          <el-icon><Warehouse /></el-icon><span>库存查询</span>
        </el-menu-item>
        <el-menu-item index="/inventory-log">
          <el-icon><Tickets /></el-icon><span>库存流水</span>
        </el-menu-item>
        <el-menu-item index="/warehouse">
          <el-icon><OfficeBuilding /></el-icon><span>仓库管理</span>
        </el-menu-item>
        <el-menu-item index="/stock-alert">
          <el-icon><Bell /></el-icon><span>库存预警</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <!-- 顶部栏 -->
      <el-header class="header">
        <div class="header-title">{{ $route.meta.title || '' }}</div>
        <div class="header-right">
          <el-icon :size="18"><UserFilled /></el-icon>
          <span class="username">{{ userInfo?.username || '未登录' }}</span>
          <el-button type="danger" link @click="handleLogout">退出</el-button>
        </div>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const userInfo = computed(() => {
  try {
    return JSON.parse(sessionStorage.getItem('userInfo') || 'null')
  } catch {
    return null
  }
})

function handleLogout() {
  sessionStorage.removeItem('token')
  sessionStorage.removeItem('userInfo')
  router.push('/login')
}
</script>

<style scoped>
.admin-layout { height: 100vh; }
.aside { background-color: #001529; }
.logo {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #fff;
  font-size: 16px;
  font-weight: bold;
}
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #e4e7ed;
  background: #fff;
}
.header-right { display: flex; align-items: center; gap: 8px; }
.username { color: #303133; }
.main { background-color: #f0f2f5; }
</style>
