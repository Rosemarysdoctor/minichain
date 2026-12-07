<template>
  <div class="page">
    <van-nav-bar title="扫码出库" left-arrow @click-left="router.back()" class="nav-bar" />

    <!-- 输入出库单号 -->
    <van-cell-group inset title="出库单">
      <van-field
        v-model="orderNo"
        placeholder="输入/扫描出库单号后回车"
        class="big-input"
        @keyup.enter="loadOrder"
      />
      <div style="padding: 10px 16px">
        <van-button size="small" type="primary" @click="loadOrder">加载出库单</van-button>
      </div>
    </van-cell-group>

    <!-- 拣货明细：扫码商品自动匹配批次（FEFO 由后端返回） -->
    <van-cell-group inset title="拣货明细" v-if="order.items?.length">
      <van-cell
        v-for="(item, i) in order.items"
        :key="i"
        :title="`${i + 1}. ${item.skuName}`"
        :label="`批次 ${item.batchNo || '-'} · 库位 ${item.locationCode || '-'} · 需拣 ${item.quantity}`"
      >
        <template #value>
          <van-tag :type="item.picked >= item.quantity ? 'success' : 'primary'" size="large">
            {{ item.picked || 0 }} / {{ item.quantity }}
          </van-tag>
        </template>
      </van-cell>
    </van-cell-group>

    <!-- 扫码商品条码，自动匹配拣货项 -->
    <van-cell-group inset v-if="order.items?.length">
      <van-field
        ref="barcodeRef"
        v-model="barcode"
        placeholder="扫描商品条码，自动匹配拣货项"
        class="big-input"
        @keyup.enter="onScan"
      />
    </van-cell-group>

    <!-- 底部确认大按钮 -->
    <div class="footer-bar" v-if="order.items?.length">
      <van-button type="primary" class="big-btn" :loading="submitting" @click="handleConfirm">
        确认出库（{{ totalProgress }}）
      </van-button>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import request from '../utils/request'

const router = useRouter()
const orderNo = ref('')
const order = ref({})
const barcode = ref('')
const barcodeRef = ref()
const submitting = ref(false)

onMounted(() => nextTick(() => barcodeRef.value?.focus()))

const totalProgress = computed(() => {
  const items = order.value.items || []
  const picked = items.reduce((s, i) => s + (i.picked || 0), 0)
  const total = items.reduce((s, i) => s + (i.quantity || 0), 0)
  return `${picked}/${total}`
})

// 加载出库单及拣货明细（含 FEFO 匹配的批次、库位）
async function loadOrder() {
  if (!orderNo.value.trim()) return showToast('请输入出库单号')
  // GET /api/inventory/outbound/{orderNo} -> 微服务 /outbound/{orderNo}
  const res = await request.get(`/inventory/outbound/${encodeURIComponent(orderNo.value.trim())}`)
  order.value = res.data || {}
  if (!order.value.items?.length) showToast('该单据无拣货明细')
}

// 扫码：自动匹配批次（FEFO 顺序由后端返回），逐项累加拣货进度
async function onScan() {
  const code = barcode.value.trim()
  if (!code) return
  barcode.value = ''
  const item = (order.value.items || []).find(
    (i) => i.barcode === code && (i.picked || 0) < i.quantity
  )
  if (!item) {
    showToast('未匹配到待拣货商品')
    return
  }
  item.picked = (item.picked || 0) + 1
  showToast(`已拣 ${item.picked}/${item.quantity}：${item.skuName}`)
}

async function handleConfirm() {
  const items = order.value.items || []
  const notDone = items.filter((i) => (i.picked || 0) < i.quantity)
  if (notDone.length) return showToast(`${notDone.length} 个商品未拣完`)
  submitting.value = true
  try {
    const orderId = order.value.id
    // 逐步拣货（后端 FEFO 分配 + 锁定库存）
    for (const i of items) {
      await request.post(`/inventory/outbound/${orderId}/pick`, {
        skuId: i.skuId,
        qty: i.picked || i.quantity
      })
    }
    // 复核发货（扣减库存）
    await request.post(`/inventory/outbound/${orderId}/ship`)
    showSuccessToast('出库成功')
    order.value = {}
    orderNo.value = ''
  } finally {
    submitting.value = false
  }
}
</script>
