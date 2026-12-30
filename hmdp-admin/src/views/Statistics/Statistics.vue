<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import {
  getOrderTrend,
  getShopTypeStats,
  getUserTrend,
  getVoucherFunnel,
} from '@/api/statistics'

const range = ref('7')
const chartRefs = ref<HTMLElement[]>([])
const charts: echarts.ECharts[] = []
const titles = ['用户增长趋势', '订单与交易趋势', '商户品类占比', '优惠券转化漏斗']
let unmounted = false
let requestSeq = 0

async function loadAndRender() {
  const seq = ++requestSeq
  const days = Number(range.value)
  try {
    const [users, orders, shopTypes, funnel] = await Promise.all([
      getUserTrend(days),
      getOrderTrend(days),
      getShopTypeStats(),
      getVoucherFunnel(),
    ])
    if (unmounted || seq !== requestSeq) return

    const options = [
      {
        tooltip: { trigger: 'axis' },
        xAxis: { type: 'category', data: users.map((u) => u.date) },
        yAxis: { type: 'value' },
        series: [{ type: 'line', smooth: true, data: users.map((u) => u.count), areaStyle: {}, itemStyle: { color: '#5b8ff9' } }],
      },
      {
        tooltip: { trigger: 'axis' },
        legend: { data: ['订单量', '交易额'] },
        xAxis: { type: 'category', data: orders.map((o) => o.date) },
        yAxis: [{ type: 'value' }, { type: 'value' }],
        series: [
          { name: '订单量', type: 'bar', data: orders.map((o) => o.orders), itemStyle: { color: '#ff8a4c' } },
          { name: '交易额', type: 'line', yAxisIndex: 1, data: orders.map((o) => o.sales), itemStyle: { color: '#5b8ff9' } },
        ],
      },
      {
        tooltip: { trigger: 'item' },
        legend: { bottom: 0 },
        series: [{ type: 'pie', radius: ['38%', '65%'], data: shopTypes }],
      },
      {
        tooltip: { trigger: 'item' },
        series: [{ type: 'funnel', left: '12%', width: '76%', data: funnel }],
      },
    ]

    await nextTick()
    if (unmounted || seq !== requestSeq) return
    charts.forEach((c) => c.dispose())
    charts.length = 0
    chartRefs.value.forEach((element, index) => {
      if (!element) return
      const chart = echarts.init(element)
      chart.setOption({ grid: { left: 48, right: 28, top: 40, bottom: 35 }, ...options[index] })
      charts.push(chart)
    })
  } catch {
    // Error toast is handled by request interceptor.
  }
}

function resize() {
  charts.forEach((chart) => chart.resize())
}

watch(range, loadAndRender)

onMounted(() => {
  window.addEventListener('resize', resize)
  loadAndRender()
})

onBeforeUnmount(() => {
  unmounted = true
  window.removeEventListener('resize', resize)
  charts.forEach((chart) => chart.dispose())
  charts.length = 0
})
</script>

<template>
  <div>
    <div style="display:flex;justify-content:space-between;align-items:center">
      <div><h1 class="page-title">数据统计</h1><p class="page-subtitle">从用户、订单、商户和营销四个维度观察平台真实经营数据。</p></div>
      <el-radio-group v-model="range"><el-radio-button value="7">近7天</el-radio-button><el-radio-button value="30">近30天</el-radio-button><el-radio-button value="90">近90天</el-radio-button></el-radio-group>
    </div>
    <div class="statistics-grid">
      <el-card v-for="(title, index) in titles" :key="title" shadow="never">
        <h3 class="chart-card-title">{{ title }}</h3>
        <div :ref="el => { if (el) chartRefs[index] = el as HTMLElement }" class="chart" />
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.statistics-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:16px; }
</style>
