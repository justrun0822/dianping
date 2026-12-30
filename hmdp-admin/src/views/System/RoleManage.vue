<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type TreeInstance } from 'element-plus'
import { deleteRole, getRoles, saveRole } from '@/api/system'
import type { RoleItem } from '@/types/user'

const list = ref<RoleItem[]>([])
const loading = ref(false)
const saving = ref(false)
const visible = ref(false)
const isEditingSuperAdmin = ref(false)
const treeRef = ref<TreeInstance>()
const form = reactive({
  id: undefined as number | undefined,
  name: '',
  code: '',
  description: '',
  status: 1,
  permissions: ['dashboard'] as string[],
})

const permissionTree = [
  { id: 'dashboard', label: '数据看板' },
  { id: 'user', label: '用户管理' },
  { id: 'shop', label: '商户管理', children: [{ id: 'shop:list', label: '商户列表' }, { id: 'shop:type', label: '商户分类' }] },
  { id: 'voucher', label: '优惠券管理' },
  { id: 'blog', label: '探店笔记' },
  { id: 'order', label: '订单管理' },
  { id: 'statistics', label: '数据统计' },
  { id: 'system', label: '系统管理' },
]

const allPermissionIds = ['dashboard', 'user', 'shop', 'shop:list', 'shop:type', 'voucher', 'blog', 'order', 'statistics', 'system']

async function loadData() {
  loading.value = true
  try {
    list.value = await getRoles()
  } finally {
    loading.value = false
  }
}

async function open(row?: RoleItem) {
  isEditingSuperAdmin.value = Boolean(row?.id && row.code === 'SUPER_ADMIN')
  const checked = row?.permissions?.includes('*')
    ? allPermissionIds
    : (row?.permissions || ['dashboard'])
  Object.assign(
    form,
    row
      ? {
          id: row.id,
          name: row.name,
          code: row.code,
          description: row.description || '',
          status: row.status,
          permissions: [...checked],
        }
      : {
          id: undefined,
          name: '',
          code: '',
          description: '',
          status: 1,
          permissions: ['dashboard'],
        },
  )
  visible.value = true
  await nextTick()
  treeRef.value?.setCheckedKeys(form.permissions, false)
}

async function save() {
  if (!form.name.trim() || !form.code.trim()) {
    return ElMessage.warning('请填写角色名称和编码')
  }
  const checkedKeys = (treeRef.value?.getCheckedKeys(false) || []) as string[]
  saving.value = true
  try {
    await saveRole({
      id: form.id,
      name: form.name,
      code: form.code,
      description: form.description,
      status: form.status,
      permissions: isEditingSuperAdmin.value ? ['*'] : checkedKeys,
    })
    visible.value = false
    ElMessage.success('角色保存成功')
    await loadData()
  } finally {
    saving.value = false
  }
}

async function remove(row: RoleItem) {
  try {
    await ElMessageBox.confirm(`确认删除角色“${row.name}”吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteRole(row.id)
  ElMessage.success('删除成功')
  await loadData()
}

onMounted(loadData)
</script>

<template>
  <div>
    <h1 class="page-title">角色管理</h1>
    <el-card shadow="never">
      <TableToolbar title="角色列表" add-text="新增角色" @add="open()" @refresh="loadData" />
      <el-table v-loading="loading" :data="list">
        <el-table-column prop="name" label="角色名称" />
        <el-table-column prop="code" label="角色编码" />
        <el-table-column prop="description" label="角色说明" min-width="220" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column prop="createTime" label="创建时间" width="180" />
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">编辑权限</el-button>
            <el-button link type="danger" :disabled="row.code === 'SUPER_ADMIN'" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog v-model="visible" :title="form.id ? '编辑角色' : '新增角色'" width="580px">
      <el-form label-width="90px">
        <el-form-item label="角色名称" required><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="角色编码" required><el-input v-model="form.code" :disabled="isEditingSuperAdmin" /></el-form-item>
        <el-form-item label="角色说明"><el-input v-model="form.description" type="textarea" /></el-form-item>
        <el-form-item label="功能权限">
          <el-tree
            ref="treeRef"
            :data="permissionTree"
            node-key="id"
            show-checkbox
            default-expand-all
          />
        </el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" :disabled="isEditingSuperAdmin" /></el-form-item>
      </el-form>
      <template #footer><el-button @click="visible=false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存权限</el-button></template>
    </el-dialog>
  </div>
</template>
