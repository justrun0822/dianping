<script setup lang="ts">
import { reactive } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { mockShopTypes, mockShops } from '@/mock/data'

const route = useRoute()
const router = useRouter()
const existing = mockShops.find((item) => item.id === Number(route.params.id))
const form = reactive({
  name: existing?.name || '', typeId: existing?.typeId || 1, images: existing?.images || '',
  area: existing?.area || '', address: existing?.address || '', phone: existing?.phone || '',
  avgPrice: existing?.avgPrice || 0, score: existing?.score || 5, openHours: existing?.openHours || '',
  x: existing?.x || 121.47, y: existing?.y || 31.23, description: existing?.description || '', status: existing?.status ?? 1,
})

function submit() {
  if (!form.name || !form.address) return ElMessage.warning('请填写商户名称和地址')
  ElMessage.success(existing ? '商户信息已更新' : '商户创建成功')
  router.push('/shop')
}
</script>

<template>
  <div>
    <h1 class="page-title">{{ existing ? '编辑商户' : '新增商户' }}</h1>
    <el-card shadow="never">
      <el-form :model="form" label-width="100px" style="max-width:900px">
        <el-divider content-position="left">基础信息</el-divider>
        <el-row :gutter="24">
          <el-col :span="12"><el-form-item label="商户名称" required><el-input v-model="form.name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="商户分类"><el-select v-model="form.typeId" style="width:100%"><el-option v-for="item in mockShopTypes" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="商户图片"><UploadImage v-model="form.images" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="所在区域"><el-input v-model="form.area" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="联系电话"><el-input v-model="form.phone" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="详细地址" required><el-input v-model="form.address" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="人均消费"><el-input-number v-model="form.avgPrice" :min="0" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="评分"><el-rate v-model="form.score" allow-half /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="营业状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="营业时间"><el-input v-model="form.openHours" /></el-form-item></el-col>
          <el-col :span="6"><el-form-item label="经度"><el-input-number v-model="form.x" :precision="6" /></el-form-item></el-col>
          <el-col :span="6"><el-form-item label="纬度"><el-input-number v-model="form.y" :precision="6" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="商户简介"><el-input v-model="form.description" type="textarea" :rows="4" /></el-form-item></el-col>
        </el-row>
        <el-form-item><el-button type="primary" @click="submit">保存商户</el-button><el-button @click="router.back()">取消</el-button></el-form-item>
      </el-form>
    </el-card>
  </div>
</template>
