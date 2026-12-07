<template>
  <el-card shadow="never">
    <template #header>
      <div style="display: flex; justify-content: space-between; align-items: center">
        <span>供应商管理</span>
        <el-button type="primary" @click="openBind">绑定供应商</el-button>
      </div>
    </template>

    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="supplierName" label="供应商名称" min-width="180" />
      <el-table-column prop="contact" label="联系人" width="120" />
      <el-table-column prop="phone" label="联系电话" width="140" />
      <el-table-column prop="address" label="地址" min-width="200" />
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '合作中' : '已解除' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" align="center">
        <template #default="{ row }">
          <el-button link type="danger" @click="handleUnbind(row)">解绑</el-button>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <!-- 绑定供应商弹窗 -->
  <el-dialog v-model="bindVisible" title="绑定供应商" width="480px">
    <el-select v-model="selectedSupplierId" filterable placeholder="选择要绑定的供应商" style="width: 100%">
      <el-option v-for="s in pool" :key="s.id" :label="`${s.supplierName}（${s.contact || '无联系人'}）`" :value="s.id" />
    </el-select>
    <template #footer>
      <el-button @click="bindVisible = false">取消</el-button>
      <el-button type="primary" :loading="binding" @click="handleBind">确认绑定</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../utils/request'

const loading = ref(false)
const list = ref([])
const bindVisible = ref(false)
const binding = ref(false)
const pool = ref([])
const selectedSupplierId = ref(null)

async function loadList() {
  loading.value = true
  try {
    const res = await request.get('/purchase/supplier/relation/list')
    list.value = res.data || []
  } finally {
    loading.value = false
  }
}

async function loadPool() {
  const res = await request.get('/purchase/supplier/relation/pool')
  pool.value = res.data || []
}

function openBind() {
  selectedSupplierId.value = null
  bindVisible.value = true
  loadPool()
}

async function handleBind() {
  if (!selectedSupplierId.value) {
    ElMessage.warning('请选择供应商')
    return
  }
  binding.value = true
  try {
    await request.post('/purchase/supplier/relation/bind', { supplierId: selectedSupplierId.value })
    ElMessage.success('绑定成功')
    bindVisible.value = false
    loadList()
  } finally {
    binding.value = false
  }
}

async function handleUnbind(row) {
  await ElMessageBox.confirm(`确认解绑供应商「${row.supplierName}」？`, '提示', { type: 'warning' })
  await request.post('/purchase/supplier/relation/unbind', { supplierId: row.id })
  ElMessage.success('已解绑')
  loadList()
}

onMounted(loadList)
</script>
