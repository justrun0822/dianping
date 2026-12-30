<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteUser, getUserDetail, getUserPage, updateUserStatus } from '@/api/user'
import type { UserItem } from '@/types/user'

const query = reactive({ keyword: '', status: '' as '' | number })
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const loading = ref(false)
const users = ref<UserItem[]>([])
const dialogVisible = ref(false)
const current = ref<UserItem | null>(null)

async function loadData() {
  loading.value = true
  try {
    const res = await getUserPage({
      current: page.value,
      size: pageSize.value,
      keyword: query.keyword.trim() || undefined,
      status: query.status === '' ? undefined : query.status,
    })
    users.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadData()
}

function reset() {
  query.keyword = ''
  query.status = ''
  page.value = 1
  loadData()
}

async function showDetail(row: UserItem) {
  current.value = await getUserDetail(row.id)
  dialogVisible.value = true
}

async function toggleStatus(row: UserItem) {
  const nextStatus = row.status ? 0 : 1
  const action = nextStatus ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(`确认${action}用户“${row.nickName}”吗？`, '操作确认', { type: 'warning' })
  } catch {
    return
  }
  await updateUserStatus(row.id, nextStatus)
  row.status = nextStatus
  ElMessage.success(`${action}成功`)
}

async function remove(row: UserItem) {
  try {
    await ElMessageBox.confirm(`确认删除用户“${row.nickName}”吗？此操作不可恢复。`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteUser(row.id)
  ElMessage.success('删除成功')
  loadData()
}

onMounted(loadData)
</script>

<template>
  <div>
    <h1 class="page-title">用户管理</h1>
    <SearchForm>
      <el-form-item label="关键词"><el-input v-model="query.keyword" clearable placeholder="昵称 / 手机号" @keyup.enter="search" /></el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部状态" style="width: 140px">
          <el-option label="正常" :value="1" /><el-option label="已禁用" :value="0" />
        </el-select>
      </el-form-item>
      <el-form-item><el-button type="primary" icon="Search" @click="search">查询</el-button><el-button @click="reset">重置</el-button></el-form-item>
    </SearchForm>
    <el-card class="content-card" shadow="never">
      <TableToolbar title="用户列表" @refresh="loadData"><template #tip>共 {{ total }} 位用户</template></TableToolbar>
      <el-table v-loading="loading" :data="users" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column label="用户" min-width="190">
          <template #default="{ row }"><div style="display:flex;align-items:center;gap:10px"><el-avatar :src="row.icon" /><span>{{ row.nickName }}</span></div></template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="150" />
        <el-table-column prop="createTime" label="注册时间" width="180" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="showDetail(row)">详情</el-button>
            <el-button link :type="row.status ? 'warning' : 'success'" @click="toggleStatus(row)">{{ row.status ? '禁用' : '启用' }}</el-button>
            <el-button link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        class="pagination"
        background
        layout="total, sizes, prev, pager, next"
        :total="total"
        @current-change="loadData"
        @size-change="search"
      />
    </el-card>
    <el-dialog v-model="dialogVisible" title="用户详情" width="520px">
      <el-descriptions v-if="current" :column="1" border>
        <el-descriptions-item label="用户ID">{{ current.id }}</el-descriptions-item>
        <el-descriptions-item label="昵称">{{ current.nickName }}</el-descriptions-item>
        <el-descriptions-item label="手机号">{{ current.phone }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ current.role || 'USER' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ current.status ? '正常' : '已禁用' }}</el-descriptions-item>
        <el-descriptions-item label="注册时间">{{ current.createTime }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>
