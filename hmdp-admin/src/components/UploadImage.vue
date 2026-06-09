<script setup lang="ts">
const model = defineModel<string>({ default: '' })

function useDemoImage() {
  model.value = 'https://images.unsplash.com/photo-1569718212165-3a8278d5f624?w=800'
}
</script>

<template>
  <div class="image-uploader">
    <el-image v-if="model" :src="model" fit="cover" class="image-preview" />
    <el-button :icon="'Upload'" @click="useDemoImage">{{ model ? '更换图片' : '选择演示图片' }}</el-button>
    <el-input v-model="model" placeholder="也可以直接输入图片 URL" />
  </div>
</template>
