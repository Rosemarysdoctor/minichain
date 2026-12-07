<template>
  <el-card shadow="never">
    <template #header>入库申请</template>
    <el-form ref="formRef" :model="form" :rules="rules" label-width="120px" style="max-width: 560px">
      <el-form-item label="商品 SKU" prop="skuId">
        <el-select v-model="form.skuId" placeholder="选择商品 SKU" filterable style="width: 100%">
          <el-option v-for="s in skus" :key="s.id" :label="`${s.name}（${s.skuCode || s.barcode || s.id}）`" :value="s.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="数量" prop="quantity">
        <el-input-number v-model="form.quantity" :min="1" style="width: 100%" />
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
const form = reactive({ skuId: null, quantity: 1, expectedDate: '', remark: '' })
const rules = {
  skuId: [{ required: true, message: '请选择商品 SKU', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入数量', trigger: 'change' }],
  expectedDate: [{ required: true, message: '请选择预计到货时间', trigger: 'change' }]
}

async function handleSubmit() {
  await formRef.value.validate()
  submitting.value = true
  try {
    // POST /api/purchase/inbound-apply -> 微服务 /inbound-apply
    await request.post('/purchase/inbound-apply', form)
    ElMessage.success('入库申请已提交，等待仓库确认')
    form.skuId = null
    form.quantity = 1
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
})
</script>
