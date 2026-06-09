<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { mockOrders } from '@/mock/data'
import { formatMoney } from '@/utils/format'

const list = ref([...mockOrders])
const query = reactive({ keyword: '', status: '' as '' | number, type: '' as '' | number, dates: [] as string[] })
const detailVisible = ref(false)
const current = ref(mockOrders[0])
const filtered = computed(() => list.value.filter((item) =>
  (!query.keyword || String(item.id).includes(query.keyword) || item.userName.includes(query.keyword))
  && (query.status === '' || item.status === query.status)
  && (query.type === '' || item.orderType === query.type),
))
function show(row: typeof mockOrders[number]) { current.value = row; detailVisible.value = true }
</script>

<template>
  <div>
    <h1 class="page-title">订单管理</h1>
    <SearchForm>
      <el-form-item label="关键词"><el-input v-model="query.keyword" clearable placeholder="订单号 / 用户" /></el-form-item>
      <el-form-item label="订单类型"><el-select v-model="query.type" clearable placeholder="全部" style="width:130px"><el-option label="普通券" :value="0" /><el-option label="秒杀券" :value="1" /></el-select></el-form-item>
      <el-form-item label="状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:130px"><el-option label="待支付" :value="1" /><el-option label="已支付" :value="2" /><el-option label="已核销" :value="3" /><el-option label="已退款" :value="5" /></el-select></el-form-item>
      <el-form-item label="下单时间"><el-date-picker v-model="query.dates" type="daterange" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" /></el-form-item>
      <el-form-item><el-button type="primary" icon="Search">查询</el-button><el-button icon="Download">导出</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="订单列表" />
      <el-table :data="filtered" stripe>
        <el-table-column prop="id" label="订单号" min-width="150" />
        <el-table-column prop="userName" label="用户" width="110" />
        <el-table-column prop="voucherTitle" label="优惠券" min-width="160" />
        <el-table-column prop="shopName" label="商户" min-width="140" />
        <el-table-column label="类型" width="90"><template #default="{ row }">{{ row.orderType ? '秒杀券' : '普通券' }}</template></el-table-column>
        <el-table-column label="实付金额" width="100"><template #default="{ row }">{{ formatMoney(row.payValue/100) }}</template></el-table-column>
        <el-table-column label="状态" width="90"><template #default="{ row }"><StatusTag :status="row.status" type="order" /></template></el-table-column>
        <el-table-column prop="createTime" label="下单时间" width="180" />
        <el-table-column label="操作" width="120" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="show(row)">订单详情</el-button></template></el-table-column>
      </el-table>
      <el-pagination class="pagination" background layout="total, sizes, prev, pager, next" :total="filtered.length" />
    </el-card>
    <el-dialog v-model="detailVisible" title="订单详情" width="600px">
      <el-descriptions :column="1" border>
        <el-descriptions-item label="订单号">{{ current.id }}</el-descriptions-item><el-descriptions-item label="用户">{{ current.userName }}</el-descriptions-item>
        <el-descriptions-item label="商户">{{ current.shopName }}</el-descriptions-item><el-descriptions-item label="优惠券">{{ current.voucherTitle }}</el-descriptions-item>
        <el-descriptions-item label="支付金额">{{ formatMoney(current.payValue/100) }}</el-descriptions-item><el-descriptions-item label="下单时间">{{ current.createTime }}</el-descriptions-item>
        <el-descriptions-item label="支付时间">{{ current.payTime || '-' }}</el-descriptions-item><el-descriptions-item label="核销时间">{{ current.useTime || '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>
