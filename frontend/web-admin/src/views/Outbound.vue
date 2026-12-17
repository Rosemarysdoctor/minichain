<template>
  <el-card shadow="never">
    <div class="toolbar">
      <span class="title">出库单管理</span>
      <el-button type="primary" @click="openCreate">新建出库单</el-button>
    </div>

    <!-- 出库单列表 -->
    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="outboundNo" label="出库单号" width="200" />
      <el-table-column prop="customerName" label="收货方" min-width="140">
        <template #default="{ row }">{{ row.customerName || '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="STATUS_TAG[row.status] || 'info'">{{ STATUS_MAP[row.status] || row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="170">
        <template #default="{ row }">{{ row.createTime ? String(row.createTime).replace('T', ' ').slice(0, 19) : '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="170" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button v-if="row.status !== 'SHIPPED'" link type="success" @click="handleComplete(row)">完成出库</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      layout="total, sizes, prev, pager, next"
      :page-sizes="[10, 20, 50]"
      @change="loadData"
    />

    <!-- 新建出库单弹窗 -->
    <el-dialog v-model="createVisible" title="新建出库单" width="600px">
      <el-form label-width="90px">
        <el-form-item label="收货方">
          <el-input v-model="createForm.customerName" placeholder="客户名称 / 收货方" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" placeholder="选填" />
        </el-form-item>
        <el-form-item label="出库明细">
          <div style="width: 100%">
            <div v-for="(it, idx) in createForm.items" :key="idx" style="display: flex; gap: 8px; margin-bottom: 8px">
              <el-select v-model="it.skuId" placeholder="选择 SKU" filterable style="flex: 1">
                <el-option v-for="s in skus" :key="s.id" :label="`${s.name}（${s.skuCode || s.barcode || s.id}）`" :value="s.id" />
              </el-select>
              <el-input-number v-model="it.qty" :min="1" style="width: 130px" />
              <el-button v-if="createForm.items.length > 1" type="danger" text @click="createForm.items.splice(idx, 1)">删除</el-button>
            </div>
            <el-button size="small" text type="primary" @click="createForm.items.push({ skuId: null, qty: 1 })">+ 添加商品</el-button>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 出库单详情弹窗 -->
    <el-dialog v-model="detailVisible" :title="`出库单详情 - ${detail.order?.outboundNo || ''}`" width="640px">
      <el-descriptions :column="2" border size="small" style="margin-bottom: 12px">
        <el-descriptions-item label="状态">
          <el-tag :type="STATUS_TAG[detail.order?.status] || 'info'">{{ STATUS_MAP[detail.order?.status] || detail.order?.status }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item label="收货方">{{ detail.order?.customerName || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-table v-loading="detailLoading" :data="detail.items" border size="small">
        <el-table-column prop="skuName" label="SKU 名称" min-width="140" />
        <el-table-column prop="batchNo" label="批次" width="110">
          <template #default="{ row }">{{ row.batchNo || '-' }}</template>
        </el-table-column>
        <el-table-column prop="locationCode" label="库位" width="100" align="center">
          <template #default="{ row }">{{ row.locationCode || '-' }}</template>
        </el-table-column>
        <el-table-column prop="quantity" label="应拣" width="80" align="right" />
        <el-table-column prop="picked" label="已拣" width="80" align="right" />
      </el-table>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../utils/request'

const STATUS_MAP = {
  WAIT_PICK: '待拣货',
  PICKING: '拣货中',
  WAIT_REVIEW: '待复核',
  SHIPPED: '已发货',
  CANCELLED: '已取消'
}
const STATUS_TAG = {
  WAIT_PICK: 'primary',
  PICKING: 'warning',
  WAIT_REVIEW: 'warning',
  SHIPPED: 'success',
  CANCELLED: 'info'
}

const loading = ref(false)
const saving = ref(false)
const list = ref([])
const total = ref(0)
const skus = ref([])
const query = reactive({ page: 1, size: 10 })

const createVisible = ref(false)
const createForm = reactive({ customerName: '', remark: '', items: [{ skuId: null, qty: 1 }] })

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = reactive({ order: null, items: [] })

// GET /api/inventory/outbound/page -> 微服务 /outbound/page
async function loadData() {
  loading.value = true
  try {
    const res = await request.get('/inventory/outbound/page', { params: query })
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

function openCreate() {
  createForm.customerName = ''
  createForm.remark = ''
  createForm.items = [{ skuId: null, qty: 1 }]
  createVisible.value = true
}

// POST /api/inventory/outbound/create
async function handleCreate() {
  const items = createForm.items.filter((i) => i.skuId)
  if (!items.length) return ElMessage.warning('请至少选择一个商品')
  saving.value = true
  try {
    await request.post('/inventory/outbound/create', {
      order: { customerName: createForm.customerName, remark: createForm.remark },
      items: items.map((i) => ({ skuId: i.skuId, qty: i.qty }))
    })
    ElMessage.success('出库单已创建')
    createVisible.value = false
    loadData()
  } finally {
    saving.value = false
  }
}

// GET /api/inventory/outbound/{no} -> 微服务 /outbound/{no}
async function openDetail(row) {
  detail.order = row
  detail.items = []
  detailVisible.value = true
  detailLoading.value = true
  try {
    const res = await request.get(`/inventory/outbound/${encodeURIComponent(row.outboundNo)}`)
    detail.items = res.data?.items || []
  } finally {
    detailLoading.value = false
  }
}

// 完成出库：拣货剩余数量 + 复核发货，把出库单推进到 SHIPPED
async function handleComplete(row) {
  await ElMessageBox.confirm(`确认完成出库单「${row.outboundNo}」？将自动拣货并发货出库`, '提示', { type: 'warning' })
  const res = await request.get(`/inventory/outbound/${encodeURIComponent(row.outboundNo)}`)
  const orderId = res.data?.id
  const items = res.data?.items || []
  if (!orderId) return ElMessage.error('出库单不存在')
  // 逐步拣货：拣剩余未拣数量（FEFO 分配 + 锁定库存）
  for (const it of items) {
    const remain = (it.quantity || 0) - (it.picked || 0)
    if (remain > 0) {
      await request.post(`/inventory/outbound/${orderId}/pick`, { skuId: it.skuId, qty: remain })
    }
  }
  // 复核发货：扣减库存
  await request.post(`/inventory/outbound/${orderId}/ship`)
  ElMessage.success('出库已完成')
  loadData()
}

onMounted(() => {
  loadData()
  request.get('/product/sku/list').then((res) => { skus.value = res.data || [] })
})
</script>

<style scoped>
.toolbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.title { font-size: 16px; font-weight: bold; }
</style>
