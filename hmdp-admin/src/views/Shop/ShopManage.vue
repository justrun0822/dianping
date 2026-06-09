<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { mockShopTypes, mockShops } from '@/mock/data'

const router = useRouter()
const shops = ref([...mockShops])
const query = reactive({ keyword: '', typeId: '' as '' | number, status: '' as '' | number })
const filtered = computed(() => shops.value.filter((item) =>
  (!query.keyword || item.name.includes(query.keyword) || item.address.includes(query.keyword))
  && (query.typeId === '' || item.typeId === query.typeId)
  && (query.status === '' || item.status === query.status),
))

async function remove(row: typeof mockShops[number]) {
  await ElMessageBox.confirm(`确认删除商户“${row.name}”吗？`, '删除确认', { type: 'warning' })
  shops.value = shops.value.filter((item) => item.id !== row.id)
  ElMessage.success('删除成功')
}
</script>

<template>
  <div>
    <h1 class="page-title">商户管理</h1>
    <SearchForm>
      <el-form-item label="商户"><el-input v-model="query.keyword" clearable placeholder="名称 / 地址" /></el-form-item>
      <el-form-item label="分类"><el-select v-model="query.typeId" clearable placeholder="全部分类" style="width:140px"><el-option v-for="item in mockShopTypes" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:130px"><el-option label="营业中" :value="1" /><el-option label="已下架" :value="0" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search">查询</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="商户列表" add-text="新增商户" @add="router.push('/shop/edit')" />
      <el-table :data="filtered" stripe>
        <el-table-column label="商户信息" min-width="240">
          <template #default="{ row }"><div style="display:flex;align-items:center;gap:12px"><img :src="row.images" class="shop-thumb"><div><strong>{{ row.name }}</strong><div style="color:#8a94a6;margin-top:5px">{{ row.address }}</div></div></div></template>
        </el-table-column>
        <el-table-column prop="typeName" label="分类" width="90" />
        <el-table-column prop="score" label="评分" width="80" />
        <el-table-column label="人均" width="90"><template #default="{ row }">¥{{ row.avgPrice }}</template></el-table-column>
        <el-table-column prop="sold" label="销量" width="90" />
        <el-table-column label="状态" width="90"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }"><el-button link type="primary" @click="router.push(`/shop/edit/${row.id}`)">编辑</el-button><el-button link type="warning" @click="row.status = row.status ? 0 : 1">{{ row.status ? '下架' : '上架' }}</el-button><el-button link type="danger" @click="remove(row)">删除</el-button></template>
        </el-table-column>
      </el-table>
      <el-pagination class="pagination" background layout="total, prev, pager, next" :total="filtered.length" />
    </el-card>
  </div>
</template>
