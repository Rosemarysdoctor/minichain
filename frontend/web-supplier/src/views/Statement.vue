<template>
  <el-card shadow="never">
    <template #header>对账单</template>
    <!-- 周期筛选 -->
    <el-form :inline="true" :model="query" class="search-bar">
      <el-form-item label="对账周期">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          style="width: 280px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="loadData">查询</el-button>
      </el-form-item>
    </el-form>

    <!-- 金额汇总 -->
    <el-row :gutter="16" style="margin-bottom: 16px">
      <el-col :span="8">
        <el-card shadow="hover"><el-statistic title="单据总数" :value="total" /></el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover"><el-statistic title="应付金额合计(元)" :value="summary.totalAmount" :precision="2" /></el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover"><el-statistic title="已结算金额(元)" :value="summary.settledAmount" :precision="2" /></el-card>
      </el-col>
    </el-row>

    <!-- 列表 -->
    <el-table v-loading="loading" :data="list" border stripe show-summary>
      <el-table-column prop="statementNo" label="对账单号" width="160" />
      <el-table-column prop="period" label="对账周期" width="200" />
      <el-table-column prop="orderCount" label="采购单数" width="100" align="right" />
      <el-table-column prop="totalAmount" label="应付金额(元)" width="130" align="right" />
      <el-table-column prop="settledAmount" label="已结算(元)" width="120" align="right" />
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.settled ? 'success' : 'warning'">{{ row.settled ? '已结算' : '待结算' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createdAt" label="生成时间" width="170" />
    </el-table>

    <el-pagination
      style="margin-top: 16px; justify-content: flex-end"
      v-model:current-page="query.page"
      v-model:page-size="query.size"
      :total="total"
      layout="total, prev, pager, next"
      @change="loadData"
    />
  </el-card>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import request from '../utils/request'

const loading = ref(false)
const list = ref([])
const total = ref(0)
const summary = ref({ totalAmount: 0, settledAmount: 0 })
const dateRange = ref([])
const query = reactive({ page: 1, size: 10 })

const beginDate = computed(() => dateRange.value?.[0] || '')
const endDate = computed(() => dateRange.value?.[1] || '')

async function loadData() {
  loading.value = true
  try {
    // GET /api/purchase/statement/page -> 微服务 /statement/page
    const res = await request.get('/purchase/statement/page', {
      params: { ...query, beginDate: beginDate.value, endDate: endDate.value }
    })
    list.value = res.data?.list || []
    total.value = res.data?.total || 0
    summary.value = res.data?.summary || {
      totalAmount: list.value.reduce((s, i) => s + (i.totalAmount || 0), 0),
      settledAmount: list.value.reduce((s, i) => s + (i.settledAmount || 0), 0)
    }
  } finally {
    loading.value = false
  }
}

watch(dateRange, () => { query.page = 1; loadData() })
onMounted(loadData)
</script>

<style scoped>
.search-bar { margin-bottom: 4px; }
</style>
