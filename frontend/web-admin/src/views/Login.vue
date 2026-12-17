<template>
  <div class="login-page">
    <el-card class="login-card">
      <div class="login-title">
        <el-icon :size="28" color="#409EFF"><Box /></el-icon>
        <h2>云链 MiniChain 管理后台</h2>
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="0" @keyup.enter="handleLogin">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="账号" size="large">
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="密码" size="large">
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" size="large" style="width: 100%" :loading="loading" @click="handleLogin">
            登 录
          </el-button>
        </el-form-item>
      </el-form>
      <div class="register-tip">
        还没有账号？
        <el-button link type="primary" @click="registerVisible = true">老板注册</el-button>
      </div>
    </el-card>

    <!-- 老板自助注册弹窗 -->
    <el-dialog v-model="registerVisible" title="老板自助注册" width="520px">
      <el-form :model="regForm" label-width="100px">
        <el-form-item label="公司/组织名称" required>
          <el-input v-model="regForm.orgName" placeholder="例如：张三百货批发" />
        </el-form-item>
        <el-form-item label="登录账号" required>
          <el-input v-model="regForm.username" placeholder="用于登录的账号" />
        </el-form-item>
        <el-form-item label="登录密码" required>
          <el-input v-model="regForm.password" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="联系人">
          <el-input v-model="regForm.contact" placeholder="老板姓名（选填）" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="regForm.phone" placeholder="选填" />
        </el-form-item>
        <el-form-item label="默认仓库名">
          <el-input v-model="regForm.warehouseName" placeholder="留空则用「默认仓库」" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="registerVisible = false">取消</el-button>
        <el-button type="primary" :loading="registering" @click="handleRegister">注册并登录</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const router = useRouter()
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '' })
const rules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

const registerVisible = ref(false)
const registering = ref(false)
const regForm = reactive({ orgName: '', username: '', password: '', contact: '', phone: '', warehouseName: '' })

async function handleLogin() {
  await formRef.value.validate()
  loading.value = true
  try {
    // POST /api/user/login -> 微服务 /login
    const res = await request.post('/user/login', form)
    const data = res.data || {}
    sessionStorage.setItem('token', data.token)
    sessionStorage.setItem('userInfo', JSON.stringify({
      userId: data.userId,
      username: data.username,
      nickname: data.nickname,
      orgId: data.orgId
    }))
    ElMessage.success('登录成功')
    router.push('/dashboard')
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  if (!regForm.orgName) return ElMessage.warning('请填写公司/组织名称')
  if (!regForm.username) return ElMessage.warning('请填写登录账号')
  if (!regForm.password || regForm.password.length < 6) return ElMessage.warning('密码至少 6 位')
  registering.value = true
  try {
    // POST /api/user/register -> 微服务 /register
    const res = await request.post('/user/register', regForm)
    const data = res.data || {}
    sessionStorage.setItem('token', data.token)
    sessionStorage.setItem('userInfo', JSON.stringify({
      userId: data.userId,
      username: data.username,
      orgId: data.orgId,
      orgName: data.orgName,
      warehouseId: data.warehouseId
    }))
    ElMessage.success('注册成功，已自动登录')
    registerVisible.value = false
    router.push('/dashboard')
  } finally {
    registering.value = false
  }
}
</script>

<style scoped>
.login-page {
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #1f3a5f 0%, #409eff 100%);
}
.login-card { width: 380px; padding: 8px 12px; }
.login-title { display: flex; align-items: center; justify-content: center; gap: 10px; margin-bottom: 24px; }
.login-title h2 { font-size: 18px; color: #303133; }
.register-tip { text-align: center; margin-top: 8px; font-size: 14px; color: #606266; }
</style>
