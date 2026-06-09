<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { mockAdmins, mockRoles } from '@/mock/data'

const list = ref([...mockAdmins])
const visible = ref(false)
const form = reactive({ id: 0, username: '', realName: '', roleName: '运营管理员', phone: '', password: '', status: 1 })
function open(row?: typeof mockAdmins[number]) {
  Object.assign(form, row || { id: 0, username: '', realName: '', roleName: '运营管理员', phone: '', password: '', status: 1 })
  visible.value = true
}
function save() {
  if (!form.username || !form.realName) return ElMessage.warning('请填写账号和姓名')
  const value = { ...form, id: form.id || Date.now(), createTime: form.id ? list.value.find((item) => item.id === form.id)!.createTime : '2026-06-09 12:00:00' }
  if (form.id) Object.assign(list.value.find((item) => item.id === form.id)!, value)
  else list.value.push(value)
  visible.value = false
  ElMessage.success('管理员保存成功')
}
</script>

<template>
  <div>
    <h1 class="page-title">管理员管理</h1>
    <el-card shadow="never">
      <TableToolbar title="管理员账号" add-text="新增管理员" @add="open()" />
      <el-table :data="list">
        <el-table-column prop="id" label="ID" width="80" /><el-table-column prop="username" label="登录账号" /><el-table-column prop="realName" label="姓名" />
        <el-table-column prop="phone" label="手机号" /><el-table-column prop="roleName" label="所属角色" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="190"><template #default="{ row }"><el-button link type="primary" @click="open(row)">编辑</el-button><el-button link type="warning">重置密码</el-button><el-button link type="danger" :disabled="row.username==='admin'" @click="list=list.filter(item=>item.id!==row.id)">删除</el-button></template></el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="visible" :title="form.id ? '编辑管理员' : '新增管理员'" width="540px">
      <el-form label-width="90px"><el-form-item label="登录账号"><el-input v-model="form.username" /></el-form-item><el-form-item label="真实姓名"><el-input v-model="form.realName" /></el-form-item><el-form-item label="手机号"><el-input v-model="form.phone" /></el-form-item><el-form-item v-if="!form.id" label="初始密码"><el-input v-model="form.password" type="password" /></el-form-item><el-form-item label="所属角色"><el-select v-model="form.roleName" style="width:100%"><el-option v-for="item in mockRoles" :key="item.id" :label="item.name" :value="item.name" /></el-select></el-form-item><el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item></el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
