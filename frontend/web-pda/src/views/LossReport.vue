<template>
  <div class="page">
    <van-nav-bar title="报损登记" left-arrow @click-left="router.back()" class="nav-bar" />

    <van-form @submit="handleSubmit">
      <!-- 扫码商品 -->
      <van-cell-group inset title="商品信息">
        <van-field
          ref="barcodeRef"
          v-model="barcode"
          label="商品条码"
          placeholder="扫描/输入商品条码后回车"
          class="big-input"
          @keyup.enter="onScan"
        />
        <van-cell v-if="scanResult" title="SKU" :value="scanResult.skuName" :label="`批次 ${scanResult.batchNo || '-'} · 在库 ${scanResult.quantity ?? '-'}`" />
      </van-cell-group>

      <!-- 报损类型：破损/过期/短少 -->
      <van-cell-group inset title="报损类型">
        <van-field name="lossType">
          <template #input>
            <van-radio-group v-model="form.lossType" direction="horizontal">
              <van-radio name="DAMAGED">破损</van-radio>
              <van-radio name="EXPIRED">过期</van-radio>
              <van-radio name="SHORTAGE">短少</van-radio>
            </van-radio-group>
          </template>
        </van-field>
      </van-cell-group>

      <van-cell-group inset title="数量与原因">
        <van-field
          v-model="form.quantity"
          type="digit"
          label="报损数量"
          class="big-input"
          :rules="[{ required: true, message: '请输入报损数量' }]"
        />
        <van-field
          v-model="form.reason"
          type="textarea"
          rows="3"
          label="报损原因"
          placeholder="请描述报损原因"
          :rules="[{ required: true, message: '请填写报损原因' }]"
        />
      </van-cell-group>

      <!-- 底部确认大按钮 -->
      <div class="footer-bar">
        <van-button type="danger" class="big-btn" native-type="submit" :loading="submitting">提交报损</van-button>
      </div>
    </van-form>
  </div>
</template>

<script setup>
import { nextTick, onMounted, reactive, ref } from 'vue'
import { showSuccessToast, showToast } from 'vant'
import request from '../utils/request'

const barcodeRef = ref()
const barcode = ref('')
const scanResult = ref(null)
const submitting = ref(false)
const form = reactive({ lossType: 'DAMAGED', quantity: 1, reason: '' })

onMounted(() => nextTick(() => barcodeRef.value?.focus()))

// 扫码识别商品及当前批次库存
async function onScan() {
  const code = barcode.value.trim()
  if (!code) return
  try {
    // GET /api/product/sku/by-barcode -> 微服务 /sku/by-barcode
    const res = await request.get('/product/sku/by-barcode', { params: { barcode: code } })
    scanResult.value = res.data || null
    if (!scanResult.value) showToast('未识别到商品')
  } finally {
    barcode.value = ''
  }
}

async function handleSubmit(values) {
  if (!scanResult.value) return showToast('请先扫码商品')
  submitting.value = true
  try {
    // POST /api/inventory/loss-report -> 微服务 /loss-report
    await request.post('/inventory/loss-report', {
      skuId: scanResult.value.skuId,
      batchNo: scanResult.value.batchNo,
      lossType: form.lossType,
      quantity: Number(form.quantity) || 1,
      reason: form.reason
    })
    showSuccessToast('报损登记成功')
    scanResult.value = null
    form.quantity = 1
    form.reason = ''
    barcodeRef.value?.focus()
  } finally {
    submitting.value = false
  }
}
</script>
