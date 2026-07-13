<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import { toggleFollow } from '@/api/follow'
import { mockFollowUsers } from '@/mock/data'
import type { FollowUser } from '@/types'
import { mockEnabled } from '@/config/runtime'

const router = useRouter()
const users = ref<FollowUser[]>(mockEnabled ? structuredClone(mockFollowUsers) : [])
const active = ref(0)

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
</script>

<template>
  <div class="page-no-tabbar follow-page">
    <van-nav-bar title="我的关注" left-arrow fixed placeholder @click-left="router.back()" />
    <van-tabs v-model:active="active">
      <van-tab title="正在关注" />
      <van-tab title="共同关注" />
      <van-tab title="推荐达人" />
    </van-tabs>

    <div class="follow-list">
      <article v-for="user in users" :key="user.id" class="follow-card">
        <van-image round width="56" height="56" fit="cover" :src="user.icon" />
        <div class="user-info">
          <strong>{{ user.nickName }}</strong>
          <p>{{ user.noteCount }} 篇探店笔记 · {{ user.commonCount }} 个共同关注</p>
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
    </div>
  </div>
</template>

<style scoped lang="scss">
.follow-page {
  .follow-list {
    display: grid;
    gap: 10px;
    padding: 12px;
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
      font-size: 15px;
    }

    p,
    span {
      overflow: hidden;
      margin: 5px 0;
      color: #888;
      font-size: 11px;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    span {
      color: #aaa;
    }
  }
}
</style>
