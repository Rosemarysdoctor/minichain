<template>
  <el-card shadow="never">
    <!-- 三个预警 tab：低库存 / 临期 / 呆滞 -->
    <el-tabs v-model="activeTab" @tab-change="loadAlerts">
      <el-tab-pane label="低库存预警" name="LOW_STOCK" />
      <el-tab-pane label="临期预警" name="EXPIRING" />
      <el-tab-pane label="呆滞库存" name="STAGNANT" />
    </el-tabs>

    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="skuCode" label="SKU 编码" width="130" />
      <el-table-column prop="skuName" label="SKU 名称" min-width="150" />
      <el-table-column prop="batchNo" label="批次号" width="130">
        <template #default="{ row }">{{ row.batchNo || '-' }}</template>
      </el-table-column>
      <el-table-column prop="warehouseName" label="仓库" width="120">
        <template #default="{ row }">{{ row.warehouseName || '-' }}</template>
      </el-table-column>
      <el-table-column prop="locationCode" label="库位" width="100" align="center">
        <template #default="{ row }">{{ row.locationCode || '-' }}</template>
      </el-table-column>
      <!-- 各类型关键字段 -->
      <el-table-column v-if="activeTab === 'LOW_STOCK'" prop="quantity" label="当前库存" width="100" align="right" />
      <el-table-column v-if="activeTab === 'LOW_STOCK'" prop="minStock" label="安全库存" width="100" align="right" />
      <el-table-column v-if="activeTab === 'EXPIRING'" prop="expireDate" label="到期日期" width="120" align="center">
        <template #default="{ row }">{{ row.expireDate || '-' }}</template>
      </el-table-column>
      <el-table-column v-if="activeTab === 'EXPIRING'" prop="remainDays" label="剩余天数" width="100" align="center">
        <template #default="{ row }">{{ row.remainDays ?? '-' }}</template>
      </el-table-column>
      <el-table-column v-if="activeTab === 'STAGNANT'" prop="lastOutboundDate" label="最后出库" width="160" align="center">
        <template #default="{ row }">{{ row.lastOutboundDate ? String(row.lastOutboundDate).slice(0, 16) : '-' }}</template>
      </el-table-column>
      <el-table-column v-if="activeTab === 'STAGNANT'" prop="idleDays" label="呆滞天数" width="100" align="center">
        <template #default="{ row }">{{ row.idleDays ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="预警级别" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="LEVEL_TYPE[row.level] || 'info'">{{ LEVEL_MAP[row.level] || '一般' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="预警时间" width="170">
        <template #default="{ row }">{{ row.createdAt ? String(row.createdAt).replace('T', ' ').slice(0, 19) : '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center" fixed="right">
        <template #default="{ row }">
          <el-tag :type="row.handled === 1 ? 'danger' : 'success'">{{ row.handled === 1 ? '未处理' : '已处理' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="90" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-if="row.handled === 1" link type="primary" @click="handleAlert(row)">处理</el-button>
          <span v-else>-</span>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      layout="total, prev, pager, next"
      @change="loadAlerts"
    />
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '../utils/request'

const LEVEL_MAP = { HIGH: '严重', MEDIUM: '重要', LOW: '一般' }
const LEVEL_TYPE = { HIGH: 'danger', MEDIUM: 'warning', LOW: 'info' }

const activeTab = ref('LOW_STOCK')
const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({ page: 1, size: 10 })

// GET /api/inventory/location/alerts?type=LOW_STOCK -> 微服务 /location/alerts
async function loadAlerts() {
  loading.value = true
  try {
    const res = await request.get('/inventory/location/alerts', {
      params: { type: activeTab.value, ...query }
    })
    // 后端返回 { code, message, data: { total, records } }
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

// 处理预警：POST /inventory/location/alerts/{id}/handle
async function handleAlert(row) {
  await ElMessageBox.confirm(`确认处理该条「${row.skuName || row.skuCode}」预警？`, '提示', { type: 'warning' })
  await request.post(`/inventory/location/alerts/${row.id}/handle`)
  ElMessage.success('已处理')
  loadAlerts()
}

onMounted(loadAlerts)
</script>
