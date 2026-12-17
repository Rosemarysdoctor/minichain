<template>
  <div class="page">
    <!-- 顶部栏 -->
    <van-nav-bar title="云链 PDA" class="nav-bar">
      <template #right>
        <span class="user" @click="handleLogout">{{ userInfo?.username || '' }} · 退出</span>
      </template>
    </van-nav-bar>

    <!-- 功能宫格 -->
    <van-grid :column-num="2" :gutter="12" clickable class="grid">
      <van-grid-item v-for="item in menus" :key="item.path" :to="item.path">
        <div class="grid-item" :style="{ background: item.bg }">
          <div class="grid-icon">{{ item.icon }}</div>
          <div class="grid-label">{{ item.title }}</div>
          <div class="grid-desc">{{ item.desc }}</div>
        </div>
      </van-grid-item>
    </van-grid>
  </div>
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

const menus = [
  { path: '/scan-inbound', icon: '📥', title: '扫码入库', desc: '收货上架', bg: '#e8f3ff' },
  { path: '/scan-outbound', icon: '📤', title: '扫码出库', desc: '拣货复核', bg: '#eaffea' },
  { path: '/stocktake', icon: '📋', title: '盘点', desc: '库存核对', bg: '#fff7e6' },
  { path: '/loss-report', icon: '⚠️', title: '报损', desc: '破损登记', bg: '#ffecec' }
]

function handleLogout() {
  sessionStorage.removeItem('token')
  sessionStorage.removeItem('userInfo')
  router.push('/login')
}
</script>

<style scoped>
.grid { margin-top: 24px; }
.grid-item {
  width: 100%;
  height: 110px;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
}
.grid-icon { font-size: 32px; }
.grid-label { font-size: 18px; font-weight: bold; color: #323233; }
.grid-desc { font-size: 12px; color: #969799; }
.user { color: #1989fa; font-size: 13px; }
</style>
