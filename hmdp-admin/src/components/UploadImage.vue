<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { uploadAdminImage } from '@/api/upload'

const model = defineModel<string>({ default: '' })
const uploading = ref(false)
const fileInput = ref<HTMLInputElement>()

function chooseFile() {
  fileInput.value?.click()
}

async function onFileChange(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  if (!file) return
  uploading.value = true
  try {
    model.value = await uploadAdminImage(file)
    ElMessage.success('图片上传成功')
  } catch {
    // Error toast is already displayed by request interceptor.
  } finally {
    uploading.value = false
    target.value = ''
  }
}
</script>

<template>
  <div class="image-uploader">
    <el-image v-if="model" :src="model.split(',')[0]" fit="cover" class="image-preview" />
    <input ref="fileInput" type="file" accept="image/jpeg,image/png,image/webp" style="display:none" @change="onFileChange" />
    <el-button :icon="'Upload'" :loading="uploading" @click="chooseFile">
      {{ model ? '上传替换图片' : '上传图片' }}
    </el-button>
    <el-input v-model="model" placeholder="也可以直接输入图片 URL（多张以英文逗号分隔）" />
  </div>
</template>
