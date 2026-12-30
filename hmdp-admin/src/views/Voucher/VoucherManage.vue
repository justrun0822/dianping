<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getShopPage } from '@/api/shop'
import { deleteVoucher, getVoucherPage, saveVoucher, updateVoucherStatus } from '@/api/voucher'
import type { ShopItem } from '@/types/shop'
import type { VoucherItem } from '@/types/voucher'
import { formatMoney } from '@/utils/format'

const list = ref<VoucherItem[]>([])
const shops = ref<ShopItem[]>([])
const loading = ref(false)
const saving = ref(false)
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const query = reactive({ keyword: '', shopId: '' as '' | number, status: '' as '' | number })
const visible = ref(false)
const form = reactive({
  id: undefined as number | undefined,
  shopId: 1,
  title: '',
  subTitle: '',
  rules: '',
  payValue: 100,
  actualValue: 1000,
  type: 0,
  status: 1,
})

async function loadData() {
  loading.value = true
  try {
    const res = await getVoucherPage({
      current: page.value,
      size: pageSize.value,
      keyword: query.keyword.trim() || undefined,
      shopId: query.shopId === '' ? undefined : query.shopId,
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

function open(row?: VoucherItem) {
  Object.assign(
    form,
    row
      ? {
          id: row.id,
          shopId: row.shopId,
          title: row.title,
          subTitle: row.subTitle || '',
          rules: row.rules || '',
          payValue: row.payValue,
          actualValue: row.actualValue,
          type: row.type,
          status: row.status,
        }
      : {
          id: undefined,
          shopId: shops.value[0]?.id || 1,
          title: '',
          subTitle: '',
          rules: '',
          payValue: 100,
          actualValue: 1000,
          type: 0,
          status: 1,
        },
  )
  visible.value = true
}

async function save() {
  if (!form.title.trim()) return ElMessage.warning('请输入优惠券标题')
  if (form.payValue > form.actualValue) return ElMessage.warning('售价不能高于原价')
  saving.value = true
  try {
    await saveVoucher({ ...form })
    visible.value = false
    ElMessage.success('保存成功')
    await loadData()
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row: VoucherItem) {
  const nextStatus = row.status ? 0 : 1
  await updateVoucherStatus(row.id, nextStatus)
  row.status = nextStatus
  ElMessage.success(nextStatus ? '优惠券已启用' : '优惠券已禁用')
}

async function remove(row: VoucherItem) {
  try {
    await ElMessageBox.confirm(`确认删除优惠券“${row.title}”吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteVoucher(row.id)
  ElMessage.success('删除成功')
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
    <h1 class="page-title">优惠券管理</h1>
    <SearchForm>
      <el-form-item label="名称"><el-input v-model="query.keyword" clearable placeholder="优惠券名称" @keyup.enter="search" /></el-form-item>
      <el-form-item label="商户"><el-select v-model="query.shopId" clearable placeholder="全部商户" style="width:170px"><el-option v-for="item in shops" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:130px"><el-option label="启用" :value="1" /><el-option label="禁用" :value="0" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search" @click="search">查询</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="优惠券列表" add-text="新增优惠券" @add="open()" @refresh="loadData" />
      <el-table v-loading="loading" :data="list" stripe>
        <el-table-column prop="title" label="优惠券" min-width="170" />
        <el-table-column prop="shopName" label="适用商户" min-width="150" />
        <el-table-column label="类型" width="90"><template #default="{ row }"><el-tag :type="row.type ? 'danger' : 'primary'">{{ row.type ? '秒杀券' : '普通券' }}</el-tag></template></el-table-column>
        <el-table-column label="优惠金额" width="110"><template #default="{ row }">{{ formatMoney((row.actualValue - row.payValue) / 100) }}</template></el-table-column>
        <el-table-column label="售价" width="100"><template #default="{ row }">{{ formatMoney(row.payValue / 100) }}</template></el-table-column>
        <el-table-column label="状态" width="90"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="180">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">编辑</el-button>
            <el-button link type="warning" @click="toggleStatus(row)">{{ row.status ? '禁用' : '启用' }}</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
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
    <el-dialog v-model="visible" :title="form.id ? '编辑优惠券' : '新增优惠券'" width="620px">
      <el-form label-width="100px">
        <el-form-item label="适用商户" required><el-select v-model="form.shopId" style="width:100%"><el-option v-for="item in shops" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="券标题" required><el-input v-model="form.title" maxlength="255" /></el-form-item>
        <el-form-item label="副标题"><el-input v-model="form.subTitle" maxlength="255" /></el-form-item>
        <el-form-item label="使用规则"><el-input v-model="form.rules" type="textarea" maxlength="1024" /></el-form-item>
        <el-row>
          <el-col :span="12"><el-form-item label="原价（分）"><el-input-number v-model="form.actualValue" :min="1" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="售价（分）"><el-input-number v-model="form.payValue" :min="1" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
