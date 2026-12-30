<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteShopType, getShopTypeList, saveShopType } from '@/api/shopType'
import type { ShopTypeItem } from '@/types/shop'

const list = ref<ShopTypeItem[]>([])
const loading = ref(false)
const saving = ref(false)
const visible = ref(false)
const form = reactive({ id: undefined as number | undefined, name: '', icon: '', sort: 1, status: 1 })

async function loadData() {
  loading.value = true
  try {
    list.value = await getShopTypeList()
  } finally {
    loading.value = false
  }
}

function edit(row?: ShopTypeItem) {
  Object.assign(
    form,
    row
      ? { id: row.id, name: row.name, icon: row.icon || '', sort: row.sort ?? 1, status: row.status ?? 1 }
      : { id: undefined, name: '', icon: '', sort: list.value.length + 1, status: 1 },
  )
  visible.value = true
}

async function save() {
  if (!form.name.trim()) return ElMessage.warning('请输入分类名称')
  saving.value = true
  try {
    await saveShopType({ ...form })
    visible.value = false
    ElMessage.success('保存成功')
    await loadData()
  } finally {
    saving.value = false
  }
}

async function remove(row: ShopTypeItem) {
  try {
    await ElMessageBox.confirm(`确认删除分类“${row.name}”吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteShopType(row.id)
  ElMessage.success('删除成功')
  await loadData()
}

onMounted(loadData)
</script>

<template>
  <div>
    <h1 class="page-title">商户分类</h1>
    <el-card shadow="never">
      <TableToolbar title="分类列表" add-text="新增分类" @add="edit()" @refresh="loadData" />
      <el-table v-loading="loading" :data="list" row-key="id">
        <el-table-column type="index" label="排序" width="80" />
        <el-table-column prop="name" label="分类名称" />
        <el-table-column prop="icon" label="图标标识" />
        <el-table-column prop="sort" label="权重" width="100" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="edit(row)">编辑</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="visible" :title="form.id ? '编辑分类' : '新增分类'" width="480px">
      <el-form label-width="90px">
        <el-form-item label="分类名称" required><el-input v-model="form.name" maxlength="32" /></el-form-item>
        <el-form-item label="图标标识"><el-input v-model="form.icon" maxlength="255" placeholder="例如 /types/ms.png" /></el-form-item>
        <el-form-item label="排序权重"><el-input-number v-model="form.sort" :min="1" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
