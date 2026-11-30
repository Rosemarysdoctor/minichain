<template>
  <el-card shadow="never">
    <template #header>供货统计</template>
    <el-form :inline="true">
      <el-form-item label="统计周期">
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
    <!-- echarts 柱状图：供货量 / 金额 -->
    <div ref="chartRef" class="chart"></div>
  </el-card>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import request from '../utils/request'

const dateRange = ref([])
const chartRef = ref()
let chart = null

function render(data) {
  if (!chart) chart = echarts.init(chartRef.value)
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['供货量', '供货金额(元)'] },
    xAxis: { type: 'category', data: data.map((i) => i.skuName || i.skuCode), axisLabel: { rotate: 30 } },
    yAxis: [
      { type: 'value', name: '供货量' },
      { type: 'value', name: '金额(元)' }
    ],
    series: [
      { name: '供货量', type: 'bar', data: data.map((i) => i.quantity), itemStyle: { color: '#409EFF' } },
      { name: '供货金额(元)', type: 'bar', yAxisIndex: 1, data: data.map((i) => i.amount), itemStyle: { color: '#E6A23C' } }
    ]
  })
}

// GET /api/report/supply-stats -> 微服务 /supply-stats
async function loadData() {
  const res = await request.get('/report/supply-stats', {
    params: {
      beginDate: dateRange.value?.[0] || '',
      endDate: dateRange.value?.[1] || ''
    }
  })
  render(res.data || [])
}

watch(dateRange, loadData)

const handleResize = () => chart?.resize()
onMounted(() => {
  loadData()
  window.addEventListener('resize', handleResize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  chart?.dispose()
})
</script>

<style scoped>
.chart { height: 420px; }
</style>
