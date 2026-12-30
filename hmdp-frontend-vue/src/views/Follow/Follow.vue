<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import BlogCard from '@/components/BlogCard.vue'
import EmptyView from '@/components/EmptyView.vue'
import { getFollowBlogs, toggleBlogLike } from '@/api/blog'
import { getMyFollows, toggleFollow } from '@/api/follow'
import { mockFollowUsers } from '@/mock/data'
import type { Blog, FollowUser } from '@/types'
import { mockEnabled } from '@/config/runtime'

const router = useRouter()
const users = ref<FollowUser[]>([])
const feedBlogs = ref<Blog[]>([])
const feedMinTime = ref<number>(Date.now())
const feedOffset = ref<number>(0)
const feedFinished = ref(false)
const loadingFeed = ref(false)
const loadingUsers = ref(false)
const active = ref(0)

const loadFollows = async () => {
  loadingUsers.value = true
  try {
    const list = await getMyFollows()
    users.value = list.map((item) => ({ ...item, isFollow: true }))
  } catch {
    users.value = mockEnabled ? structuredClone(mockFollowUsers) : []
  } finally {
    loadingUsers.value = false
  }
}

let fetchingFeed = false

const loadFeed = async (reset = false) => {
  if (reset) {
    fetchingFeed = false
    loadingFeed.value = false
    feedBlogs.value = []
    feedMinTime.value = Date.now()
    feedOffset.value = 0
    feedFinished.value = false
  }
  if (fetchingFeed || feedFinished.value) {
    loadingFeed.value = false
    return
  }
  fetchingFeed = true
  loadingFeed.value = true
  try {
    const result = await getFollowBlogs(feedMinTime.value, feedOffset.value)
    const items = result?.list || []
    if (!items.length) {
      feedFinished.value = true
      return
    }
    feedBlogs.value.push(...items)
    feedMinTime.value = result.minTime
    feedOffset.value = result.offset
    if (items.length < 2) {
      feedFinished.value = true
    }
  } catch {
    feedFinished.value = true
  } finally {
    fetchingFeed = false
    loadingFeed.value = false
  }
}

const likeFeedBlog = async (blog: Blog) => {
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

const changeFollow = async (user: FollowUser) => {
  const next = !user.isFollow
  try {
    await toggleFollow(user.id, next)
  } catch {
    return
  }
  user.isFollow = next
  showSuccessToast(next ? '关注成功' : '已取消关注')
}

watch(active, (tab) => {
  if (tab === 0) {
    loadFollows()
  } else {
    loadFeed(true)
  }
})

onMounted(loadFollows)
</script>

<template>
  <div class="page-no-tabbar follow-page">
    <van-nav-bar title="我的关注" left-arrow fixed placeholder @click-left="router.back()" />
    <van-tabs v-model:active="active">
      <van-tab title="正在关注" />
      <van-tab title="关注动态" />
    </van-tabs>

    <div v-if="active === 0" class="follow-list">
      <article v-for="user in users" :key="user.id" class="follow-card">
        <van-image round width="56" height="56" fit="cover" :src="user.icon" />
        <div class="user-info">
          <strong>{{ user.nickName }}</strong>
          <span>热爱城市漫游与新店发现</span>
        </div>
        <van-button
          round
          size="small"
          :type="user.isFollow ? 'default' : 'primary'"
          @click="changeFollow(user)"
        >
          {{ user.isFollow ? '已关注' : '+ 关注' }}
        </van-button>
      </article>
      <EmptyView v-if="!loadingUsers && !users.length" text="你还没有关注任何人" />
    </div>

    <div v-else class="feed-list">
      <van-list
        v-model:loading="loadingFeed"
        :finished="feedFinished"
        :immediate-check="false"
        finished-text="没有更多关注动态了"
        @load="loadFeed(false)"
      >
        <div v-if="feedBlogs.length" class="feed-grid">
          <BlogCard
            v-for="blog in feedBlogs"
            :key="blog.id"
            :blog="blog"
            @click="router.push(`/blog/${blog.id}`)"
            @like="likeFeedBlog"
          />
        </div>
        <EmptyView v-else-if="feedFinished" text="关注的作者暂未发布新动态" />
      </van-list>
    </div>
  </div>
</template>

<style scoped lang="scss">
.follow-page {
  .follow-list,
  .feed-list {
    padding: 12px;
  }

  .follow-list {
    display: grid;
    gap: 10px;
  }

  .feed-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 11px;
  }

  .follow-card {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 16px;
    background: #fff;
    border-radius: 16px;
  }

  .user-info {
    min-width: 0;
    flex: 1;

    strong {
      display: block;
      font-size: 15px;
    }

    span {
      display: block;
      overflow: hidden;
      margin-top: 6px;
      color: #aaa;
      font-size: 12px;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
  }
}
</style>
