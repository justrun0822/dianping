<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteShop, getShopPage, updateShopStatus } from '@/api/shop'
import { getShopTypeList } from '@/api/shopType'
import type { ShopItem, ShopTypeItem } from '@/types/shop'

const router = useRouter()
const shops = ref<ShopItem[]>([])
const shopTypes = ref<ShopTypeItem[]>([])
const loading = ref(false)
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const query = reactive({ keyword: '', typeId: '' as '' | number, status: '' as '' | number })

async function loadData() {
  loading.value = true
  try {
    const res = await getShopPage({
      current: page.value,
      size: pageSize.value,
      keyword: query.keyword.trim() || undefined,
      typeId: query.typeId === '' ? undefined : query.typeId,
      status: query.status === '' ? undefined : query.status,
    })
    shops.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadData()
}

function reset() {
  query.keyword = ''
  query.typeId = ''
  query.status = ''
  page.value = 1
  loadData()
}

async function toggleStatus(row: ShopItem) {
  const nextStatus = row.status ? 0 : 1
  await updateShopStatus(row.id, nextStatus)
  row.status = nextStatus
  ElMessage.success(nextStatus ? '商户已上架' : '商户已下架')
}

async function remove(row: ShopItem) {
  try {
    await ElMessageBox.confirm(`确认删除商户“${row.name}”吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteShop(row.id)
  ElMessage.success('删除成功')
  loadData()
}

onMounted(async () => {
  shopTypes.value = await getShopTypeList()
  await loadData()
})
</script>

<template>
  <div>
    <h1 class="page-title">商户管理</h1>
    <SearchForm>
      <el-form-item label="商户"><el-input v-model="query.keyword" clearable placeholder="名称 / 地址" @keyup.enter="search" /></el-form-item>
      <el-form-item label="分类"><el-select v-model="query.typeId" clearable placeholder="全部分类" style="width:140px"><el-option v-for="item in shopTypes" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:130px"><el-option label="营业中" :value="1" /><el-option label="已下架" :value="0" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search" @click="search">查询</el-button><el-button @click="reset">重置</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="商户列表" add-text="新增商户" @add="router.push('/shop/edit')" @refresh="loadData" />
      <el-table v-loading="loading" :data="shops" stripe>
        <el-table-column label="商户信息" min-width="260">
          <template #default="{ row }">
            <div style="display:flex;align-items:center;gap:12px">
              <img v-if="row.images" :src="row.images.split(',')[0]" class="shop-thumb">
              <div><strong>{{ row.name }}</strong><div style="color:#8a94a6;margin-top:5px">{{ row.address }}</div></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="typeName" label="分类" width="100" />
        <el-table-column prop="score" label="评分" width="80" />
        <el-table-column label="人均" width="90"><template #default="{ row }">¥{{ row.avgPrice || 0 }}</template></el-table-column>
        <el-table-column prop="sold" label="销量" width="90" />
        <el-table-column label="状态" width="90"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push(`/shop/edit/${row.id}`)">编辑</el-button>
            <el-button link type="warning" @click="toggleStatus(row)">{{ row.status ? '下架' : '上架' }}</el-button>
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
  </div>
</template>
