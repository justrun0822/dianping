<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import BottomTabbar from '@/components/BottomTabbar.vue'
import BlogCard from '@/components/BlogCard.vue'
import { getHotBlogs, toggleBlogLike } from '@/api/blog'
import { mockBlogs } from '@/mock/data'
import type { Blog } from '@/types'
import { mockEnabled } from '@/config/runtime'

const router = useRouter()
const blogs = ref<Blog[]>([])
const current = ref(1)
const loading = ref(false)
const finished = ref(false)
const active = ref(0)

const load = async () => {
  try {
    const data = await getHotBlogs(current.value)
    blogs.value.push(...data)
    finished.value = data.length < 5
  } catch {
    if (mockEnabled && current.value === 1) blogs.value = mockBlogs
    finished.value = true
  } finally {
    current.value++
    loading.value = false
  }
}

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
      </div>
      <button><van-icon name="photograph" /></button>
    </header>
    <van-tabs v-model:active="active" sticky offset-top="0">
      <van-tab title="热门探店" />
      <van-tab title="关注动态" />
      <van-tab title="最新发布" />
    </van-tabs>

    <van-list v-model:loading="loading" :finished="finished" finished-text="已经看到底啦" @load="load">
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

  .masonry {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 11px;
    padding: 12px;
  }
}
</style>
