<template>
  <div class="pda-wrap">
    <router-view />
  </div>
</template>

<script setup>
</script>

<style>
/* 全局移动端风格：max-width 500px 居中 */
* { margin: 0; padding: 0; box-sizing: border-box; }
html, body { height: 100%; background: #f2f3f5; }
body { font-family: 'Helvetica Neue', Arial, 'PingFang SC', 'Microsoft YaHei', sans-serif; }
#app { height: 100%; }
.pda-wrap {
  max-width: 500px;
  margin: 0 auto;
  min-height: 100vh;
  background: #f2f3f5;
  box-shadow: 0 0 16px rgba(0, 0, 0, 0.08);
}
</style>
