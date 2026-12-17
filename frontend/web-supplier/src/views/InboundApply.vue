<template>
  <el-card shadow="never">
    <template #header>入库申请</template>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="120px" style="max-width: 640px">
      <el-form-item label="关联采购单">
        <el-select
          v-model="form.purchaseOrderId"
          placeholder="选择要入库的采购单（可选）"
          clearable
          filterable
          style="width: 100%"
          @change="handleOrderChange"
        >
          <el-option
            v-for="o in orders"
            :key="o.id"
            :label="`${o.orderNo}（金额 ¥${Number(o.totalAmount || 0).toFixed(2)}）`"
            :value="o.id"
          />
        </el-select>
      </el-form-item>

      <el-form-item label="商品明细" prop="items">
        <div style="width: 100%">
          <div
            v-for="(it, idx) in form.items"
            :key="idx"
            style="display: flex; gap: 8px; align-items: center; margin-bottom: 8px"
          >
            <el-select
              v-model="it.skuId"
              placeholder="选择 SKU"
              filterable
              style="flex: 1"
            >
              <el-option
                v-for="s in skus"
                :key="s.id"
                :label="`${s.name}（${s.skuCode || s.barcode || s.id}）`"
                :value="s.id"
              />
            </el-select>
            <el-input-number v-model="it.qty" :min="1" style="width: 130px" />
            <el-button
              v-if="form.items.length > 1"
              type="danger"
              text
              @click="removeItem(idx)"
            >删除</el-button>
          </div>
          <el-button size="small" text type="primary" @click="addItem">+ 添加商品</el-button>
        </div>
      </el-form-item>

      <el-form-item label="预计到货时间" prop="expectedDate">
        <el-date-picker
          v-model="form.expectedDate"
          type="datetime"
          placeholder="选择预计到货时间"
          format="YYYY-MM-DD HH:mm"
          value-format="YYYY-MM-DD HH:mm:ss"
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item label="备注">
        <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="其他说明（可选）" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" size="large" :loading="submitting" @click="handleSubmit">提交入库申请</el-button>
      </el-form-item>
    </el-form>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '../utils/request'

const formRef = ref()
const submitting = ref(false)
const skus = ref([])
const orders = ref([])
const form = reactive({
  purchaseOrderId: null,
  items: [{ skuId: null, qty: 1 }],
  expectedDate: '',
  remark: ''
})

const rules = {
  items: [
    {
      validator: (_r, _v, cb) => {
        if (!form.items.length) return cb(new Error('请至少添加一个商品'))
        if (form.items.some((i) => !i.skuId)) return cb(new Error('请为每个商品选择 SKU'))
        if (form.items.some((i) => !i.qty || i.qty <= 0)) return cb(new Error('数量需大于 0'))
        cb()
      },
      trigger: 'change'
    }
  ],
  expectedDate: [{ required: true, message: '请选择预计到货时间', trigger: 'change' }]
}

function addItem() {
  form.items.push({ skuId: null, qty: 1 })
}

function removeItem(idx) {
  form.items.splice(idx, 1)
}

// 选中采购单后，自动带出该采购单的明细（SKU + 剩余可入库数量）
function handleOrderChange(orderId) {
  const po = orders.value.find((o) => o.id === orderId)
  if (!po) return
  const items = (po.items || []).map((it) => ({
    skuId: it.skuId,
    qty: it.remainingQty != null ? it.remainingQty : (it.qty || 1)
  }))
  form.items = items.length ? items : [{ skuId: null, qty: 1 }]
}

async function handleSubmit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    // POST /api/purchase/inbound-apply -> 微服务 /inbound-apply
    // 后端期望 items: [{ skuId, qty }]
    const payload = {
      purchaseOrderId: form.purchaseOrderId,
      remark: form.remark,
      items: form.items.map((i) => ({ skuId: i.skuId, qty: i.qty }))
    }
    await request.post('/purchase/inbound-apply', payload)
    ElMessage.success('入库申请已提交，等待商户确认收货')
    form.purchaseOrderId = null
    form.items = [{ skuId: null, qty: 1 }]
    form.expectedDate = ''
    form.remark = ''
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  // GET /api/product/sku/list
  const res = await request.get('/product/sku/list')
  skus.value = res.data || []
  // GET /api/purchase/supplier/orders -> 供应商待送货采购单（含明细）
  request.get('/purchase/supplier/orders').then((r) => { orders.value = r.data || [] })
})
</script>
