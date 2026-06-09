<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { orderTrend, salesTrend, trendDates, userTrend } from '@/mock/data'

const range = ref('7')
const chartRefs = ref<HTMLElement[]>([])
const charts: echarts.ECharts[] = []

const configs = [
  {
    title: '用户增长趋势',
    option: { xAxis: { type: 'category', data: trendDates }, yAxis: { type: 'value' }, series: [{ type: 'line', smooth: true, data: userTrend, areaStyle: {}, itemStyle: { color: '#5b8ff9' } }] },
  },
  {
    title: '订单与交易趋势',
    option: { tooltip: { trigger: 'axis' }, legend: { data: ['订单量', '交易额'] }, xAxis: { type: 'category', data: trendDates }, yAxis: [{ type: 'value' }, { type: 'value' }], series: [{ name: '订单量', type: 'bar', data: orderTrend, itemStyle: { color: '#ff8a4c' } }, { name: '交易额', type: 'line', yAxisIndex: 1, data: salesTrend, itemStyle: { color: '#5b8ff9' } }] },
  },
  {
    title: '商户品类占比',
    option: { tooltip: { trigger: 'item' }, legend: { bottom: 0 }, series: [{ type: 'pie', radius: ['38%', '65%'], data: [{ value: 168, name: '美食' }, { value: 76, name: '娱乐' }, { value: 58, name: '酒店' }, { value: 44, name: '丽人' }, { value: 40, name: '其他' }] }] },
  },
  {
    title: '优惠券转化漏斗',
    option: { tooltip: { trigger: 'item' }, series: [{ type: 'funnel', left: '12%', width: '76%', data: [{ value: 100, name: '曝光 12.8万' }, { value: 72, name: '领取 9.2万' }, { value: 48, name: '下单 6.1万' }, { value: 36, name: '核销 4.6万' }] }] },
  },
]

onMounted(async () => {
  await nextTick()
  chartRefs.value.forEach((element, index) => {
    const chart = echarts.init(element)
    chart.setOption({ grid: { left: 48, right: 28, top: 40, bottom: 35 }, ...configs[index].option })
    charts.push(chart)
  })
  window.addEventListener('resize', resize)
})
function resize() { charts.forEach((chart) => chart.resize()) }
onBeforeUnmount(() => { window.removeEventListener('resize', resize); charts.forEach((chart) => chart.dispose()) })
</script>

<template>
  <div>
    <div style="display:flex;justify-content:space-between;align-items:center">
      <div><h1 class="page-title">数据统计</h1><p class="page-subtitle">从用户、订单、商户和营销四个维度观察平台经营情况。</p></div>
      <el-radio-group v-model="range"><el-radio-button value="7">近7天</el-radio-button><el-radio-button value="30">近30天</el-radio-button><el-radio-button value="90">近90天</el-radio-button></el-radio-group>
    </div>
    <div class="statistics-grid">
      <el-card v-for="(item,index) in configs" :key="item.title" shadow="never">
        <h3 class="chart-card-title">{{ item.title }}</h3>
        <div :ref="el => { if (el) chartRefs[index] = el as HTMLElement }" class="chart" />
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.statistics-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:16px; }
</style>
