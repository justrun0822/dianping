<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showSuccessToast } from 'vant'
import {
  createBlogComment,
  getBlogComments,
  getBlogDetail,
  getBlogLikes,
  toggleBlogLike,
} from '@/api/blog'
import { getFollowStatus, toggleFollow } from '@/api/follow'
import { mockBlogs } from '@/mock/data'
import { useUserStore } from '@/stores/user'
import type { Blog, BlogComment, UserInfo } from '@/types'
import { hasToken } from '@/utils/auth'
import { formatDate, splitImages } from '@/utils/format'
import { mockEnabled } from '@/config/runtime'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const id = computed(() => Number(route.params.id))
const blog = ref<Blog | null>(null)
const likedUsers = ref<UserInfo[]>([])
const comments = ref<BlogComment[]>([])
const commentPage = ref(1)
const hasMoreComments = ref(false)
const loadingComments = ref(false)
const commentText = ref('')
const submittingComment = ref(false)
const following = ref(false)
const images = computed(() => blog.value ? splitImages(blog.value.images) : [])
const formattedContent = computed(() =>
  (blog.value?.content || '').replace(/<br\s*\/?>/gi, '\n'),
)
const isAuthor = computed(() =>
  Boolean(blog.value && userStore.user && blog.value.userId === userStore.user.id),
)

const loadComments = async (reset = true) => {
  if (loadingComments.value) return
  if (reset) {
    commentPage.value = 1
    comments.value = []
  }
  loadingComments.value = true
  try {
    const list = await getBlogComments(id.value, commentPage.value)
    comments.value = reset ? list : [...comments.value, ...list]
    hasMoreComments.value = list.length >= 10
    if (list.length) commentPage.value++
  } catch {
    if (reset) comments.value = []
    hasMoreComments.value = false
  } finally {
    loadingComments.value = false
  }
}

const loadDetail = async () => {
  const blogId = id.value
  const mockBlog = mockBlogs.find((item) => item.id === blogId) || mockBlogs[0]
  blog.value = mockEnabled ? mockBlog : null
  likedUsers.value = []
  following.value = false
  try {
    blog.value = await getBlogDetail(blogId)
  } catch {}
  try {
    likedUsers.value = await getBlogLikes(blogId)
  } catch {}
  await loadComments(true)
  if (hasToken() && blog.value) {
    if (!userStore.user) {
      try {
        await userStore.fetchUser()
      } catch {}
    }
    if (!isAuthor.value) {
      try {
        following.value = await getFollowStatus(blog.value.userId)
      } catch {}
    }
  }
}

onMounted(loadDetail)
watch(id, loadDetail)

const like = async () => {
  if (!blog.value) return
  if (!hasToken()) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const old = Boolean(blog.value.isLike)
  blog.value.isLike = !old
  blog.value.liked += old ? -1 : 1
  try {
    await toggleBlogLike(id.value)
    likedUsers.value = await getBlogLikes(id.value)
  } catch {
    blog.value.isLike = old
    blog.value.liked += old ? 1 : -1
  }
}

const follow = async () => {
  if (!blog.value) return
  if (!hasToken()) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const next = !following.value
  try {
    await toggleFollow(blog.value.userId, next)
  } catch {
    return
  }
  following.value = next
  showSuccessToast(next ? '关注成功' : '已取消关注')
}

const submitComment = async () => {
  if (!blog.value) return
  if (!hasToken()) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  const trimmed = commentText.value.trim()
  if (!trimmed) {
    showFailToast('请输入评论内容')
    return
  }
  submittingComment.value = true
  try {
    await createBlogComment({ blogId: id.value, content: trimmed })
    commentText.value = ''
    blog.value.comments = (blog.value.comments || 0) + 1
    showSuccessToast('评论发布成功')
    await loadComments(true)
  } catch {
    // Error toast is already handled by request client.
  } finally {
    submittingComment.value = false
  }
}
</script>

