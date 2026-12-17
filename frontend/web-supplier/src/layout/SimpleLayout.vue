<template>
  <el-container class="simple-layout">
    <!-- 顶部导航栏 -->
    <el-header class="header">
      <div class="logo">
        <el-icon :size="20" color="#409EFF"><Box /></el-icon>
        <span>云链 · 供应商端</span>
      </div>
      <el-menu mode="horizontal" :default-active="$route.path" router :ellipsis="false" class="nav">
        <el-menu-item index="/inbound-apply">入库申请</el-menu-item>
        <el-menu-item index="/statement">对账单</el-menu-item>
        <el-menu-item index="/supply-stats">供货统计</el-menu-item>
      </el-menu>
      <div class="user">
        <span>{{ userInfo?.username || '供应商' }}</span>
        <el-button type="danger" link @click="handleLogout">退出</el-button>
      </div>
    </el-header>

    <el-main class="main">
      <router-view />
    </el-main>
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
.simple-layout { height: 100vh; }
.header {
  display: flex;
  align-items: center;
  border-bottom: 1px solid #e4e7ed;
  background: #fff;
}
.logo { display: flex; align-items: center; gap: 8px; font-weight: bold; color: #303133; margin-right: 24px; }
.nav { flex: 1; border-bottom: none; }
.user { display: flex; align-items: center; gap: 8px; color: #606266; }
.main { background-color: #f0f2f5; }
</style>
