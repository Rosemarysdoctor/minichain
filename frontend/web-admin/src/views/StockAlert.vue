<template>
  <el-card shadow="never">
    <!-- 三个预警 tab：低库存 / 临期 / 呆滞 -->
    <el-tabs v-model="activeTab" @tab-change="loadAlerts">
      <el-tab-pane label="低库存预警" name="LOW_STOCK" />
      <el-tab-pane label="临期预警" name="NEAR_EXPIRE" />
      <el-tab-pane label="呆滞库存" name="DEAD_STOCK" />
    </el-tabs>

    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="skuCode" label="SKU 编码" width="130" />
      <el-table-column prop="skuName" label="SKU 名称" min-width="150" />
      <el-table-column prop="batchNo" label="批次号" width="130">
        <template #default="{ row }">{{ row.batchNo || '-' }}</template>
      </el-table-column>
      <el-table-column prop="warehouseName" label="仓库" width="120" />
      <el-table-column prop="locationCode" label="库位" width="100" align="center" />
      <!-- 各类型关键字段 -->
      <el-table-column v-if="activeTab === 'LOW_STOCK'" prop="quantity" label="当前库存" width="100" align="right" />
      <el-table-column v-if="activeTab === 'LOW_STOCK'" prop="minStock" label="安全库存" width="100" align="right" />
      <el-table-column v-if="activeTab === 'NEAR_EXPIRE'" prop="expireDate" label="到期日期" width="120" align="center" />
      <el-table-column v-if="activeTab === 'NEAR_EXPIRE'" prop="remainDays" label="剩余天数" width="100" align="center" />
      <el-table-column v-if="activeTab === 'DEAD_STOCK'" prop="lastOutboundDate" label="最后出库" width="120" align="center" />
      <el-table-column v-if="activeTab === 'DEAD_STOCK'" prop="idleDays" label="呆滞天数" width="100" align="center" />
      <el-table-column label="预警级别" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="LEVEL_TYPE[row.level] || 'info'">{{ LEVEL_MAP[row.level] || '一般' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="预警时间" width="170" />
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
import request from '../utils/request'

const LEVEL_MAP = { HIGH: '严重', MEDIUM: '重要', LOW: '一般' }
const LEVEL_TYPE = { HIGH: 'danger', MEDIUM: 'warning', LOW: 'info' }

const activeTab = ref('LOW_STOCK')
const loading = ref(false)
const list = ref([])
const total = ref(0)
const query = reactive({ page: 1, size: 10 })

// GET /api/inventory/alerts?type=LOW_STOCK -> 微服务 /alerts
async function loadAlerts() {
  loading.value = true
  try {
    const res = await request.get('/inventory/alerts', {
      params: { type: activeTab.value, ...query }
    })
    list.value = res.data?.list || res.data || []
    total.value = res.data?.total || list.value.length
  } finally {
    loading.value = false
  }
}

onMounted(loadAlerts)
</script>
