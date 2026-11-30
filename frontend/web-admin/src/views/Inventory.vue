<template>
  <el-card shadow="never">
    <!-- 筛选栏 -->
    <el-form :inline="true" :model="query" class="search-bar">
      <el-form-item label="SKU">
        <el-select v-model="query.skuId" placeholder="选择 SKU" clearable filterable style="width: 220px">
          <el-option v-for="s in skus" :key="s.id" :label="s.name" :value="s.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="批次">
        <el-input v-model="query.batchNo" placeholder="批次号" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item label="库位">
        <el-input v-model="query.locationCode" placeholder="库位编码" clearable style="width: 160px" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="loadData">查询</el-button>
        <el-button type="warning" @click="openRecommend">库位分配推荐</el-button>
      </el-form-item>
    </el-form>

    <!-- 库存表格 -->
    <el-table v-loading="loading" :data="list" border stripe>
      <el-table-column prop="skuCode" label="SKU 编码" width="130" />
      <el-table-column prop="skuName" label="SKU 名称" min-width="150" />
      <el-table-column prop="batchNo" label="批次号" width="130" />
      <el-table-column label="生产日期" width="110" align="center">
        <template #default="{ row }">{{ row.productionDate || '-' }}</template>
      </el-table-column>
      <el-table-column label="到期日期" width="110" align="center">
        <template #default="{ row }">{{ row.expireDate || '-' }}</template>
      </el-table-column>
      <el-table-column prop="locationCode" label="库位" width="110" align="center" />
      <el-table-column prop="warehouseName" label="仓库" width="120" />
      <el-table-column prop="quantity" label="在库数量" width="100" align="right" />
      <el-table-column prop="lockedQuantity" label="锁定数量" width="100" align="right" />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.quantity > 0 ? 'success' : 'info'">{{ row.quantity > 0 ? '在库' : '空' }}</el-tag>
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

    <!-- 库位分配推荐弹窗 -->
    <el-dialog v-model="recommendVisible" title="库位分配推荐" width="560px">
      <el-form :inline="true">
        <el-form-item label="SKU">
          <el-select v-model="recommendQuery.skuId" placeholder="选择入库 SKU" filterable style="width: 240px">
            <el-option v-for="s in skus" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="数量">
          <el-input-number v-model="recommendQuery.quantity" :min="1" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="loadRecommend">查询推荐</el-button>
        </el-form-item>
      </el-form>
      <el-table v-loading="recommendLoading" :data="recommendList" border size="small">
        <el-table-column prop="locationCode" label="推荐库位" width="120" />
        <el-table-column prop="warehouseName" label="仓库" width="130" />
        <el-table-column prop="zoneType" label="区域类型" width="110" align="center" />
        <el-table-column prop="availableCapacity" label="可用容量" width="100" align="right" />
        <el-table-column prop="score" label="推荐评分" width="90" align="right" />
      </el-table>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const skus = ref([])
const query = reactive({ skuId: null, batchNo: '', locationCode: '', page: 1, size: 10 })

const recommendVisible = ref(false)
const recommendLoading = ref(false)
const recommendList = ref([])
const recommendQuery = reactive({ skuId: null, quantity: 1 })

async function loadData() {
  loading.value = true
  try {
    // GET /api/inventory/stock/page -> 微服务 /stock/page
    const res = await request.get('/inventory/stock/page', { params: query })
    list.value = res.data?.list || []
    total.value = res.data?.total || 0
  } finally {
    loading.value = false
  }
}

function openRecommend() {
  recommendVisible.value = true
}

// GET /api/inventory/locations/recommend -> 微服务 /locations/recommend
async function loadRecommend() {
  if (!recommendQuery.skuId) return ElMessage.warning('请选择 SKU')
  recommendLoading.value = true
  try {
    const res = await request.get('/inventory/locations/recommend', { params: recommendQuery })
    recommendList.value = res.data || []
  } finally {
    recommendLoading.value = false
  }
}

onMounted(async () => {
  loadData()
  request.get('/product/sku/list').then((res) => { skus.value = res.data || [] })
})
</script>

<style scoped>
.search-bar { margin-bottom: 4px; }
</style>
