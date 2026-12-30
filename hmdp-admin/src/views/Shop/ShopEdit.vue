<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getShop, saveShop } from '@/api/shop'
import { getShopTypeList } from '@/api/shopType'
import type { ShopTypeItem } from '@/types/shop'

const route = useRoute()
const router = useRouter()
const shopId = computed(() => (route.params.id ? Number(route.params.id) : undefined))
const shopTypes = ref<ShopTypeItem[]>([])
const submitting = ref(false)
const loading = ref(false)

const form = reactive({
  id: undefined as number | undefined,
  name: '',
  typeId: 1,
  images: '',
  area: '',
  address: '',
  phone: '',
  avgPrice: 0,
  score: 4.5,
  openHours: '10:00-22:00',
  x: 120.15,
  y: 30.32,
  description: '',
  status: 1,
})

function resetForm() {
  Object.assign(form, {
    id: undefined,
    name: '',
    typeId: shopTypes.value[0]?.id || 1,
    images: '',
    area: '',
    address: '',
    phone: '',
    avgPrice: 0,
    score: 4.5,
    openHours: '10:00-22:00',
    x: 120.15,
    y: 30.32,
    description: '',
    status: 1,
  })
}

async function loadShop() {
  loading.value = true
  try {
    if (!shopTypes.value.length) {
      shopTypes.value = await getShopTypeList()
    }
    if (!shopId.value) {
      resetForm()
      return
    }
    const existing = await getShop(shopId.value)
    Object.assign(form, {
      id: existing.id,
      name: existing.name || '',
      typeId: existing.typeId || 1,
      images: existing.images || '',
      area: existing.area || '',
      address: existing.address || '',
      phone: existing.phone || '',
      avgPrice: existing.avgPrice || 0,
      score: existing.score ?? 0,
      openHours: existing.openHours || '',
      x: existing.x ?? 120.15,
      y: existing.y ?? 30.32,
      description: existing.description || '',
      status: existing.status ?? 1,
    })
  } finally {
    loading.value = false
  }
}

onMounted(loadShop)
watch(shopId, loadShop)

async function submit() {
  if (!form.name.trim() || !form.address.trim()) {
    return ElMessage.warning('请填写商户名称和地址')
  }
  if (form.x == null || form.y == null || Number.isNaN(form.x) || Number.isNaN(form.y)) {
    return ElMessage.warning('请填写合法的经纬度坐标')
  }
  if (form.images.length > 1024) {
    return ElMessage.warning('商户图片链接总长度不能超过 1024 字符')
  }
  submitting.value = true
  try {
    await saveShop({ ...form })
    ElMessage.success(shopId.value ? '商户信息已更新' : '商户创建成功')
    router.push('/shop')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div>
    <h1 class="page-title">{{ shopId ? '编辑商户' : '新增商户' }}</h1>
    <el-card v-loading="loading" shadow="never">
      <el-form :model="form" label-width="100px" style="max-width:900px">
        <el-divider content-position="left">基础信息</el-divider>
        <el-row :gutter="24">
          <el-col :span="12"><el-form-item label="商户名称" required><el-input v-model="form.name" maxlength="128" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="商户分类" required><el-select v-model="form.typeId" style="width:100%"><el-option v-for="item in shopTypes" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="商户图片"><UploadImage v-model="form.images" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="所在区域"><el-input v-model="form.area" maxlength="128" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="联系电话"><el-input v-model="form.phone" maxlength="32" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="详细地址" required><el-input v-model="form.address" maxlength="255" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="人均消费"><el-input-number v-model="form.avgPrice" :min="0" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="评分"><el-rate v-model="form.score" allow-half /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="营业状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="营业时间"><el-input v-model="form.openHours" maxlength="32" /></el-form-item></el-col>
          <el-col :span="6"><el-form-item label="经度"><el-input-number v-model="form.x" :precision="6" :min="-180" :max="180" /></el-form-item></el-col>
          <el-col :span="6"><el-form-item label="纬度"><el-input-number v-model="form.y" :precision="6" :min="-90" :max="90" /></el-form-item></el-col>
          <el-col :span="24"><el-form-item label="商户简介"><el-input v-model="form.description" type="textarea" :rows="4" maxlength="512" /></el-form-item></el-col>
        </el-row>
        <el-form-item><el-button type="primary" :loading="submitting" @click="submit">保存商户</el-button><el-button @click="router.back()">取消</el-button></el-form-item>
      </el-form>
    </el-card>
  </div>
</template>
