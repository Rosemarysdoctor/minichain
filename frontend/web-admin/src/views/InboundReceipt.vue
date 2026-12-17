<template>
  <el-card shadow="never">
    <template #header>
      <div style="display: flex; justify-content: space-between; align-items: center">
        <span>待收货（供应商入库申请）</span>
        <el-button size="small" @click="loadData">刷新</el-button>
      </div>
    </template>

    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="inboundNo" label="入库单号" width="180" />
      <el-table-column label="供应商" width="180">
        <template #default="{ row }">{{ row.supplierName || `供应商${row.supplierId}` }}</template>
      </el-table-column>
      <el-table-column prop="orderNo" label="关联采购单" width="180">
        <template #default="{ row }">{{ row.orderNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="金额(元)" width="120" align="right">
        <template #default="{ row }">{{ row.totalAmount != null ? Number(row.totalAmount).toFixed(2) : '-' }}</template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip />
      <el-table-column prop="createTime" label="提交时间" width="170" />
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" @click="confirmReceipt(row)">确认收货</el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无待收货的入库申请" />
      </template>
    </el-table>
  </el-card>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../utils/request'

const loading = ref(false)
const list = ref([])

async function loadData() {
  loading.value = true
  try {
    // GET /api/purchase/inbound/pending -> 微服务 /inbound/pending
    const res = await request.get('/purchase/inbound/pending')
    list.value = res.data || []
  } finally {
    loading.value = false
  }
}

async function confirmReceipt(row) {
  await ElMessageBox.confirm(`确认已收到供应商「${row.supplierName || row.supplierId}」的到货？确认后采购单将进入结算环节。`, '确认收货', { type: 'warning' })
  await request.post(`/purchase/inbound/${row.id}/confirm`)
  ElMessage.success('已确认收货')
  loadData()
}

onMounted(loadData)
</script>
