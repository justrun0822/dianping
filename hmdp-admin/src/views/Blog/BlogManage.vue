<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteBlog, getBlogPage, updateBlogStatus } from '@/api/blog'
import type { BlogItem } from '@/types/blog'

const list = ref<BlogItem[]>([])
const loading = ref(false)
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const query = reactive({ keyword: '', status: '' as '' | number })
const detailVisible = ref(false)
const current = ref<BlogItem | null>(null)

async function loadData() {
  loading.value = true
  try {
    const res = await getBlogPage({
      current: page.value,
      size: pageSize.value,
      keyword: query.keyword.trim() || undefined,
      status: query.status === '' ? undefined : query.status,
    })
    list.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadData()
}

function detail(row: BlogItem) {
  current.value = row
  detailVisible.value = true
}

async function audit(row: BlogItem, status: number) {
  const text = status === 1 ? '通过' : '驳回'
  try {
    await ElMessageBox.confirm(`确认${text}该篇探店笔记吗？`, '审核确认', { type: status === 1 ? 'success' : 'warning' })
  } catch {
    return
  }
  await updateBlogStatus(row.id, status)
  row.status = status
  ElMessage.success(`审核已${text}`)
}

async function remove(row: BlogItem) {
  try {
    await ElMessageBox.confirm(`确认删除笔记“${row.title}”吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  await deleteBlog(row.id)
  ElMessage.success('删除成功')
  await loadData()
}

onMounted(loadData)
</script>

<template>
  <div>
    <h1 class="page-title">探店笔记管理</h1>
    <SearchForm>
      <el-form-item label="关键词"><el-input v-model="query.keyword" clearable placeholder="标题 / 作者" @keyup.enter="search" /></el-form-item>
      <el-form-item label="审核状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:140px"><el-option label="待审核" :value="0" /><el-option label="已通过" :value="1" /><el-option label="已驳回" :value="2" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search" @click="search">查询</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="笔记列表" @refresh="loadData"><template #tip>共 {{ total }} 篇笔记</template></TableToolbar>
      <el-table v-loading="loading" :data="list" stripe>
        <el-table-column label="内容" min-width="300">
          <template #default="{ row }">
            <div style="display:flex;gap:12px">
              <img v-if="row.images" :src="row.images.split(',')[0]" class="blog-thumb">
              <div><strong>{{ row.title }}</strong><div style="color:#8a94a6;margin-top:5px">{{ row.content?.slice(0, 80) }}</div></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="userName" label="作者" width="110" />
        <el-table-column prop="shopName" label="关联商户" width="150" />
        <el-table-column prop="liked" label="点赞" width="80" />
        <el-table-column prop="comments" label="评论" width="80" />
        <el-table-column label="审核状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" type="audit" /></template></el-table-column>
        <el-table-column prop="createTime" label="发布时间" width="180" />
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="detail(row)">查看</el-button>
            <el-button link type="success" @click="audit(row, 1)">通过</el-button>
            <el-button link type="warning" @click="audit(row, 2)">驳回</el-button>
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
    <el-drawer v-model="detailVisible" title="笔记详情" size="480px">
      <template v-if="current">
        <h2>{{ current.title }}</h2>
        <p style="color:#8a94a6">作者：{{ current.userName }} · {{ current.createTime }}</p>
        <el-image v-if="current.images" :src="current.images.split(',')[0]" fit="cover" style="width:100%;height:260px;border-radius:10px" />
        <p style="line-height:1.8;white-space:pre-line">{{ current.content }}</p>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="关联商户">{{ current.shopName }}</el-descriptions-item>
          <el-descriptions-item label="互动数据">{{ current.liked }} 点赞 / {{ current.comments }} 评论</el-descriptions-item>
        </el-descriptions>
      </template>
    </el-drawer>
  </div>
</template>
