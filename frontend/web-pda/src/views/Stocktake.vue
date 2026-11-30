<template>
  <div class="page">
    <van-nav-bar title="库存盘点" left-arrow @click-left="router.back()" class="nav-bar" />

    <!-- 盘点任务列表 -->
    <van-cell-group inset title="盘点任务" v-if="!currentTask">
      <van-cell
        v-for="task in tasks"
        :key="task.id"
        :title="task.taskNo"
        :label="`仓库：${task.warehouseName} · 创建：${task.createdAt}`"
        clickable
        is-link
        @click="openTask(task)"
      >
        <template #value>
          <van-tag :type="task.status === 'IN_PROGRESS' ? 'primary' : 'success'">
            {{ task.status === 'IN_PROGRESS' ? '进行中' : '已完成' }}
          </van-tag>
        </template>
      </van-cell>
      <van-empty v-if="!tasks.length" description="暂无盘点任务" />
    </van-cell-group>

    <!-- 盘点录入 -->
    <template v-else>
      <van-nav-bar :title="`盘点：${currentTask.taskNo}`" left-arrow @click-left="currentTask = null" />
      <van-cell-group inset>
        <van-cell
          v-for="(item, i) in currentTask.items"
          :key="i"
          :title="item.skuName"
          :label="`库位 ${item.locationCode} · 系统数量 ${item.systemQuantity}`"
        >
          <template #value>
            <van-stepper
              v-model="item.actualQuantity"
              :min="0"
              integer
              input-width="60px"
              button-size="28px"
            />
          </template>
        </van-cell>
      </van-cell-group>

      <!-- 差异汇总：自动算差异 -->
      <van-cell-group inset title="差异汇总">
        <van-cell
          v-for="d in diffList"
          :key="d.skuName"
          :title="d.skuName"
          :value="d.diffText"
        >
          <template #value>
            <van-tag :type="d.diff === 0 ? 'success' : d.diff > 0 ? 'primary' : 'danger'">{{ d.diffText }}</van-tag>
          </template>
        </van-cell>
      </van-cell-group>

      <!-- 底部确认大按钮 -->
      <div class="footer-bar">
        <van-button type="primary" class="big-btn" :loading="submitting" @click="handleSubmit">提交盘点结果</van-button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { showSuccessToast, showToast } from 'vant'
import request from '../utils/request'

const tasks = ref([])
const currentTask = ref(null)
const submitting = ref(false)

// 盘点任务列表：GET /api/inventory/stocktake/tasks -> 微服务 /stocktake/tasks
async function loadTasks() {
  const res = await request.get('/inventory/stocktake/tasks')
  tasks.value = res.data || []
}

// 打开任务，加载明细（含系统数量），实盘数量默认等于系统数量
async function openTask(task) {
  // GET /api/inventory/stocktake/tasks/{id} -> 微服务 /stocktake/tasks/{id}
  const res = await request.get(`/inventory/stocktake/tasks/${task.id}`)
  const detail = res.data || {}
  detail.items = (detail.items || []).map((i) => ({ ...i, actualQuantity: i.systemQuantity }))
  currentTask.value = detail
}

// 自动算差异
const diffList = computed(() =>
  (currentTask.value?.items || []).map((i) => {
    const diff = (i.actualQuantity ?? 0) - (i.systemQuantity ?? 0)
    return {
      skuName: i.skuName,
      diff,
      diffText: diff === 0 ? '无差异' : diff > 0 ? `盘盈 +${diff}` : `盘亏 ${diff}`
    }
  })
)

async function handleSubmit() {
  submitting.value = true
  try {
    // POST /api/inventory/stocktake/submit -> 微服务 /stocktake/submit
    await request.post('/inventory/stocktake/submit', {
      taskId: currentTask.value.id,
      items: currentTask.value.items.map((i) => ({
        skuId: i.skuId,
        locationCode: i.locationCode,
        systemQuantity: i.systemQuantity,
        actualQuantity: i.actualQuantity
      }))
    })
    showSuccessToast('盘点结果已提交')
    currentTask.value = null
    loadTasks()
  } catch {
    showToast('提交失败，请重试')
  } finally {
    submitting.value = false
  }
}

onMounted(loadTasks)
</script>
