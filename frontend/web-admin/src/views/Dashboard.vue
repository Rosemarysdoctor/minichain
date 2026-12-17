<template>
  <div class="dashboard">
    <!-- 顶部统计卡片 -->
    <el-row :gutter="16">
      <el-col :span="8" v-for="card in statCards" :key="card.label">
        <el-card shadow="hover" class="stat-card" :class="{ clickable: card.link }" @click="card.link && $router.push(card.link)">
          <div class="stat-icon" :style="{ background: card.color }">
            <el-icon :size="24" color="#fff"><component :is="card.icon" /></el-icon>
          </div>
          <div>
            <div class="stat-value">{{ card.value }}</div>
            <div class="stat-label">{{ card.label }}</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 图表区 -->
    <el-row :gutter="16" style="margin-top: 16px">
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header>库存周转率趋势</template>
          <div ref="turnoverRef" class="chart"></div>
        </el-card>
      </el-col>
      <el-col :span="12">
        <el-card shadow="hover">
          <template #header>出入库趋势（近 7 天）</template>
          <div ref="trendRef" class="chart"></div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import request from '../utils/request'

// 顶部统计卡片
const dashboard = ref({ skuTotal: 0, stockTotal: 0, alertCount: 0, todayInbound: 0, todayOutbound: 0, pendingInbound: 0 })
const statCards = computed(() => [
  { label: 'SKU 总数', value: dashboard.value.skuTotal, icon: 'Goods', color: '#409EFF' },
  { label: '库存总量', value: dashboard.value.stockTotal, icon: 'Warehouse', color: '#67C23A' },
  { label: '今日入库', value: dashboard.value.todayInbound, icon: 'Download', color: '#909399' },
  { label: '今日出库', value: dashboard.value.todayOutbound, icon: 'Upload', color: '#F56C6C' },
  { label: '未处理预警', value: dashboard.value.alertCount, icon: 'Bell', color: '#E6A23C' },
  { label: '待收货', value: dashboard.value.pendingInbound, icon: 'Van', color: '#9C27B0', link: '/inbound-receipt' }
])

const turnoverRef = ref()
const trendRef = ref()
let turnoverChart = null
let trendChart = null

function renderTurnover(data) {
  turnoverChart = echarts.init(turnoverRef.value)
  turnoverChart.setOption({
    title: data && data.length ? undefined : { text: '暂无数据', left: 'center', top: 'middle', textStyle: { color: '#909399', fontSize: 14 } },
    tooltip: { trigger: 'axis' },
    xAxis: { type: 'category', data: (data || []).map((i) => i.date) },
    yAxis: { type: 'value', name: '周转率' },
    series: [
      {
        name: '库存周转率',
        type: 'line',
        smooth: true,
        areaStyle: { opacity: 0.15 },
        data: (data || []).map((i) => i.turnover ?? i.value)
      }
    ]
  })
}

function renderTrend(inbound, outbound) {
  trendChart = echarts.init(trendRef.value)
  const inboundArr = inbound || []
  const outboundArr = outbound || []
  const empty = !inboundArr.length && !outboundArr.length
  trendChart.setOption({
    title: empty ? { text: '暂无数据', left: 'center', top: 'middle', textStyle: { color: '#909399', fontSize: 14 } } : undefined,
    tooltip: { trigger: 'axis' },
    legend: { data: ['入库', '出库'] },
    xAxis: { type: 'category', data: inboundArr.map((i) => i.date) },
    yAxis: { type: 'value', name: '数量' },
    series: [
      { name: '入库', type: 'bar', data: inboundArr.map((i) => i.qty ?? i.count ?? i.value), itemStyle: { color: '#67C23A' } },
      { name: '出库', type: 'bar', data: outboundArr.map((i) => i.qty ?? i.count ?? i.value), itemStyle: { color: '#F56C6C' } }
    ]
  })
}

onMounted(async () => {
  // GET /api/report/dashboard：统计卡片
  request.get('/report/dashboard').then((res) => {
    dashboard.value = { ...dashboard.value, ...(res.data || {}) }
  })
  // 待收货数量（供应商入库申请）
  request.get('/purchase/inbound/pending').then((res) => {
    dashboard.value.pendingInbound = (res.data || []).length
  })
  // GET /api/report/turnover：库存周转率折线
  request.get('/report/turnover').then((res) => renderTurnover(res.data || []))
  // 出入库趋势双柱状
  Promise.all([
    request.get('/report/inbound-trend'),
    request.get('/report/outbound-trend')
  ]).then(([a, b]) => renderTrend(a.data || [], b.data || []))
})

window.addEventListener('resize', () => {
  turnoverChart?.resize()
  trendChart?.resize()
})

onBeforeUnmount(() => {
  turnoverChart?.dispose()
  trendChart?.dispose()
})
</script>

<style scoped>
.stat-card :deep(.el-card__body) { display: flex; align-items: center; gap: 14px; }
.stat-card.clickable { cursor: pointer; }
.stat-icon { width: 48px; height: 48px; border-radius: 10px; display: flex; align-items: center; justify-content: center; }
.stat-value { font-size: 22px; font-weight: bold; color: #303133; }
.stat-label { font-size: 13px; color: #909399; }
.chart { height: 320px; }
</style>
