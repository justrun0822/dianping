<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteAdminUser,
  getAdminUsers,
  getRoles,
  resetAdminPassword,
  saveAdminUser,
} from '@/api/system'
import type { AdminUserItem, RoleItem } from '@/types/user'

const list = ref<AdminUserItem[]>([])
const roles = ref<RoleItem[]>([])
const loading = ref(false)
const saving = ref(false)
const visible = ref(false)
const isEditingBuiltinAdmin = ref(false)
const form = reactive({
  id: undefined as number | undefined,
  username: '',
  realName: '',
  roleId: undefined as number | undefined,
  phone: '',
  password: '',
  status: 1,
})

async function loadData() {
  loading.value = true
  try {
    const [admins, roleList] = await Promise.all([getAdminUsers(), getRoles()])
    list.value = admins
    roles.value = roleList
  } finally {
    loading.value = false
  }
}

function open(row?: AdminUserItem) {
  isEditingBuiltinAdmin.value = Boolean(row?.id && row.username === 'admin')
  Object.assign(
    form,
    row
      ? {
          id: row.id,
          username: row.username,
          realName: row.realName,
          roleId: row.roleId,
          phone: row.phone || '',
          password: '',
          status: row.status,
        }
      : {
          id: undefined,
          username: '',
          realName: '',
          roleId: roles.value[0]?.id,
          phone: '',
          password: '',
          status: 1,
        },
  )
  visible.value = true
}

async function save() {
  if (!form.username.trim() || !form.realName.trim()) {
    return ElMessage.warning('请填写登录账号和真实姓名')
  }
  if (!form.id && form.password.length < 6) {
    return ElMessage.warning('新增管理员必须设置至少 6 位初始密码')
  }
  saving.value = true
  try {
    await saveAdminUser({ ...form })
    visible.value = false
    ElMessage.success('管理员保存成功')
    await loadData()
  } finally {
    saving.value = false
  }
}

async function resetPwd(row: AdminUserItem) {
  let value: string
  try {
    const res = await ElMessageBox.prompt(`请输入管理员“${row.username}”的新密码（至少 6 位）`, '重置密码', {
      inputType: 'password',
      inputValidator: (val) => (val && val.length >= 6 ? true : '密码长度至少 6 位'),
    })
    value = res.value
  } catch {
    return
  }
  await resetAdminPassword(row.id, value)
  ElMessage.success('密码已重置')
}

async function remove(row: AdminUserItem) {
  try {
    await ElMessageBox.confirm(`确认删除管理员“${row.username}”吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteAdminUser(row.id)
  ElMessage.success('删除成功')
  await loadData()
}

onMounted(loadData)
</script>

<template>
  <div>
    <h1 class="page-title">管理员管理</h1>
    <el-card shadow="never">
      <TableToolbar title="管理员账号" add-text="新增管理员" @add="open()" @refresh="loadData" />
      <el-table v-loading="loading" :data="list">
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="username" label="登录账号" />
        <el-table-column prop="realName" label="姓名" />
        <el-table-column prop="phone" label="手机号" />
        <el-table-column prop="roleName" label="所属角色" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="210">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">编辑</el-button>
            <el-button link type="warning" @click="resetPwd(row)">重置密码</el-button>
            <el-button link type="danger" :disabled="row.username === 'admin'" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="visible" :title="form.id ? '编辑管理员' : '新增管理员'" width="540px">
      <el-form label-width="90px">
        <el-form-item label="登录账号" required><el-input v-model="form.username" :disabled="isEditingBuiltinAdmin" /></el-form-item>
        <el-form-item label="真实姓名" required><el-input v-model="form.realName" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item v-if="!form.id" label="初始密码" required><el-input v-model="form.password" type="password" show-password /></el-form-item>
        <el-form-item label="所属角色" required><el-select v-model="form.roleId" style="width:100%" :disabled="isEditingBuiltinAdmin"><el-option v-for="item in roles" :key="item.id" :label="item.name" :value="item.id" /></el-select></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" :disabled="isEditingBuiltinAdmin" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
