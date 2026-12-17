<template>
  <div class="login-page">
    <el-card class="login-card">
      <div class="login-title">
        <el-icon :size="26" color="#409EFF"><Box /></el-icon>
        <h2>云链 MiniChain 供应商端</h2>
      </div>
      <el-form ref="formRef" :model="form" :rules="rules" @keyup.enter="handleLogin">
        <el-form-item prop="username">
          <el-input v-model="form.username" placeholder="供应商账号" size="large">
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
        还没有账号？<el-link type="primary" @click="registerVisible = true">供应商注册</el-link>
      </div>
    </el-card>

    <!-- 供应商注册弹窗 -->
    <el-dialog v-model="registerVisible" title="供应商注册" width="420px">
      <el-form ref="regRef" :model="regForm" :rules="regRules" label-width="90px">
        <el-form-item label="供应商名称" prop="supplierName">
          <el-input v-model="regForm.supplierName" placeholder="公司/店铺名称" />
        </el-form-item>
        <el-form-item label="联系人" prop="contact">
          <el-input v-model="regForm.contact" placeholder="联系人姓名" />
        </el-form-item>
        <el-form-item label="联系电话" prop="phone">
          <el-input v-model="regForm.phone" placeholder="手机号" />
        </el-form-item>
        <el-form-item label="地址">
          <el-input v-model="regForm.address" placeholder="经营地址（可选）" />
        </el-form-item>
        <el-form-item label="登录账号" prop="username">
          <el-input v-model="regForm.username" placeholder="设置登录账号" />
        </el-form-item>
        <el-form-item label="登录密码" prop="password">
          <el-input v-model="regForm.password" type="password" show-password placeholder="至少 6 位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="registerVisible = false">取消</el-button>
        <el-button type="primary" :loading="registering" @click="handleRegister">提交注册</el-button>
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
const regRef = ref()
const regForm = reactive({ supplierName: '', contact: '', phone: '', address: '', username: '', password: '' })
const regRules = {
  supplierName: [{ required: true, message: '请输入供应商名称', trigger: 'blur' }],
  contact: [{ required: true, message: '请输入联系人', trigger: 'blur' }],
  username: [{ required: true, message: '请设置登录账号', trigger: 'blur' }],
  password: [{ required: true, min: 6, message: '密码至少 6 位', trigger: 'blur' }]
}

async function handleLogin() {
  await formRef.value.validate()
  loading.value = true
  try {
    // POST /api/user/login
    const res = await request.post('/user/login', form)
    const data = res.data || {}
    sessionStorage.setItem('token', data.token)
    sessionStorage.setItem('userInfo', JSON.stringify(data))
    ElMessage.success('登录成功')
    router.push('/inbound-apply')
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  await regRef.value.validate()
  registering.value = true
  try {
    // POST /api/user/supplier/register -> 微服务 /supplier/register
    const res = await request.post('/user/supplier/register', regForm)
    const data = res.data || {}
    sessionStorage.setItem('token', data.token)
    sessionStorage.setItem('userInfo', JSON.stringify(data))
    ElMessage.success('注册成功，已自动登录')
    registerVisible.value = false
    router.push('/inbound-apply')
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
  background: linear-gradient(135deg, #2b6f3f 0%, #67c23a 100%);
}
.login-card { width: 380px; padding: 8px 12px; }
.login-title { display: flex; align-items: center; justify-content: center; gap: 10px; margin-bottom: 24px; }
.login-title h2 { font-size: 18px; color: #303133; }
.register-tip { text-align: center; margin-top: 8px; font-size: 13px; color: #909399; }
</style>