<template>
  <div class="page-no-tabbar blog-detail-page">
    <van-nav-bar title="探店笔记" left-arrow fixed placeholder @click-left="router.back()" />
    <template v-if="blog">
      <section class="author-bar">
        <van-image round width="44" height="44" fit="cover" :src="blog.icon" />
        <div>
          <strong>{{ blog.name || '探店达人' }}</strong>
          <span>{{ formatDate(blog.createTime) }}发布</span>
        </div>
        <van-button
          v-if="!isAuthor"
          round
          size="small"
          :type="following ? 'default' : 'primary'"
          @click="follow"
        >
          {{ following ? '已关注' : '+ 关注' }}
        </van-button>
      </section>

      <section class="article">
        <h1>{{ blog.title }}</h1>
        <p style="white-space: pre-line">{{ formattedContent }}</p>
        <div class="article-images">
          <van-image
            v-for="image in images"
            :key="image"
            width="100%"
            fit="cover"
            radius="14"
            :src="image"
          />
        </div>
        <div class="topic-row">
          <span>#杭州探店</span>
          <span>#周末去哪儿</span>
          <span>#本地生活</span>
        </div>
      </section>

      <section class="like-section">
        <div class="section-heading">
          <h2>{{ blog.liked }} 人觉得很赞</h2>
        </div>
        <div class="avatar-stack">
          <van-image
            v-for="user in likedUsers.slice(0, 6)"
            :key="user.id"
            round
            width="34"
            height="34"
            fit="cover"
            :src="user.icon"
          />
          <span v-if="!likedUsers.length">成为第一个点赞的人</span>
        </div>
      </section>

      <section class="comment-section">
        <div class="section-heading">
          <h2>全部评论</h2>
          <span>{{ blog.comments || comments.length }} 条评论</span>
        </div>
        <div v-if="!comments.length" class="empty-comments">
          还没有评论，快来发表第一条真实体验吧
        </div>
        <div class="comment-card" v-for="comment in comments" :key="comment.id">
          <van-image round width="34" height="34" fit="cover" :src="comment.icon || blog.icon" />
          <div>
            <strong>{{ comment.nickName || '探店用户' }}</strong>
            <p>{{ comment.content }}</p>
            <small v-if="comment.createTime">{{ formatDate(comment.createTime) }}</small>
          </div>
        </div>
        <van-button
          v-if="hasMoreComments"
          block
          plain
          round
          size="small"
          type="primary"
          :loading="loadingComments"
          style="margin-top: 12px"
          @click="loadComments(false)"
        >
          加载更多评论
        </van-button>
      </section>

      <section class="related-shop" v-if="blog.shopId">
        <div class="section-heading">
          <h2>关联店铺</h2>
          <span @click="router.push(`/shop/${blog.shopId}`)">去看看 <van-icon name="arrow" /></span>
        </div>
        <div class="shop-link" @click="router.push(`/shop/${blog.shopId}`)">
          <van-icon name="shop-o" />
          <div>
            <strong>查看这篇笔记关联的店铺</strong>
            <p>了解更多店铺详情、优惠券和评分</p>
          </div>
          <van-icon name="arrow" />
        </div>
      </section>

      <footer class="detail-actions">
        <input
          v-model="commentText"
          class="comment-input"
          type="text"
          maxlength="255"
          placeholder="说点什么吧..."
          @keyup.enter="submitComment"
        />
        <van-button
          v-if="commentText.trim()"
          round
          size="small"
          type="primary"
          :loading="submittingComment"
          @click="submitComment"
        >
          发送
        </van-button>
        <button :class="{ active: blog.isLike }" @click="like">
          <van-icon :name="blog.isLike ? 'good-job' : 'good-job-o'" />
          {{ blog.liked }}
        </button>
        <button type="button"><van-icon name="chat-o" /> {{ blog.comments || comments.length }}</button>
      </footer>
    </template>
  </div>
</template>

<style scoped lang="scss">
.blog-detail-page {
  padding-bottom: 82px;

  .author-bar {
    display: flex;
    align-items: center;
    gap: 11px;
    padding: 16px;
    background: #fff;

    div {
      display: flex;
      min-width: 0;
      flex: 1;
      flex-direction: column;
      gap: 4px;
    }

    strong {
      font-size: 15px;
    }

    span {
      color: #999;
      font-size: 11px;
    }
  }

  .article,
  .like-section,
  .comment-section,
  .related-shop {
    padding: 18px 16px;
    background: #fff;
    border-top: 1px solid #f5f5f5;
  }

  .article {
    h1 {
      margin: 0 0 14px;
      font-size: 24px;
      line-height: 1.35;
    }

    > p {
      color: #444;
      font-size: 15px;
      line-height: 1.85;
      white-space: pre-line;
    }
  }

  .article-images {
    display: grid;
    gap: 10px;
    margin: 16px 0;
  }

  .topic-row {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;

    span {
      padding: 5px 9px;
      color: #ff5a36;
      font-size: 12px;
      background: #fff1ec;
      border-radius: 6px;
    }
  }

  .avatar-stack {
    display: flex;
    align-items: center;

    :deep(.van-image) {
      margin-right: -7px;
      border: 2px solid #fff;
    }

    span {
      color: #999;
      font-size: 13px;
    }
  }

  .empty-comments {
    padding: 16px 0;
    color: #999;
    font-size: 13px;
    text-align: center;
  }

  .comment-card {
    display: flex;
    gap: 10px;
    padding: 12px 0;
    border-top: 1px solid #f5f5f5;

    strong {
      display: block;
      margin-bottom: 4px;
      font-size: 13px;
    }

    p {
      margin: 0;
      color: #666;
      font-size: 13px;
      line-height: 1.6;
    }

    small {
      display: block;
      margin-top: 4px;
      color: #aaa;
      font-size: 11px;
    }
  }

  .shop-link {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 14px;
    background: linear-gradient(135deg, #fff3ed, #fff);
    border-radius: 16px;

    strong {
      display: block;
      font-size: 14px;
    }

    p {
      margin: 4px 0 0;
      color: #888;
      font-size: 12px;
    }
  }

  .detail-actions {
    position: fixed;
    z-index: 10;
    bottom: 0;
    left: 50%;
    display: flex;
    width: min(100%, 414px);
    align-items: center;
    gap: 12px;
    padding: 11px 14px calc(11px + env(safe-area-inset-bottom));
    background: #fff;
    box-shadow: 0 -8px 24px rgb(0 0 0 / 6%);
    transform: translateX(-50%);

    .comment-input {
      flex: 1;
      min-width: 0;
      padding: 9px 13px;
      color: #333;
      font-size: 13px;
      background: #f5f5f5;
      border: 0;
      border-radius: 20px;
      outline: none;
    }

    button:not(.van-button) {
      display: flex;
      align-items: center;
      gap: 3px;
      padding: 0;
      color: #555;
      background: transparent;
      border: 0;

      &.active {
        color: #ff5a36;
      }
    }
  }
}
</style>
