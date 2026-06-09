<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { dashboardOverview, mockOrders, mockShops, orderTrend, trendDates, userTrend } from '@/mock/data'
import { formatMoney } from '@/utils/format'

const trendRef = ref<HTMLElement>()
const typeRef = ref<HTMLElement>()
let trendChart: echarts.ECharts | undefined
let typeChart: echarts.ECharts | undefined

const metrics = [
  { label: '平台用户数', value: dashboardOverview.users.toLocaleString(), change: `今日新增 ${dashboardOverview.todayUsers}`, icon: 'User', color: '#5b8ff9' },
  { label: '入驻商户数', value: dashboardOverview.shops.toLocaleString(), change: '本月新增 28', icon: 'Shop', color: '#61d9a6' },
  { label: '累计订单量', value: dashboardOverview.orders.toLocaleString(), change: `今日订单 ${dashboardOverview.todayOrders}`, icon: 'List', color: '#f6bd16' },
  { label: '累计交易额', value: formatMoney(dashboardOverview.sales), change: `今日 ${formatMoney(dashboardOverview.todaySales)}`, icon: 'Wallet', color: '#ff7a45' },
]

function renderCharts() {
  if (trendRef.value) {
    trendChart = echarts.init(trendRef.value)
    trendChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['新增用户', '订单量'], right: 10 },
      grid: { left: 45, right: 22, top: 48, bottom: 30 },
      xAxis: { type: 'category', data: trendDates, boundaryGap: false },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#edf0f5' } } },
      series: [
        { name: '新增用户', data: userTrend, type: 'line', smooth: true, symbol: 'circle', areaStyle: { color: 'rgba(91,143,249,.12)' }, itemStyle: { color: '#5b8ff9' } },
        { name: '订单量', data: orderTrend, type: 'line', smooth: true, symbol: 'circle', itemStyle: { color: '#ff7a45' } },
      ],
    })
  }
  if (typeRef.value) {
    typeChart = echarts.init(typeRef.value)
    typeChart.setOption({
      tooltip: { trigger: 'item' },
      legend: { bottom: 0, icon: 'circle' },
      series: [{
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        data: [
          { value: 168, name: '美食' }, { value: 76, name: '休闲娱乐' },
          { value: 58, name: '酒店' }, { value: 44, name: '丽人' }, { value: 40, name: '其他' },
        ],
      }],
    })
  }
}

function resize() {
  trendChart?.resize()
  typeChart?.resize()
}

onMounted(async () => {
  await nextTick()
  renderCharts()
  window.addEventListener('resize', resize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  trendChart?.dispose()
  typeChart?.dispose()
})
</script>

<template>
  <div>
    <h1 class="page-title">数据看板</h1>
    <p class="page-subtitle">上午好，今天是平台稳定运行的又一天。</p>
    <section class="metric-grid">
      <el-card v-for="item in metrics" :key="item.label" class="metric-card" shadow="never">
        <div class="metric-label">{{ item.label }}</div>
        <div class="metric-value">{{ item.value }}</div>
        <div class="metric-change">{{ item.change }}</div>
        <div class="metric-icon" :style="{ background: item.color }"><el-icon><component :is="item.icon" /></el-icon></div>
      </el-card>
    </section>
    <section class="dashboard-grid">
      <el-card shadow="never">
        <h3 class="chart-card-title">近 7 日运营趋势</h3>
        <div ref="trendRef" class="chart" />
      </el-card>
      <el-card shadow="never">
        <h3 class="chart-card-title">商户类型分布</h3>
        <div ref="typeRef" class="chart" />
      </el-card>
    </section>
    <section class="dashboard-grid">
      <el-card shadow="never">
        <TableToolbar title="最新订单" />
        <el-table :data="mockOrders" size="large">
          <el-table-column prop="id" label="订单号" min-width="150" />
          <el-table-column prop="userName" label="用户" width="110" />
          <el-table-column prop="shopName" label="商户" min-width="140" />
          <el-table-column label="金额" width="100">
            <template #default="{ row }">{{ formatMoney(row.payValue / 100) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90"><template #default="{ row }"><StatusTag :status="row.status" type="order" /></template></el-table-column>
        </el-table>
      </el-card>
      <el-card shadow="never">
        <TableToolbar title="热门商户" />
        <el-table :data="mockShops.slice(0, 3)" size="large">
          <el-table-column prop="name" label="商户" min-width="130" />
          <el-table-column prop="sold" label="销量" width="80" />
          <el-table-column prop="score" label="评分" width="70" />
        </el-table>
      </el-card>
    </section>
  </div>
</template>
