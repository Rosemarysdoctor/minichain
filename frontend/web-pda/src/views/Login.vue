<template>
  <div class="login-page">
    <div class="login-header">
      <h1>云链 PDA</h1>
      <p>仓库作业终端</p>
    </div>
    <van-form class="login-form" @submit="handleLogin">
      <van-cell-group inset>
        <van-field
          v-model="form.username"
          name="username"
          label="账号"
          placeholder="请输入工号/账号"
          class="big-input"
          :rules="[{ required: true, message: '请输入账号' }]"
        />
        <van-field
          v-model="form.password"
          type="password"
          name="password"
          label="密码"
          placeholder="请输入密码"
          class="big-input"
          :rules="[{ required: true, message: '请输入密码' }]"
        />
      </van-cell-group>
      <div class="submit-wrap">
        <van-button round block type="primary" size="large" class="big-btn" native-type="submit" :loading="loading">
          登 录
        </van-button>
      </div>
    </van-form>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import request from '../utils/request'

const router = useRouter()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

async function handleLogin() {
  loading.value = true
  try {
    // POST /api/user/login
    const res = await request.post('/user/login', form)
    const data = res.data || {}
    sessionStorage.setItem('token', data.token)
    sessionStorage.setItem('userInfo', JSON.stringify(data.userInfo || { username: form.username }))
    showToast.success('登录成功')
    router.push('/')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page { min-height: 100vh; display: flex; flex-direction: column; }
.login-header {
  background: #1989fa;
  color: #fff;
  text-align: center;
  padding: 60px 0 40px;
}
.login-header h1 { font-size: 30px; margin-bottom: 8px; }
.login-header p { font-size: 15px; opacity: 0.85; }
.login-form { margin-top: 60px; }
.submit-wrap { margin: 32px 16px; }
</style>
