<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { getOrderPage } from '@/api/order'
import { getShopPage } from '@/api/shop'
import {
  getOrderTrend,
  getOverview,
  getShopTypeStats,
  getUserTrend,
  type NameValueStat,
  type OrderTrendPoint,
  type OverviewStats,
  type UserTrendPoint,
} from '@/api/statistics'
import type { OrderItem } from '@/types/order'
import type { ShopItem } from '@/types/shop'
import { formatMoney } from '@/utils/format'

const trendRef = ref<HTMLElement>()
const typeRef = ref<HTMLElement>()
let trendChart: echarts.ECharts | undefined
let typeChart: echarts.ECharts | undefined
let unmounted = false

const overview = ref<OverviewStats>({
  users: 0,
  todayUsers: 0,
  shops: 0,
  monthShops: 0,
  orders: 0,
  todayOrders: 0,
  sales: 0,
  todaySales: 0,
  todayUv: 0,
})
const recentOrders = ref<OrderItem[]>([])
const topShops = ref<ShopItem[]>([])

const metrics = computed(() => [
  {
    label: '平台用户数',
    value: overview.value.users.toLocaleString(),
    change: `今日新增 ${overview.value.todayUsers} · 今日 UV ${overview.value.todayUv}`,
    icon: 'User',
    color: '#5b8ff9',
  },
  {
    label: '入驻商户数',
    value: overview.value.shops.toLocaleString(),
    change: `本月新增 ${overview.value.monthShops}`,
    icon: 'Shop',
    color: '#61d9a6',
  },
  {
    label: '累计订单量',
    value: overview.value.orders.toLocaleString(),
    change: `今日订单 ${overview.value.todayOrders}`,
    icon: 'List',
    color: '#f6bd16',
  },
  {
    label: '累计交易额',
    value: formatMoney(overview.value.sales),
    change: `今日 ${formatMoney(overview.value.todaySales)}`,
    icon: 'Wallet',
    color: '#ff7a45',
  },
])

function renderCharts(
  users: UserTrendPoint[],
  orders: OrderTrendPoint[],
  shopTypes: NameValueStat[],
) {
  if (trendRef.value) {
    trendChart?.dispose()
    trendChart = echarts.init(trendRef.value)
    const dates = users.map((u) => u.date)
    trendChart.setOption({
      tooltip: { trigger: 'axis' },
      legend: { data: ['新增用户', '订单量'], right: 10 },
      grid: { left: 45, right: 22, top: 48, bottom: 30 },
      xAxis: { type: 'category', data: dates, boundaryGap: false },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#edf0f5' } } },
      series: [
        {
          name: '新增用户',
          data: users.map((u) => u.count),
          type: 'line',
          smooth: true,
          symbol: 'circle',
          areaStyle: { color: 'rgba(91,143,249,.12)' },
          itemStyle: { color: '#5b8ff9' },
        },
        {
          name: '订单量',
          data: orders.map((o) => o.orders),
          type: 'line',
          smooth: true,
          symbol: 'circle',
          itemStyle: { color: '#ff7a45' },
        },
      ],
    })
  }
  if (typeRef.value) {
    typeChart?.dispose()
    typeChart = echarts.init(typeRef.value)
    typeChart.setOption({
      tooltip: { trigger: 'item' },
      legend: { bottom: 0, icon: 'circle' },
      series: [{
        type: 'pie',
        radius: ['45%', '68%'],
        center: ['50%', '45%'],
        data: shopTypes,
      }],
    })
  }
}

function resize() {
  trendChart?.resize()
  typeChart?.resize()
}

async function loadDashboard() {
  try {
    const [ov, uTrend, oTrend, sTypes, ordersPage, shopsPage] = await Promise.all([
      getOverview(),
      getUserTrend(7),
      getOrderTrend(7),
      getShopTypeStats(),
      getOrderPage({ current: 1, size: 5 }),
      getShopPage({ current: 1, size: 5 }),
    ])
    if (unmounted) return
    overview.value = ov
    recentOrders.value = ordersPage.records
    topShops.value = shopsPage.records
    await nextTick()
    if (unmounted) return
    renderCharts(uTrend, oTrend, sTypes)
  } catch {
    // Error toast is handled by request interceptor.
  }
}

onMounted(() => {
  window.addEventListener('resize', resize)
  loadDashboard()
})

onBeforeUnmount(() => {
  unmounted = true
  window.removeEventListener('resize', resize)
  trendChart?.dispose()
  typeChart?.dispose()
})
</script>

<template>
  <div>
    <h1 class="page-title">数据看板</h1>
    <p class="page-subtitle">实时聚合平台用户、商户、订单与 HyperLogLog UV 指标。</p>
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
        <TableToolbar title="最新订单" @refresh="loadDashboard" />
        <el-table :data="recentOrders" size="large" empty-text="暂无订单记录">
          <el-table-column prop="id" label="订单号" min-width="160" />
          <el-table-column prop="userName" label="用户" width="110" />
          <el-table-column prop="shopName" label="商户" min-width="140" />
          <el-table-column label="金额" width="100">
            <template #default="{ row }">{{ formatMoney(row.payValue / 100) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="90"><template #default="{ row }"><StatusTag :status="row.status" type="order" /></template></el-table-column>
        </el-table>
      </el-card>
      <el-card shadow="never">
        <TableToolbar title="入驻商户" @refresh="loadDashboard" />
        <el-table :data="topShops" size="large" empty-text="暂无商户数据">
          <el-table-column prop="name" label="商户" min-width="130" />
          <el-table-column prop="sold" label="销量" width="80" />
          <el-table-column prop="score" label="评分" width="70" />
        </el-table>
      </el-card>
    </section>
  </div>
</template>
