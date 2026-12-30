<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(defineProps<{ status: number | string; type?: 'common' | 'order' | 'audit' }>(), {
  type: 'common',
})

const config = computed(() => {
  const maps = {
    common: { 0: ['已禁用', 'info'], 1: ['正常', 'success'] },
    audit: { 0: ['待审核', 'warning'], 1: ['已通过', 'success'], 2: ['已驳回', 'danger'] },
    order: { 1: ['待支付', 'warning'], 2: ['已支付', 'primary'], 3: ['已核销', 'success'], 4: ['已取消', 'info'], 5: ['退款中', 'warning'], 6: ['已退款', 'danger'] },
  } as const
  return (maps[props.type] as Record<string, readonly [string, string]>)[String(props.status)] || ['未知', 'info']
})
</script>

<template>
  <el-tag :type="config[1] as any" effect="light">{{ config[0] }}</el-tag>
</template>
