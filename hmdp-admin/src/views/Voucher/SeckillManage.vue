<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getShopPage } from '@/api/shop'
import { closeSeckill, getSeckillPage, saveSeckill } from '@/api/voucher'
import type { ShopItem } from '@/types/shop'
import type { SeckillItem } from '@/types/voucher'

const list = ref<SeckillItem[]>([])
const shops = ref<ShopItem[]>([])
const loading = ref(false)
const saving = ref(false)
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const query = reactive({ keyword: '', status: '' as '' | number })
const visible = ref(false)
const form = reactive({
  voucherId: undefined as number | undefined,
  shopId: 1,
  title: '',
  payValue: 100,
  actualValue: 1000,
  stock: 100,
  beginTime: '',
  endTime: '',
  status: 1,
})

async function loadData() {
  loading.value = true
  try {
    const res = await getSeckillPage({
      current: page.value,
      size: pageSize.value,
      keyword: query.keyword.trim() || undefined,
      status: query.status === '' ? undefined : query.status,
    })
    list.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadData()
}

function open(row?: SeckillItem) {
  Object.assign(
    form,
    row
      ? {
          voucherId: row.voucherId,
          shopId: row.shopId || shops.value[0]?.id || 1,
          title: row.title,
          payValue: row.payValue || 100,
          actualValue: row.actualValue || 1000,
          stock: row.stock,
          beginTime: row.beginTime,
          endTime: row.endTime,
          status: row.status === 0 ? 0 : 1,
        }
      : {
          voucherId: undefined,
          shopId: shops.value[0]?.id || 1,
          title: '',
          payValue: 100,
          actualValue: 1000,
          stock: 100,
          beginTime: '',
          endTime: '',
          status: 1,
        },
  )
  visible.value = true
}

async function save() {
  if (!form.title.trim() || !form.beginTime || !form.endTime) {
    return ElMessage.warning('请完整填写活动名称和起止时间')
  }
  if (Date.parse(form.endTime.replace(' ', 'T')) <= Date.parse(form.beginTime.replace(' ', 'T'))) {
    return ElMessage.warning('结束时间必须晚于开始时间')
  }
  if (form.payValue > form.actualValue) {
    return ElMessage.warning('秒杀价不能高于原价')
  }
  saving.value = true
  try {
    await saveSeckill({ ...form })
    visible.value = false
    ElMessage.success(form.status === 1
      ? '秒杀活动保存成功，Redis 库存与时间窗口已同步'
      : '秒杀活动已保存为关闭状态')
    await loadData()
  } finally {
    saving.value = false
  }
}

async function endActivity(row: SeckillItem) {
  try {
    await ElMessageBox.confirm(`确认立即结束秒杀活动“${row.title}”吗？`, '操作确认', { type: 'warning' })
  } catch {
    return
  }
  await closeSeckill(row.voucherId)
  ElMessage.success('秒杀活动已结束')
  await loadData()
}

onMounted(async () => {
  const shopRes = await getShopPage({ current: 1, size: 100 })
  shops.value = shopRes.records
  await loadData()
})
</script>

<template>
  <div>
    <h1 class="page-title">秒杀券管理</h1>
    <SearchForm>
      <el-form-item label="活动"><el-input v-model="query.keyword" clearable placeholder="秒杀券名称 / 商户" @keyup.enter="search" /></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:130px"><el-option label="进行中" :value="1" /><el-option label="已结束" :value="2" /><el-option label="已关闭" :value="0" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search" @click="search">查询</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="秒杀活动" add-text="创建秒杀" @add="open()" @refresh="loadData" />
      <el-table v-loading="loading" :data="list">
        <el-table-column prop="voucherId" label="券ID" width="90" />
        <el-table-column prop="title" label="活动名称" min-width="180" />
        <el-table-column prop="shopName" label="商户" min-width="150" />
        <el-table-column label="库存" width="130"><template #default="{ row }"><el-progress :percentage="Math.min(row.stock, 100)" :stroke-width="8" :show-text="false" /><span>{{ row.stock }} 份</span></template></el-table-column>
        <el-table-column prop="beginTime" label="开始时间" width="180" />
        <el-table-column prop="endTime" label="结束时间" width="180" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status===1?'success':row.status===2?'info':'danger'">{{ row.status===1?'进行中':row.status===2?'已结束':'已关闭' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">编辑</el-button>
            <el-button link type="danger" :disabled="row.status===0" @click="endActivity(row)">结束活动</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        class="pagination"
        background
        layout="total, sizes, prev, pager, next"
        :total="total"
        @current-change="loadData"
        @size-change="search"
      />
    </el-card>
    <el-dialog v-model="visible" :title="form.voucherId ? '编辑秒杀活动' : '创建秒杀活动'" width="600px">
      <el-form label-width="100px">
        <el-form-item label="活动名称" required><el-input v-model="form.title" maxlength="255" /></el-form-item>
        <el-form-item label="适用商户" required><el-select v-model="form.shopId" style="width:100%"><el-option v-for="item in shops" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
        <el-row>
          <el-col :span="12"><el-form-item label="原价（分）"><el-input-number v-model="form.actualValue" :min="1" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="秒杀价（分）"><el-input-number v-model="form.payValue" :min="1" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="秒杀库存" required><el-input-number v-model="form.stock" :min="0" /></el-form-item>
        <el-form-item label="开始时间" required><el-date-picker v-model="form.beginTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item>
        <el-form-item label="结束时间" required><el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item>
        <el-form-item label="活动状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="关闭" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存活动</el-button></template>
    </el-dialog>
  </div>
</template>
