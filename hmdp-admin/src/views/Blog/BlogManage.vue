<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { mockBlogs } from '@/mock/data'

const list = ref([...mockBlogs])
const query = reactive({ keyword: '', status: '' as '' | number })
const detailVisible = ref(false)
const current = ref(mockBlogs[0])
const filtered = computed(() => list.value.filter((item) => (!query.keyword || item.title.includes(query.keyword) || item.userName.includes(query.keyword)) && (query.status === '' || item.status === query.status)))
function detail(row: typeof mockBlogs[number]) { current.value = row; detailVisible.value = true }
async function audit(row: typeof mockBlogs[number], status: number) {
  const text = status === 1 ? '通过' : '驳回'
  await ElMessageBox.confirm(`确认${text}该篇探店笔记吗？`, '审核确认', { type: status === 1 ? 'success' : 'warning' })
  row.status = status
  ElMessage.success(`审核已${text}`)
}
</script>

<template>
  <div>
    <h1 class="page-title">探店笔记管理</h1>
    <SearchForm>
      <el-form-item label="关键词"><el-input v-model="query.keyword" clearable placeholder="标题 / 作者" /></el-form-item>
      <el-form-item label="审核状态"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:140px"><el-option label="待审核" :value="0" /><el-option label="已通过" :value="1" /><el-option label="已驳回" :value="2" /></el-select></el-form-item>
      <el-form-item><el-button type="primary" icon="Search">查询</el-button></el-form-item>
    </SearchForm>
    <el-card shadow="never">
      <TableToolbar title="笔记列表"><template #tip>待审核 {{ list.filter(item=>item.status===0).length }} 篇</template></TableToolbar>
      <el-table :data="filtered" stripe>
        <el-table-column label="内容" min-width="300"><template #default="{ row }"><div style="display:flex;gap:12px"><img :src="row.images" class="blog-thumb"><div><strong>{{ row.title }}</strong><div style="color:#8a94a6;margin-top:5px">{{ row.content }}</div></div></div></template></el-table-column>
        <el-table-column prop="userName" label="作者" width="110" />
        <el-table-column prop="shopName" label="关联商户" width="150" />
        <el-table-column prop="liked" label="点赞" width="80" />
        <el-table-column prop="comments" label="评论" width="80" />
        <el-table-column label="审核状态" width="100"><template #default="{ row }"><StatusTag :status="row.status" type="audit" /></template></el-table-column>
        <el-table-column prop="createTime" label="发布时间" width="180" />
        <el-table-column label="操作" width="220" fixed="right"><template #default="{ row }"><el-button link type="primary" @click="detail(row)">查看</el-button><el-button link type="success" @click="audit(row,1)">通过</el-button><el-button link type="warning" @click="audit(row,2)">驳回</el-button><el-button link type="danger" @click="list=list.filter(item=>item.id!==row.id)">删除</el-button></template></el-table-column>
      </el-table>
    </el-card>
    <el-drawer v-model="detailVisible" title="笔记详情" size="480px">
      <h2>{{ current.title }}</h2><p style="color:#8a94a6">作者：{{ current.userName }} · {{ current.createTime }}</p>
      <el-image :src="current.images" fit="cover" style="width:100%;height:260px;border-radius:10px" />
      <p style="line-height:1.8">{{ current.content }}</p>
      <el-descriptions :column="1" border><el-descriptions-item label="关联商户">{{ current.shopName }}</el-descriptions-item><el-descriptions-item label="互动数据">{{ current.liked }} 点赞 / {{ current.comments }} 评论</el-descriptions-item></el-descriptions>
    </el-drawer>
  </div>
</template>
