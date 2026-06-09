<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { mockShops, mockVouchers } from '@/mock/data'
import { formatMoney } from '@/utils/format'

const list = ref([...mockVouchers])
const query = reactive({ keyword: '', shopId: '' as '' | number, status: '' as '' | number })
const visible = ref(false)
const form = reactive({ id: 0, shopId: 1, title: '', subTitle: '', rules: '', payValue: 0, actualValue: 0, type: 0, status: 1 })
const filtered = computed(() => list.value.filter((item) =>
  (!query.keyword || item.title.includes(query.keyword))
  && (query.shopId === '' || item.shopId === query.shopId)
  && (query.status === '' || item.status === query.status),
))

function open(row?: typeof mockVouchers[number]) {
  Object.assign(form, row || { id: 0, shopId: 1, title: '', subTitle: '', rules: '', payValue: 0, actualValue: 0, type: 0, status: 1 })
  visible.value = true
}
function save() {
  if (!form.title) return ElMessage.warning('请输入优惠券标题')
  const shop = mockShops.find((item) => item.id === form.shopId)!
  const value = { ...form, id: form.id || Date.now(), shopName: shop.name, createTime: '2026-06-09 12:00:00' }
  if (form.id) Object.assign(list.value.find((item) => item.id === form.id)!, value)
  else list.value.unshift(value)
  visible.value = false
  ElMessage.success('保存成功')
}
</script>

<template>
  <div>
    <h1 class="page-title">优惠券管理</h1>
    <SearchForm>
      <el-form-item label="名称"><el-input v-model="query.keyword" clearable placeholder="优惠券名称" /></el-form-item>
      <el-form-item label="商户"><el-select v-model="query.shopId" clearable placeholder="全部商户" style="width:170px"><el-option v-for="item in mockShops" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:130px"><el-option label="启用" :value="1" /><el-option label="禁用" :value="0" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search">查询</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="优惠券列表" add-text="新增优惠券" @add="open()" />
      <el-table :data="filtered" stripe>
        <el-table-column prop="title" label="优惠券" min-width="170" />
        <el-table-column prop="shopName" label="适用商户" min-width="150" />
        <el-table-column label="类型" width="90"><template #default="{ row }"><el-tag :type="row.type ? 'danger' : 'primary'">{{ row.type ? '秒杀券' : '普通券' }}</el-tag></template></el-table-column>
        <el-table-column label="优惠金额" width="110"><template #default="{ row }">{{ formatMoney((row.actualValue-row.payValue)/100) }}</template></el-table-column>
        <el-table-column label="售价" width="100"><template #default="{ row }">{{ formatMoney(row.payValue/100) }}</template></el-table-column>
        <el-table-column label="状态" width="90"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="170"><template #default="{ row }"><el-button link type="primary" @click="open(row)">编辑</el-button><el-button link type="warning" @click="row.status=row.status?0:1">{{ row.status ? '禁用' : '启用' }}</el-button><el-button link type="danger" @click="list=list.filter(item=>item.id!==row.id)">删除</el-button></template></el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="visible" :title="form.id ? '编辑优惠券' : '新增优惠券'" width="620px">
      <el-form label-width="100px">
        <el-form-item label="适用商户"><el-select v-model="form.shopId" style="width:100%"><el-option v-for="item in mockShops" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="券标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="副标题"><el-input v-model="form.subTitle" /></el-form-item>
        <el-form-item label="使用规则"><el-input v-model="form.rules" type="textarea" /></el-form-item>
        <el-row><el-col :span="12"><el-form-item label="原价（分）"><el-input-number v-model="form.actualValue" :min="0" /></el-form-item></el-col><el-col :span="12"><el-form-item label="售价（分）"><el-input-number v-model="form.payValue" :min="0" /></el-form-item></el-col></el-row>
      </el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
