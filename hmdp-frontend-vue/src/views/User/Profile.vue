<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import BottomTabbar from '@/components/BottomTabbar.vue'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

onMounted(async () => {
  if (userStore.user) return
  try {
    await userStore.fetchUser()
  } catch {}
})

const exit = async () => {
  await userStore.logout()
  router.replace('/login')
}

const menus = [
  { name: '我的探店', icon: 'notes-o', color: '#ff7043', path: '/blogs' },
  { name: '我的关注', icon: 'friends-o', color: '#8b5cf6', path: '/follow' },
  { name: '我的优惠券', icon: 'coupon-o', color: '#f59e0b', path: '/vouchers/1' },
  { name: '我的签到', icon: 'calendar-o', color: '#10b981', path: '/sign' },
  { name: '发布笔记', icon: 'edit', color: '#06b6d4', path: '/blog/publish' },
  { name: '附近好店', icon: 'location-o', color: '#ef4444', path: '/nearby' },
]
</script>

<template>
  <div class="page profile-page">
    <header class="profile-hero">
      <div class="hero-actions">
        <van-icon name="setting-o" />
        <van-icon name="bell" badge="2" />
      </div>
      <div class="user-row">
        <van-image
          round
          width="76"
          height="76"
          fit="cover"
          :src="userStore.user?.icon || ''"
        />
        <div>
          <h1>{{ userStore.user?.nickName || '加载中' }}</h1>
          <p>{{ userStore.user?.phone || '' }}</p>
          <span>普通会员 · 再消费 2 次升级</span>
        </div>
        <van-icon name="arrow" />
      </div>
      <div class="stats">
        <div><strong>12</strong><span>关注</span></div>
        <div><strong>28</strong><span>粉丝</span></div>
        <div><strong>368</strong><span>获赞</span></div>
        <div><strong>85</strong><span>积分</span></div>
      </div>
    </header>

    <section class="member-card">
      <div>
        <small>HMDP MEMBER</small>
        <strong>城市生活会员</strong>
        <span>每月领取专属优惠券</span>
      </div>
      <button>查看权益</button>
    </section>

    <section class="menu-card">
      <button v-for="menu in menus" :key="menu.name" @click="router.push(menu.path)">
        <span :style="{ color: menu.color, backgroundColor: `${menu.color}18` }">
          <van-icon :name="menu.icon" />
        </span>
        {{ menu.name }}
      </button>
    </section>

    <section class="service-card">
      <div class="section-heading"><h2>更多服务</h2></div>
      <van-cell title="浏览历史" icon="clock-o" is-link />
      <van-cell title="收藏店铺" icon="star-o" is-link />
      <van-cell title="联系客服" icon="service-o" is-link />
      <van-cell title="意见反馈" icon="edit" is-link />
    </section>

    <van-button class="logout-button" block round @click="exit">退出登录</van-button>
    <BottomTabbar />
  </div>
</template>

<style scoped lang="scss">
.profile-page {
  .profile-hero {
    padding: 18px 18px 28px;
    color: #fff;
    background:
      radial-gradient(circle at 75% 15%, rgb(255 218 128 / 40%), transparent 28%),
      linear-gradient(145deg, #ff7444, #ef3c28);
    border-radius: 0 0 30px 30px;
  }

  .hero-actions {
    display: flex;
    justify-content: flex-end;
    gap: 20px;
    font-size: 21px;
  }

  .user-row {
    display: flex;
    align-items: center;
    gap: 14px;
    margin-top: 20px;

    > div {
      min-width: 0;
      flex: 1;
    }

    h1 {
      margin: 0;
      font-size: 22px;
    }

    p {
      margin: 6px 0;
      font-size: 12px;
      opacity: 0.76;
    }

    span {
      padding: 3px 8px;
      font-size: 10px;
      background: rgb(255 255 255 / 16%);
      border-radius: 8px;
    }
  }

  .stats {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    margin-top: 25px;
    text-align: center;

    div {
      display: flex;
      flex-direction: column;
      gap: 3px;
    }

    strong {
      font-size: 18px;
    }

    span {
      font-size: 11px;
      opacity: 0.75;
    }
  }

  .member-card {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin: 12px;
    padding: 18px;
    color: #f8e4be;
    background: linear-gradient(135deg, #33291f, #5a4632);
    border-radius: 18px;

    div {
      display: flex;
      flex-direction: column;
      gap: 4px;
    }

    small {
      font-size: 9px;
      letter-spacing: 2px;
      opacity: 0.65;
    }

    strong {
      font-size: 17px;
    }

    span {
      font-size: 11px;
      opacity: 0.72;
    }

    button {
      padding: 7px 11px;
      color: #4d3928;
      font-size: 11px;
      background: #f4d7a3;
      border: 0;
      border-radius: 12px;
    }
  }

  .menu-card {
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    gap: 12px;
    margin: 12px;
    padding: 17px 8px;
    background: #fff;
    border-radius: 18px;

    button {
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 8px;
      color: #555;
      font-size: 11px;
      background: transparent;
      border: 0;
    }

    span {
      display: grid;
      width: 45px;
      height: 45px;
      place-items: center;
      font-size: 23px;
      border-radius: 15px;
    }
  }

  .service-card {
    margin: 12px;
    padding: 16px 10px 5px;
    background: #fff;
    border-radius: 18px;

    .section-heading {
      padding: 0 6px;
      margin-bottom: 5px;
    }

    :deep(.van-cell) {
      padding: 14px 7px;
    }
  }

  .logout-button {
    width: calc(100% - 24px);
    margin: 18px 12px;
    color: #ff5a36;
    border: 0;
  }
}
</style>
