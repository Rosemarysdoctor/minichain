<template>
  <el-card shadow="never">
    <!-- 搜索栏 -->
    <el-form :inline="true" :model="query" class="search-bar">
      <el-form-item label="名称">
        <el-input v-model="query.name" placeholder="SKU 名称" clearable style="width: 180px" />
      </el-form-item>
      <el-form-item label="条码">
        <el-input v-model="query.barcode" placeholder="商品条码" clearable style="width: 180px" />
      </el-form-item>
      <el-form-item label="类目">
        <el-select v-model="query.categoryId" placeholder="全部类目" clearable style="width: 160px">
          <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="loadData">查询</el-button>
        <el-button type="success" @click="openDialog()">新增 SKU</el-button>
      </el-form-item>
    </el-form>

    <!-- 表格 -->
    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="skuCode" label="SKU 编码" width="140" />
      <el-table-column prop="name" label="SKU 名称" min-width="160" />
      <el-table-column prop="barcode" label="条码" width="150" />
      <el-table-column label="类目" width="120">
        <template #default="{ row }">{{ categoryName(row.categoryId) }}</template>
      </el-table-column>
      <el-table-column label="批次效期管理" width="130" align="center">
        <template #default="{ row }">
          {{ row.batchRequired ? '启用' : '不启用' }}
        </template>
      </el-table-column>
      <el-table-column prop="shelfLifeDays" label="保质期(天)" width="110" align="center" />
      <el-table-column label="上架状态" width="100" align="center">
        <template #default="{ row }">
          <el-switch :model-value="row.status === 1" @change="(v) => toggleSale(row, v)" />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDialog(row)">编辑</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      layout="total, prev, pager, next, sizes"
      @change="loadData"
    />

    <!-- 新增/编辑弹窗 -->
    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑 SKU' : '新增 SKU'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="SKU 名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入 SKU 名称" />
        </el-form-item>
        <el-form-item label="SKU 编码">
          <el-input v-model="form.skuCode" placeholder="留空则系统自动生成" />
        </el-form-item>
        <el-form-item label="条码" prop="barcode">
          <el-input v-model="form.barcode" placeholder="请输入商品条码" />
        </el-form-item>
        <el-form-item label="类目" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="请选择类目" style="width: 100%">
            <el-option v-for="c in categories" :key="c.id" :label="c.name" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="批次效期管理">
          <el-switch v-model="form.batchRequired" />
          <span class="tip">启用后出入库需按批次管理</span>
        </el-form-item>
        <el-form-item label="保质期(天)">
          <el-input-number v-model="form.shelfLifeDays" :min="0" style="width: 100%" />
          <span class="tip">用于临期预警，0 表示不限</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const loading = ref(false)
const saving = ref(false)
const list = ref([])
const total = ref(0)
const categories = ref([])
const query = reactive({ name: '', barcode: '', categoryId: null, page: 1, size: 10 })

const dialogVisible = ref(false)
const formRef = ref()
const emptyForm = { id: null, skuCode: '', name: '', barcode: '', categoryId: null, batchRequired: false, shelfLifeDays: 0, status: 1 }
const form = reactive({ ...emptyForm })
const rules = {
  name: [{ required: true, message: '请输入 SKU 名称', trigger: 'blur' }],
  barcode: [{ required: true, message: '请输入条码', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择类目', trigger: 'change' }]
}

async function loadData() {
  loading.value = true
  try {
    // GET /api/product/sku/page -> 微服务 /sku/page，返回 { total, records }
    const res = await request.get('/product/sku/page', { params: query })
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

async function loadCategories() {
  const res = await request.get('/product/category/list')
  categories.value = res.data || []
}

function categoryName(categoryId) {
  const c = categories.value.find((i) => i.id === categoryId)
  return c ? c.name : '-'
}

function openDialog(row) {
  Object.assign(form, emptyForm, row || {})
  dialogVisible.value = true
}

async function handleSave() {
  await formRef.value.validate()
  saving.value = true
  try {
    if (form.id) {
      // 后端编辑接口是 POST /sku/{id}
      await request.post(`/product/sku/${form.id}`, form)
    } else {
      await request.post('/product/sku', form)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    loadData()
  } finally {
    saving.value = false
  }
}

async function toggleSale(row, onSale) {
  // 上下架：POST /api/product/sku/{id}/status/{status}，status 1-上架 0-下架
  const status = onSale ? 1 : 0
  await request.post(`/product/sku/${row.id}/status/${status}`)
  row.status = status
  ElMessage.success(onSale ? '已上架' : '已下架')
}

onMounted(() => {
  loadData()
  loadCategories()
})
</script>

<style scoped>
.search-bar { margin-bottom: 4px; }
.tip { margin-left: 10px; font-size: 12px; color: #909399; }
</style>
