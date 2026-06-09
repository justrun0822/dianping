<script setup lang="ts">
defineProps<{ title: string; addText?: string }>()
defineEmits<{ add: []; refresh: [] }>()
</script>

<template>
  <div class="table-toolbar">
    <div>
      <h3>{{ title }}</h3>
      <span class="toolbar-tip"><slot name="tip" /></span>
    </div>
    <div class="toolbar-actions">
      <el-button :icon="'Refresh'" @click="$emit('refresh')">刷新</el-button>
      <el-button v-if="addText" type="primary" :icon="'Plus'" @click="$emit('add')">{{ addText }}</el-button>
      <slot />
    </div>
  </div>
</template>
