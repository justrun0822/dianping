<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { mockShopTypes } from '@/mock/data'

const list = ref([...mockShopTypes])
const visible = ref(false)
const form = reactive({ id: 0, name: '', icon: 'Food', sort: 1, status: 1 })

function edit(row?: typeof mockShopTypes[number]) {
  Object.assign(form, row || { id: 0, name: '', icon: 'Food', sort: list.value.length + 1, status: 1 })
  visible.value = true
}
function save() {
  if (!form.name) return ElMessage.warning('请输入分类名称')
  if (form.id) Object.assign(list.value.find((item) => item.id === form.id)!, form)
  else list.value.push({ ...form, id: Date.now() })
  visible.value = false
  ElMessage.success('保存成功')
}
</script>

<template>
  <div>
    <h1 class="page-title">商户分类</h1>
    <el-card shadow="never">
      <TableToolbar title="分类列表" add-text="新增分类" @add="edit()" />
      <el-table :data="list" row-key="id">
        <el-table-column type="index" label="排序" width="80" />
        <el-table-column prop="name" label="分类名称" />
        <el-table-column prop="icon" label="图标标识" />
        <el-table-column prop="sort" label="权重" width="100" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column label="操作" width="160"><template #default="{ row }"><el-button link type="primary" @click="edit(row)">编辑</el-button><el-button link type="danger" @click="list = list.filter(item => item.id !== row.id)">删除</el-button></template></el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="visible" :title="form.id ? '编辑分类' : '新增分类'" width="480px">
      <el-form label-width="90px"><el-form-item label="分类名称"><el-input v-model="form.name" /></el-form-item><el-form-item label="图标标识"><el-input v-model="form.icon" /></el-form-item><el-form-item label="排序权重"><el-input-number v-model="form.sort" :min="1" /></el-form-item><el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item></el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
