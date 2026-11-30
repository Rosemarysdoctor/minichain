<template>
  <div class="page">
    <van-nav-bar title="扫码入库" left-arrow @click-left="router.back()" class="nav-bar" />

    <!-- 大号输入框：模拟扫码枪 -->
    <!-- PDA 上由扫码枪自动填充条码并触发回车，浏览器调试用键盘 Enter 模拟 -->
    <div class="scan-area">
      <van-field
        ref="barcodeRef"
        v-model="barcode"
        placeholder="扫描/输入商品条码后回车"
        class="big-input"
        @keyup.enter="onScan"
      >
        <template #left-icon><span class="scan-icon">🔍</span></template>
      </van-field>
      <p class="scan-tip">提示：PDA 扫码枪会自动填充条码并回车触发</p>
    </div>

    <!-- 扫码识别的商品信息 -->
    <van-cell-group inset v-if="scanResult" title="商品信息">
      <van-cell title="SKU 名称" :value="scanResult.skuName" />
      <van-cell title="SKU 编码" :value="scanResult.skuCode" />
      <van-cell title="条码" :value="scanResult.barcode" />
      <van-cell title="批次号" :value="scanResult.batchNo || '无批次'" />
    </van-cell-group>

    <!-- 推荐库位：GET /api/inventory/locations/recommend -->
    <van-cell-group inset title="推荐库位" v-if="recommendList.length">
      <van-cell
        v-for="(loc, i) in recommendList"
        :key="loc.locationCode"
        :title="`${i + 1}. ${loc.locationCode}`"
        :label="`${loc.warehouseName || ''} ${loc.zoneType || ''}`"
        clickable
        @click="selectedLocation = loc.locationCode"
      >
        <template #value>
          <span :class="['loc-tag', { active: selectedLocation === loc.locationCode }]">
            {{ selectedLocation === loc.locationCode ? '已选' : '选择' }}
          </span>
        </template>
      </van-cell>
    </van-cell-group>

    <van-cell-group inset>
      <van-field v-model="quantity" type="digit" label="入库数量" class="big-input" />
    </van-cell-group>

    <!-- 底部确认大按钮 -->
    <div class="footer-bar">
      <van-button type="primary" class="big-btn" :loading="submitting" @click="handleConfirm">确认入库</van-button>
    </div>
  </div>
</template>

<script setup>
import { nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import request from '../utils/request'

const router = useRouter()
const barcodeRef = ref()
const barcode = ref('')
const scanResult = ref(null)
const recommendList = ref([])
const selectedLocation = ref('')
const quantity = ref(1)
const submitting = ref(false)

// 进入页面自动聚焦输入框，方便扫码枪连续作业
onMounted(() => {
  nextTick(() => barcodeRef.value?.focus())
})

// 扫码：enter 触发。浏览器调试可手输条码回车
async function onScan() {
  const code = barcode.value.trim()
  if (!code) return
  try {
    // GET /api/product/sku/by-barcode -> 微服务 /sku/by-barcode
    const res = await request.get('/product/sku/by-barcode', { params: { barcode: code } })
    scanResult.value = res.data || null
    if (!scanResult.value) {
      showToast('未识别到商品')
      return
    }
    barcode.value = ''
    await loadRecommend()
  } catch {
    barcode.value = ''
  }
}

// 显示推荐库位
async function loadRecommend() {
  // GET /api/inventory/locations/recommend -> 微服务 /locations/recommend
  const res = await request.get('/inventory/locations/recommend', {
    params: { skuId: scanResult.value.skuId, quantity: quantity.value || 1 }
  })
  recommendList.value = res.data || []
  selectedLocation.value = recommendList.value[0]?.locationCode || ''
}

async function handleConfirm() {
  if (!scanResult.value) return showToast('请先扫码商品')
  if (!selectedLocation.value) return showToast('请选择库位')
  submitting.value = true
  try {
    // POST /api/inventory/inbound -> 微服务 /inbound
    await request.post('/inventory/inbound', {
      skuId: scanResult.value.skuId,
      batchNo: scanResult.value.batchNo,
      locationCode: selectedLocation.value,
      quantity: Number(quantity.value) || 1
    })
    showSuccessToast('入库成功')
    // 重置，准备下一件
    scanResult.value = null
    recommendList.value = []
    quantity.value = 1
    barcodeRef.value?.focus()
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.scan-area { margin: 12px 0 4px; }
.scan-icon { font-size: 24px; }
.scan-tip { text-align: center; font-size: 12px; color: #969799; margin-top: 8px; }
.loc-tag { font-size: 13px; color: #1989fa; }
.loc-tag.active { color: #07c160; font-weight: bold; }
</style>
