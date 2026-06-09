<script setup lang="ts">
import type { Blog } from '@/types'
import { firstImage, formatDate } from '@/utils/format'

defineProps<{ blog: Blog }>()
defineEmits<{ click: [blog: Blog]; like: [blog: Blog] }>()
</script>

<template>
  <article class="blog-card" @click="$emit('click', blog)">
    <van-image
      class="blog-cover"
      width="100%"
      height="190"
      fit="cover"
      radius="16 16 0 0"
      :src="firstImage(blog.images)"
    />
    <div class="blog-body">
      <h3 class="line-clamp-2">{{ blog.title }}</h3>
      <p class="line-clamp-2">{{ blog.content }}</p>
      <div class="blog-footer">
        <div class="author">
          <van-image round width="24" height="24" fit="cover" :src="blog.icon" />
          <span>{{ blog.name || '探店达人' }}</span>
        </div>
        <button
          class="like-button"
          :class="{ active: blog.isLike }"
          @click.stop="$emit('like', blog)"
        >
          <van-icon :name="blog.isLike ? 'good-job' : 'good-job-o'" />
          {{ blog.liked }}
        </button>
      </div>
      <span class="blog-date">{{ formatDate(blog.createTime) }}</span>
    </div>
  </article>
</template>

<style scoped lang="scss">
.blog-card {
  overflow: hidden;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 5px 20px rgb(0 0 0 / 5%);

  .blog-cover {
    display: block;
  }

  .blog-body {
    position: relative;
    padding: 12px;
  }

  h3 {
    min-height: 42px;
    margin: 0;
    font-size: 15px;
    line-height: 1.4;
  }

  p {
    margin: 7px 0 12px;
    color: #777;
    font-size: 12px;
    line-height: 1.45;
  }

  .blog-footer,
  .author {
    display: flex;
    align-items: center;
  }

  .blog-footer {
    justify-content: space-between;
  }

  .author {
    min-width: 0;
    gap: 6px;
    color: #666;
    font-size: 12px;

    span {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
  }

  .like-button {
    display: flex;
    align-items: center;
    gap: 4px;
    padding: 0;
    color: #777;
    background: transparent;
    border: 0;

    &.active {
      color: #ff5a36;
    }
  }

  .blog-date {
    display: block;
    margin-top: 8px;
    color: #aaa;
    font-size: 10px;
  }
}
</style>
