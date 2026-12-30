<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import BottomTabbar from '@/components/BottomTabbar.vue'
import BlogCard from '@/components/BlogCard.vue'
import { getBlogHotRank, toggleBlogLike } from '@/api/blog'
import { mockBlogs } from '@/mock/data'
import type { Blog, BlogHotRankType } from '@/types'
import { mockEnabled } from '@/config/runtime'

const router = useRouter()
const blogs = ref<Blog[]>([])
const current = ref(1)
const loading = ref(false)
const finished = ref(false)
const active = ref<BlogHotRankType>('day')

const rankTabs = [
  { label: '日榜', value: 'day' as const },
  { label: '周榜', value: 'week' as const },
  { label: '月榜', value: 'month' as const },
]

const activeLabel = computed(() => rankTabs.find(tab => tab.value === active.value)?.label ?? '日榜')

let fetching = false
let requestSeq = 0

const resetList = () => {
  requestSeq++
  fetching = false
  loading.value = false
  blogs.value = []
  current.value = 1
  finished.value = false
}

const load = async () => {
  if (fetching || finished.value) {
    loading.value = false
    return
  }
  const seq = requestSeq
  fetching = true
  loading.value = true
  try {
    const data = await getBlogHotRank(active.value, current.value)
    if (seq !== requestSeq) return
    blogs.value.push(...data)
    finished.value = data.length < 10
    current.value++
  } catch {
    if (seq !== requestSeq) return
    if (mockEnabled && current.value === 1) blogs.value = mockBlogs
    finished.value = true
  } finally {
    if (seq === requestSeq) {
      fetching = false
      loading.value = false
    }
  }
}

const reload = async () => {
  resetList()
  await load()
}

watch(active, reload)

const like = async (blog: Blog) => {
  const previous = Boolean(blog.isLike)
  blog.isLike = !previous
  blog.liked += previous ? -1 : 1
  try {
    await toggleBlogLike(blog.id)
  } catch {
    blog.isLike = previous
    blog.liked += previous ? 1 : -1
  }
}

onMounted(load)
</script>

<template>
  <div class="page blog-list-page">
    <header class="blog-header">
      <div>
        <small>CITY STORIES</small>
        <h1>发现好生活</h1>
        <p class="rank-hint">当前查看：{{ activeLabel }}</p>
      </div>
      <button @click="router.push('/blog/publish')"><van-icon name="edit" /></button>
    </header>

    <van-tabs v-model:active="active" sticky offset-top="0" swipeable class="rank-tabs">
      <van-tab
        v-for="tab in rankTabs"
        :key="tab.value"
        :title="tab.label"
        :name="tab.value"
      />
    </van-tabs>

    <van-list
      v-model:loading="loading"
      :finished="finished"
      :immediate-check="false"
      finished-text="已经看到底啦"
      @load="load"
    >
      <div class="masonry">
        <BlogCard
          v-for="blog in blogs"
          :key="blog.id"
          :blog="blog"
          @click="router.push(`/blog/${blog.id}`)"
          @like="like"
        />
      </div>
    </van-list>
    <BottomTabbar />
  </div>
</template>

<style scoped lang="scss">
.blog-list-page {
  .blog-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 20px 18px 12px;
    background: #fff;

    small {
      color: #ff7043;
      font-size: 9px;
      font-weight: 800;
      letter-spacing: 2px;
    }

    h1 {
      margin: 2px 0 0;
      font-size: 25px;
    }

    .rank-hint {
      margin: 6px 0 0;
      color: #999;
      font-size: 12px;
    }

    button {
      display: grid;
      width: 42px;
      height: 42px;
      place-items: center;
      color: #fff;
      font-size: 20px;
      background: linear-gradient(135deg, #ff7a45, #ff4e2e);
      border: 0;
      border-radius: 15px;
    }
  }

  :deep(.rank-tabs .van-tabs__nav) {
    background: #fff;
  }

  .masonry {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 11px;
    padding: 12px;
  }
}
</style>
