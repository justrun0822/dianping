<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { mockUsers } from '@/mock/data'

const query = reactive({ keyword: '', status: '' as '' | number })
const page = ref(1)
const pageSize = ref(10)
const users = ref([...mockUsers])
const dialogVisible = ref(false)
const current = ref(mockUsers[0])

const filtered = computed(() => users.value.filter((item) => {
  const keywordMatch = !query.keyword || item.nickName.includes(query.keyword) || item.phone.includes(query.keyword)
  return keywordMatch && (query.status === '' || item.status === query.status)
}))

function reset() {
  query.keyword = ''
  query.status = ''
}

function showDetail(row: typeof mockUsers[number]) {
  current.value = row
  dialogVisible.value = true
}

async function toggleStatus(row: typeof mockUsers[number]) {
  const action = row.status ? '禁用' : '启用'
  await ElMessageBox.confirm(`确认${action}用户“${row.nickName}”吗？`, '操作确认', { type: 'warning' })
  row.status = row.status ? 0 : 1
  ElMessage.success(`${action}成功`)
}
</script>

<template>
  <div>
    <h1 class="page-title">用户管理</h1>
    <SearchForm>
      <el-form-item label="关键词"><el-input v-model="query.keyword" clearable placeholder="昵称 / 手机号" /></el-form-item>
      <el-form-item label="状态">
        <el-select v-model="query.status" clearable placeholder="全部状态" style="width: 140px">
          <el-option label="正常" :value="1" /><el-option label="已禁用" :value="0" />
        </el-select>
      </el-form-item>
      <el-form-item><el-button type="primary" icon="Search">查询</el-button><el-button @click="reset">重置</el-button></el-form-item>
    </SearchForm>
    <el-card class="content-card" shadow="never">
      <TableToolbar title="用户列表"><template #tip>共 {{ filtered.length }} 位用户</template></TableToolbar>
      <el-table :data="filtered" stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column label="用户" min-width="190">
          <template #default="{ row }"><div style="display:flex;align-items:center;gap:10px"><el-avatar :src="row.icon" /><span>{{ row.nickName }}</span></div></template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="150" />
        <el-table-column prop="createTime" label="注册时间" width="180" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" /></template></el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="showDetail(row)">详情</el-button>
            <el-button link :type="row.status ? 'danger' : 'success'" @click="toggleStatus(row)">{{ row.status ? '禁用' : '启用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-model:current-page="page" v-model:page-size="pageSize" class="pagination" background layout="total, sizes, prev, pager, next" :total="filtered.length" />
    </el-card>
    <el-dialog v-model="dialogVisible" title="用户详情" width="520px">
      <el-descriptions :column="1" border>
        <el-descriptions-item label="用户ID">{{ current.id }}</el-descriptions-item>
        <el-descriptions-item label="昵称">{{ current.nickName }}</el-descriptions-item>
        <el-descriptions-item label="手机号">{{ current.phone }}</el-descriptions-item>
        <el-descriptions-item label="注册时间">{{ current.createTime }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>
  </div>
</template>
