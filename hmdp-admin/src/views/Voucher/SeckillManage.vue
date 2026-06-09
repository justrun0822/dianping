<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { mockSeckillVouchers, mockShops } from '@/mock/data'

const list = ref([...mockSeckillVouchers])
const query = reactive({ keyword: '', status: '' as '' | number })
const visible = ref(false)
const form = reactive({ voucherId: 0, title: '', shopName: mockShops[0].name, stock: 100, beginTime: '', endTime: '', status: 1 })
const filtered = computed(() => list.value.filter((item) => (!query.keyword || item.title.includes(query.keyword)) && (query.status === '' || item.status === query.status)))
function open(row?: typeof mockSeckillVouchers[number]) {
  Object.assign(form, row || { voucherId: 0, title: '', shopName: mockShops[0].name, stock: 100, beginTime: '', endTime: '', status: 1 })
  visible.value = true
}
function save() {
  if (!form.title || !form.beginTime || !form.endTime) return ElMessage.warning('请完整填写活动信息')
  if (form.voucherId) Object.assign(list.value.find((item) => item.voucherId === form.voucherId)!, form)
  else list.value.unshift({ ...form, voucherId: Date.now() })
  visible.value = false
  ElMessage.success('秒杀活动保存成功')
}
</script>

<template>
  <div>
    <h1 class="page-title">秒杀券管理</h1>
    <SearchForm>
      <el-form-item label="活动"><el-input v-model="query.keyword" clearable placeholder="秒杀券名称" /></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:130px"><el-option label="进行中" :value="1" /><el-option label="已结束" :value="2" /><el-option label="已关闭" :value="0" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search">查询</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="秒杀活动" add-text="创建秒杀" @add="open()" />
      <el-table :data="filtered">
        <el-table-column prop="voucherId" label="券ID" width="90" />
        <el-table-column prop="title" label="活动名称" min-width="180" />
        <el-table-column prop="shopName" label="商户" min-width="150" />
        <el-table-column label="库存" width="130"><template #default="{ row }"><el-progress :percentage="Math.min(row.stock,100)" :stroke-width="8" :show-text="false" /><span>{{ row.stock }} 份</span></template></el-table-column>
        <el-table-column prop="beginTime" label="开始时间" width="180" />
        <el-table-column prop="endTime" label="结束时间" width="180" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.status===1?'success':row.status===2?'info':'danger'">{{ row.status===1?'进行中':row.status===2?'已结束':'已关闭' }}</el-tag></template></el-table-column>
        <el-table-column label="操作" width="160"><template #default="{ row }"><el-button link type="primary" @click="open(row)">编辑</el-button><el-button link type="danger" @click="row.status=0">结束活动</el-button></template></el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="visible" title="配置秒杀活动" width="600px">
      <el-form label-width="100px">
        <el-form-item label="活动名称"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="适用商户"><el-select v-model="form.shopName" style="width:100%"><el-option v-for="item in mockShops" :key="item.id" :label="item.name" :value="item.name" /></el-select></el-form-item>
        <el-form-item label="秒杀库存"><el-input-number v-model="form.stock" :min="0" /></el-form-item>
        <el-form-item label="开始时间"><el-date-picker v-model="form.beginTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item>
        <el-form-item label="结束时间"><el-date-picker v-model="form.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width:100%" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" @click="save">保存活动</el-button></template>
    </el-dialog>
  </div>
</template>
