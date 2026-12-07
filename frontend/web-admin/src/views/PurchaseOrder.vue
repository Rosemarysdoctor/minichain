<template>
  <el-card shadow="never">
    <!-- 状态筛选 -->
    <el-form :inline="true" class="search-bar">
      <el-form-item label="状态">
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 160px" @change="loadData">
          <el-option v-for="(label, key) in STATUS_MAP" :key="key" :label="label" :value="key" />
        </el-select>
      </el-form-item>
      <el-form-item label="采购单号">
        <el-input v-model="query.orderNo" placeholder="采购单号" clearable style="width: 200px" @keyup.enter="loadData" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="loadData">查询</el-button>
        <el-button type="success" @click="openCreate">新增采购单</el-button>
      </el-form-item>
    </el-form>

    <!-- 列表 -->
    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="orderNo" label="采购单号" width="160" />
      <el-table-column label="供应商" width="160">
        <template #default="{ row }">{{ supplierNameOf(row.supplierId) }}</template>
      </el-table-column>
      <el-table-column label="明细数" width="80" align="center">
        <template #default="{ row }">{{ row.items?.length ?? row.itemCount ?? '-' }}</template>
      </el-table-column>
      <el-table-column prop="totalAmount" label="总金额(元)" width="120" align="right" />
      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="STATUS_TYPE[row.status] || 'info'">{{ STATUS_MAP[row.status] || row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="创建时间" width="170" />
      <el-table-column label="操作" min-width="280" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">明细</el-button>
          <!-- 操作按钮按状态显示 -->
          <el-button v-if="row.status === 'DRAFT'" link type="primary" @click="submit(row)">提交审批</el-button>
          <el-button v-if="row.status === 'PENDING_APPROVAL'" link type="warning" @click="approve(row)">审批</el-button>
          <el-button v-if="row.status === 'APPROVED'" link type="success" @click="placeOrder(row)">下单</el-button>
          <el-button
            v-if="['DRAFT', 'PENDING_APPROVAL', 'APPROVED'].includes(row.status)"
            link
            type="danger"
            @click="cancel(row)"
          >取消</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      layout="total, prev, pager, next"
      @change="loadData"
    />

    <!-- 新增采购单弹窗 -->
    <el-dialog v-model="createVisible" title="新增采购单" width="700px">
      <el-form label-width="90px">
        <el-form-item label="供应商" required>
          <el-select v-model="newOrder.supplierId" placeholder="请选择供应商" style="width: 300px">
            <el-option v-for="s in suppliers" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <div class="item-header">
        <span style="font-weight: bold">采购明细</span>
        <el-button type="primary" size="small" @click="addItem">添加明细</el-button>
      </div>
      <el-table :data="newOrder.items" border size="small">
        <el-table-column label="SKU" min-width="180">
          <template #default="{ row }">
            <el-select v-model="row.skuId" placeholder="选择商品 SKU" filterable>
              <el-option v-for="s in skus" :key="s.id" :label="s.name" :value="s.id" />
            </el-select>
          </template>
        </el-table-column>
        <el-table-column label="数量" width="130">
          <template #default="{ row }">
            <el-input-number v-model="row.quantity" :min="1" size="small" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="单价(元)" width="140">
          <template #default="{ row }">
            <el-input-number v-model="row.price" :min="0" :precision="2" size="small" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="70" align="center">
          <template #default="{ $index }">
            <el-button link type="danger" size="small" @click="newOrder.items.splice($index, 1)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleCreate">保存草稿</el-button>
      </template>
    </el-dialog>

    <!-- 采购单明细弹窗 -->
    <el-dialog v-model="detailVisible" title="采购单明细" width="760px">
      <div v-if="detailOrder" class="detail-header">
        <el-descriptions :column="3" border size="small">
          <el-descriptions-item label="采购单号">{{ detailOrder.orderNo }}</el-descriptions-item>
          <el-descriptions-item label="供应商">{{ supplierNameOf(detailOrder.supplierId) }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="STATUS_TYPE[detailOrder.status] || 'info'">{{ STATUS_MAP[detailOrder.status] || detailOrder.status }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="总金额(元)">{{ detailOrder.totalAmount }}</el-descriptions-item>
          <el-descriptions-item label="创建时间" :span="2">{{ detailOrder.createTime }}</el-descriptions-item>
        </el-descriptions>
      </div>

      <el-table v-loading="detailLoading" :data="detailItems" border stripe style="margin-top: 12px">
        <el-table-column prop="skuCode" label="SKU 编码" width="120" />
        <el-table-column prop="skuName" label="SKU 名称" min-width="150" />
        <el-table-column prop="unit" label="单位" width="70" align="center" />
        <el-table-column prop="qty" label="采购数量" width="90" align="right" />
        <el-table-column prop="price" label="单价(元)" width="100" align="right" />
        <el-table-column prop="arrivedQty" label="已到货" width="80" align="right" />
        <el-table-column label="小计(元)" width="110" align="right">
          <template #default="{ row }">{{ (Number(row.qty) * Number(row.price)).toFixed(2) }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../utils/request'

// 状态映射：草稿/待审批/已审批/已下单/部分到货/已完成/已取消
const STATUS_MAP = {
  DRAFT: '草稿',
  PENDING_APPROVAL: '待审批',
  APPROVED: '已审批',
  ORDERED: '已下单',
  PARTIAL_RECEIVED: '部分到货',
  COMPLETED: '已完成',
  CANCELLED: '已取消'
}
const STATUS_TYPE = {
  DRAFT: 'info',
  PENDING_APPROVAL: 'warning',
  APPROVED: 'primary',
  ORDERED: 'success',
  PARTIAL_RECEIVED: 'warning',
  COMPLETED: 'success',
  CANCELLED: 'danger'
}

const loading = ref(false)
const saving = ref(false)
const list = ref([])
const total = ref(0)
const suppliers = ref([])
const skus = ref([])
const query = reactive({ status: null, orderNo: '', page: 1, size: 10 })

const createVisible = ref(false)
const newOrder = reactive({ supplierId: null, items: [{ skuId: null, quantity: 1, price: 0 }] })

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailOrder = ref(null)
const detailItems = ref([])

// 打开明细弹窗
async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detailOrder.value = row
  detailItems.value = []
  try {
    // GET /api/purchase/order/{id} -> 微服务 /order/{id}
    const res = await request.get(`/purchase/order/${row.id}`)
    detailOrder.value = res.data?.order || row
    detailItems.value = res.data?.items || []
  } finally {
    detailLoading.value = false
  }
}

// 供应商名称映射
function supplierNameOf(id) {
  const s = suppliers.value.find((x) => x.id === id)
  return s?.name || (id != null ? `供应商${id}` : '-')
}

async function loadData() {
  loading.value = true
  try {
    // GET /api/purchase/order/page -> 微服务 /order/page
    const res = await request.get('/purchase/order/page', { params: query })
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

function openCreate() {
  newOrder.supplierId = null
  newOrder.items = [{ skuId: null, quantity: 1, price: 0 }]
  createVisible.value = true
}

function addItem() {
  newOrder.items.push({ skuId: null, quantity: 1, price: 0 })
}

async function handleCreate() {
  if (!newOrder.supplierId) return ElMessage.warning('请选择供应商')
  if (!newOrder.items.length || newOrder.items.some((i) => !i.skuId)) {
    return ElMessage.warning('请完善采购明细')
  }
  saving.value = true
  try {
    // POST /api/purchase/order/create -> 微服务 /order/create
    // 后端期望 { order: {...}, items: [{ skuId, qty, price }] }
    await request.post('/purchase/order/create', {
      order: { supplierId: newOrder.supplierId },
      items: newOrder.items.map((i) => ({ skuId: i.skuId, qty: i.quantity, price: i.price }))
    })
    ElMessage.success('采购单已保存')
    createVisible.value = false
    loadData()
  } finally {
    saving.value = false
  }
}

// 提交审批
async function submit(row) {
  await ElMessageBox.confirm(`确认提交采购单 ${row.orderNo} 审批？`)
  await request.post(`/purchase/order/${row.id}/submit`)
  ElMessage.success('已提交审批')
  loadData()
}

// 审批
async function approve(row) {
  await ElMessageBox.confirm(`确认审批通过采购单 ${row.orderNo}？`)
  await request.post(`/purchase/order/${row.id}/approve`)
  ElMessage.success('审批通过')
  loadData()
}

// 下单
async function placeOrder(row) {
  await ElMessageBox.confirm(`确认对采购单 ${row.orderNo} 下单？`)
  await request.post(`/purchase/order/${row.id}/place-order`)
  ElMessage.success('下单成功')
  loadData()
}

// 取消
async function cancel(row) {
  await ElMessageBox.confirm(`确认取消采购单 ${row.orderNo}？`, '提示', { type: 'warning' })
  await request.post(`/purchase/order/${row.id}/cancel`)
  ElMessage.success('已取消')
  loadData()
}

onMounted(async () => {
  loadData()
  // 供应商与 SKU 下拉数据
  request.get('/purchase/supplier/list').then((res) => { suppliers.value = res.data || [] })
  request.get('/product/sku/list').then((res) => { skus.value = res.data || [] })
})
</script>

<style scoped>
.search-bar { margin-bottom: 4px; }
.item-header { display: flex; justify-content: space-between; align-items: center; margin: 8px 0; }
</style>
