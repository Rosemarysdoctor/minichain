<template>
  <el-card shadow="never">
    <!-- 筛选栏 -->
    <el-form :inline="true" :model="query" class="search-bar">
      <el-form-item label="SKU">
        <el-select v-model="query.skuId" placeholder="选择 SKU" clearable filterable style="width: 200px">
          <el-option v-for="s in skus" :key="s.id" :label="s.name" :value="s.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="操作类型">
        <el-select v-model="query.opType" placeholder="全部类型" clearable style="width: 140px">
          <el-option v-for="(label, key) in OP_TYPE_MAP" :key="key" :label="label" :value="key" />
        </el-select>
      </el-form-item>
      <el-form-item label="关联单号">
        <el-input v-model="query.bizNo" placeholder="采购单/出库单号" clearable style="width: 180px" @keyup.enter="loadData" />
      </el-form-item>
      <el-form-item label="时间">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          style="width: 260px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="loadData">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <!-- 流水表格 -->
    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="createTime" label="发生时间" width="170" />
      <el-table-column prop="skuCode" label="SKU 编码" width="120" />
      <el-table-column prop="skuName" label="SKU 名称" min-width="150" />
      <el-table-column prop="batchNo" label="批次号" width="120">
        <template #default="{ row }">{{ row.batchNo || '-' }}</template>
      </el-table-column>
      <el-table-column prop="locationCode" label="库位" width="100" align="center">
        <template #default="{ row }">{{ row.locationCode || '-' }}</template>
      </el-table-column>
      <el-table-column label="类型" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="OP_TYPE_TAG[row.opType] || 'info'">{{ OP_TYPE_MAP[row.opType] || row.opType }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="变动数量" width="100" align="right">
        <template #default="{ row }">
          <span :style="{ color: row.opType === 'OUT' || row.opType === 'LOSS' ? '#67C23A' : '#F56C6C', fontWeight: 'bold' }">
            {{ row.opType === 'OUT' || row.opType === 'LOSS' ? '-' : '+' }}{{ row.qty }}
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="bizNo" label="关联单号" width="160">
        <template #default="{ row }">{{ row.bizNo || '-' }}</template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
    </el-table>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      layout="total, sizes, prev, pager, next"
      :page-sizes="[10, 20, 50, 100]"
      @change="loadData"
    />
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import request from '../utils/request'

// 操作类型映射
const OP_TYPE_MAP = {
  IN: '入库',
  OUT: '出库',
  LOCK: '锁定',
  ADJUST: '盘点调整',
  LOSS: '报损'
}
const OP_TYPE_TAG = {
  IN: 'success',
  OUT: 'warning',
  LOCK: 'info',
  ADJUST: 'primary',
  LOSS: 'danger'
}

const loading = ref(false)
const list = ref([])
const total = ref(0)
const skus = ref([])
const dateRange = ref([])
const query = reactive({ skuId: null, opType: null, bizNo: '', page: 1, size: 10 })

async function loadData() {
  loading.value = true
  try {
    // GET /api/inventory/inventory/log/page -> 微服务 /inventory/log/page
    const res = await request.get('/inventory/inventory/log/page', {
      params: {
        skuId: query.skuId,
        opType: query.opType,
        bizNo: query.bizNo,
        beginDate: dateRange.value?.[0] || null,
        endDate: dateRange.value?.[1] || null,
        page: query.page,
        size: query.size
      }
    })
    list.value = res.data?.records || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

function resetQuery() {
  query.skuId = null
  query.opType = null
  query.bizNo = ''
  dateRange.value = []
  query.page = 1
  loadData()
}

onMounted(() => {
  loadData()
  request.get('/product/sku/list').then((res) => { skus.value = res.data || [] })
})
</script>

<style scoped>
.search-bar { margin-bottom: 4px; }
</style>
