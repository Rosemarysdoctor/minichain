<template>
  <el-card shadow="never">
    <div class="toolbar">
      <span class="title">仓库管理</span>
      <el-button type="success" @click="openCreate">新建仓库</el-button>
    </div>

    <!-- 仓库列表 -->
    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="whCode" label="仓库编码" width="160" />
      <el-table-column prop="whName" label="仓库名称" min-width="160" />
      <el-table-column prop="address" label="地址" min-width="180">
        <template #default="{ row }">{{ row.address || '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="库位数" width="90" align="center">
        <template #default="{ row }">{{ row._locCount ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openLocations(row)">库位</el-button>
          <el-button link type="warning" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新建/编辑仓库弹窗 -->
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑仓库' : '新建仓库'" width="480px">
      <el-form label-width="90px">
        <el-form-item label="仓库名称" required>
          <el-input v-model="form.whName" placeholder="例如：一号仓" />
        </el-form-item>
        <el-form-item label="仓库编码">
          <el-input v-model="form.whCode" placeholder="留空自动生成" />
        </el-form-item>
        <el-form-item label="仓库地址">
          <el-input v-model="form.address" placeholder="选填" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>

    <!-- 库位管理弹窗 -->
    <el-dialog v-model="locVisible" :title="`库位管理 - ${currentWh?.whName || ''}`" width="640px">
      <div class="loc-toolbar">
        <el-button type="success" size="small" @click="openLocCreate">新增库位</el-button>
      </div>
      <el-table v-loading="locLoading" :data="locations" border stripe size="small">
        <el-table-column prop="locationCode" label="库位编码" width="130" />
        <el-table-column prop="zone" label="存储区" width="110" />
        <el-table-column prop="aisle" label="巷道" width="70" align="center" />
        <el-table-column prop="shelf" label="货架" width="70" align="center" />
        <el-table-column prop="position" label="位" width="60" align="center" />
        <el-table-column prop="capacity" label="容量" width="80" align="right" />
        <el-table-column prop="heatScore" label="热度分" width="80" align="right" />
        <el-table-column label="状态" width="80" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" align="center">
          <template #default="{ row }">
            <el-button link :type="row.status === 1 ? 'warning' : 'success'" @click="toggleLoc(row)">
              {{ row.status === 1 ? '停用' : '启用' }}
            </el-button>
            <el-button link type="danger" @click="deleteLoc(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-dialog>

    <!-- 新增库位弹窗 -->
    <el-dialog v-model="locCreateVisible" title="新增库位" width="480px">
      <el-form label-width="90px">
        <el-form-item label="库位编码" required>
          <el-input v-model="newLoc.locationCode" placeholder="例如：A-01-01-03" />
        </el-form-item>
        <el-form-item label="存储区">
          <el-input v-model="newLoc.zone" placeholder="例如：SNACK" />
        </el-form-item>
        <el-form-item label="巷道">
          <el-input v-model="newLoc.aisle" placeholder="例如：A01" />
        </el-form-item>
        <el-form-item label="货架">
          <el-input v-model="newLoc.shelf" placeholder="例如：01" />
        </el-form-item>
        <el-form-item label="位">
          <el-input v-model="newLoc.position" placeholder="例如：03" />
        </el-form-item>
        <el-form-item label="容量">
          <el-input-number v-model="newLoc.capacity" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="locCreateVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleLocSave">保存</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../utils/request'

const loading = ref(false)
const saving = ref(false)
const list = ref([])
const dialogVisible = ref(false)
const form = reactive({ id: null, whName: '', whCode: '', address: '' })

const locVisible = ref(false)
const locLoading = ref(false)
const locations = ref([])
const currentWh = ref(null)
const locCreateVisible = ref(false)
const newLoc = reactive({ locationCode: '', zone: '', aisle: '', shelf: '', position: '', capacity: 0 })

async function loadData() {
  loading.value = true
  try {
    // GET /api/inventory/warehouse/list -> 微服务 /warehouse/list
    const res = await request.get('/inventory/warehouse/list')
    const rows = res.data || []
    list.value = rows
    // 统计每个仓库的库位数
    for (const r of rows) {
      try {
        const lr = await request.get(`/inventory/warehouse/${r.id}/locations`)
        r._locCount = (lr.data || []).length
      } catch {
        r._locCount = '-'
      }
    }
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.id = null
  form.whName = ''
  form.whCode = ''
  form.address = ''
  dialogVisible.value = true
}

function openEdit(row) {
  form.id = row.id
  form.whName = row.whName
  form.whCode = row.whCode
  form.address = row.address
  dialogVisible.value = true
}

async function handleSave() {
  if (!form.whName) return ElMessage.warning('请填写仓库名称')
  saving.value = true
  try {
    if (form.id) {
      await request.put(`/inventory/warehouse/${form.id}`, { whName: form.whName, whCode: form.whCode, address: form.address })
    } else {
      await request.post('/inventory/warehouse/create', { whName: form.whName, whCode: form.whCode, address: form.address })
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    loadData()
  } finally {
    saving.value = false
  }
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确认删除仓库「${row.whName}」？删除前需先清空库位`, '提示', { type: 'warning' })
  await request.delete(`/inventory/warehouse/${row.id}`)
  ElMessage.success('已删除')
  loadData()
}

async function openLocations(row) {
  currentWh.value = row
  locVisible.value = true
  locLoading.value = true
  try {
    const res = await request.get(`/inventory/warehouse/${row.id}/locations`)
    locations.value = res.data || []
  } finally {
    locLoading.value = false
  }
}

function openLocCreate() {
  newLoc.locationCode = ''
  newLoc.zone = ''
  newLoc.aisle = ''
  newLoc.shelf = ''
  newLoc.position = ''
  newLoc.capacity = 0
  locCreateVisible.value = true
}

async function handleLocSave() {
  if (!newLoc.locationCode) return ElMessage.warning('请填写库位编码')
  saving.value = true
  try {
    await request.post(`/inventory/warehouse/${currentWh.value.id}/locations`, newLoc)
    ElMessage.success('库位已创建')
    locCreateVisible.value = false
    openLocations(currentWh.value)
  } finally {
    saving.value = false
  }
}

// 停用 / 启用库位
async function toggleLoc(row) {
  const action = row.status === 1 ? '停用' : '启用'
  await ElMessageBox.confirm(`确认${action}库位「${row.locationCode}」？`, '提示', { type: 'warning' })
  await request.put(`/inventory/warehouse/locations/${row.id}/status`, null, { params: { status: row.status === 1 ? 0 : 1 } })
  ElMessage.success(`已${action}`)
  openLocations(currentWh.value)
}

// 删除库位
async function deleteLoc(row) {
  await ElMessageBox.confirm(`确认删除库位「${row.locationCode}」？库位下需无库存`, '提示', { type: 'warning' })
  await request.delete(`/inventory/warehouse/locations/${row.id}`)
  ElMessage.success('已删除')
  openLocations(currentWh.value)
}

onMounted(loadData)
</script>

<style scoped>
.toolbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.title { font-size: 16px; font-weight: bold; }
.loc-toolbar { margin-bottom: 10px; }
</style>
