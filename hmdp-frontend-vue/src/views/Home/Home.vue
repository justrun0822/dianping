<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import BottomTabbar from '@/components/BottomTabbar.vue'
import ShopCard from '@/components/ShopCard.vue'
import BlogCard from '@/components/BlogCard.vue'
import { getShopTypes, getShopsByType } from '@/api/shop'
import { getHotBlogs, toggleBlogLike } from '@/api/blog'
import { mockBlogs, mockShops, mockShopTypes } from '@/mock/data'
import type { Blog, Shop, ShopType } from '@/types'
import { useAppStore } from '@/stores/app'
import { mockEnabled } from '@/config/runtime'

const router = useRouter()
const appStore = useAppStore()
const types = ref<ShopType[]>(mockEnabled ? mockShopTypes : [])
const shops = ref<Shop[]>(mockEnabled ? mockShops : [])
const blogs = ref<Blog[]>(mockEnabled ? mockBlogs : [])
const keyword = ref('')
const banners = [
  {
    image: 'https://images.unsplash.com/photo-1555396273-367ea4eb4db5?auto=format&fit=crop&w=1100&q=85',
    tag: '夏日寻味',
    title: '城市新店首发',
    subtitle: '人气套餐低至 7 折',
  },
  {
    image: 'https://images.unsplash.com/photo-1504674900247-0877df9cc836?auto=format&fit=crop&w=1100&q=85',
    tag: '周末灵感',
    title: '今晚吃点好的',
    subtitle: '精选口碑餐厅限时特惠',
  },
]
const typeIcons = ['fire-o', 'video-o', 'hotel-o', 'smile-o', 'bag-o', 'flower-o', 'photo-o', 'music-o']

onMounted(async () => {
  try {
    types.value = (await getShopTypes()).slice(0, 8)
    shops.value = await getShopsByType(types.value[0]?.id || 1, 1)
    blogs.value = await getHotBlogs(1)
  } catch {
    types.value = mockEnabled ? mockShopTypes : []
    shops.value = mockEnabled ? mockShops : []
    blogs.value = mockEnabled ? mockBlogs : []
  }
})

const search = () => router.push({ path: '/shops', query: { keyword: keyword.value } })
const openType = (type: ShopType) =>
  router.push({ path: '/shops', query: { typeId: String(type.id), title: type.name } })

const likeHomeBlog = async (blog: Blog) => {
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
</script>

<template>
  <div class="page home-page">
    <header class="home-header">
      <div class="location-row">
        <button class="location">
          <van-icon name="location" />
          <strong>{{ appStore.city }}</strong>
          <van-icon name="arrow-down" size="12" />
        </button>
        <div class="header-actions">
          <van-icon name="scan" />
          <van-icon name="bell" badge="3" />
        </div>
      </div>
      <van-search
        v-model="keyword"
        shape="round"
        placeholder="搜索商户、地点、探店笔记"
        background="transparent"
        @search="search"
      />
    </header>

    <van-swipe class="hero-swipe" :autoplay="4200" indicator-color="#fff">
      <van-swipe-item v-for="banner in banners" :key="banner.title">
        <div class="hero" :style="{ backgroundImage: `url(${banner.image})` }">
          <div class="hero-overlay">
            <span>{{ banner.tag }}</span>
            <h2>{{ banner.title }}</h2>
            <p>{{ banner.subtitle }}</p>
          </div>
        </div>
      </van-swipe-item>
    </van-swipe>

    <section class="category-grid">
      <button v-for="(type, index) in types" :key="type.id" @click="openType(type)">
        <span :class="`tone-${(index % 4) + 1}`">
          <van-icon :name="typeIcons[index] || 'apps-o'" />
        </span>
        {{ type.name }}
      </button>
    </section>

    <section class="quick-deals">
      <div @click="router.push('/vouchers/1')">
        <span>限时秒杀</span>
        <strong>大牌券 5 折抢</strong>
        <van-icon name="clock-o" />
      </div>
      <div @click="router.push('/nearby')">
        <span>附近好店</span>
        <strong>步行 10 分钟</strong>
        <van-icon name="guide-o" />
      </div>
    </section>

    <section class="recommend-section page-section">
      <div class="section-heading">
        <div>
          <small>RECOMMENDED</small>
          <h2>热门探店</h2>
        </div>
        <span @click="router.push('/blogs')">查看更多 <van-icon name="arrow" /></span>
      </div>
      <div class="blog-list home-blog-list">
        <BlogCard
          v-for="blog in blogs.slice(0, 3)"
          :key="blog.id"
          :blog="blog"
          @click="router.push(`/blog/${blog.id}`)"
          @like="likeHomeBlog"
        />
      </div>
    </section>

    <section class="recommend-section page-section">
      <div class="section-heading">
        <div>
          <small>SHOPPING</small>
          <h2>为你推荐</h2>
        </div>
        <span @click="router.push('/shops')">查看全部 <van-icon name="arrow" /></span>
      </div>
      <div class="shop-list">
        <ShopCard
          v-for="shop in shops"
          :key="shop.id"
          :shop="shop"
          @click="router.push(`/shop/${shop.id}`)"
        />
      </div>
    </section>

    <BottomTabbar />
  </div>
</template>

<style scoped lang="scss">
.home-page {
  background: #f7f7f7;

  .home-header {
    position: sticky;
    z-index: 10;
    top: 0;
    padding: 12px 12px 5px;
    color: #fff;
    background: linear-gradient(135deg, #ff7043, #ff4f2e);
  }

  .location-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0 8px;
  }

  .location {
    display: flex;
    align-items: center;
    gap: 5px;
    padding: 0;
    color: #fff;
    background: transparent;
    border: 0;
  }

  .header-actions {
    display: flex;
    gap: 20px;
    font-size: 21px;
  }

  :deep(.van-search__content) {
    background: #fff;
    box-shadow: 0 8px 18px rgb(173 46 18 / 14%);
  }

  .hero-swipe {
    margin: 14px 12px 0;
    overflow: hidden;
    border-radius: 20px;
  }

  .hero {
    height: 168px;
    background-position: center;
    background-size: cover;
  }

  .hero-overlay {
    display: flex;
    height: 100%;
    flex-direction: column;
    justify-content: center;
    padding: 24px;
    color: #fff;
    background: linear-gradient(90deg, rgb(23 12 8 / 72%), transparent 80%);

    span {
      width: fit-content;
      padding: 3px 8px;
      font-size: 11px;
      background: #ff5a36;
      border-radius: 5px;
    }

    h2 {
      margin: 10px 0 4px;
      font-size: 25px;
    }

    p {
      margin: 0;
      font-size: 13px;
    }
  }

  .category-grid {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    gap: 18px 8px;
    margin: 14px 12px;
    padding: 18px 10px;
    background: #fff;
    border-radius: 18px;

    button {
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 8px;
      padding: 0;
      color: #555;
      font-size: 12px;
      background: transparent;
      border: 0;
    }

    button > span {
      display: grid;
      width: 48px;
      height: 48px;
      place-items: center;
      font-size: 25px;
      border-radius: 17px;
    }

    .tone-1 { color: #ff5a36; background: #fff0eb; }
    .tone-2 { color: #8b5cf6; background: #f1ebff; }
    .tone-3 { color: #f59e0b; background: #fff6dd; }
    .tone-4 { color: #10b981; background: #e7faf3; }
  }

  .quick-deals {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 10px;
    margin: 0 12px;

    div {
      position: relative;
      min-height: 92px;
      padding: 16px;
      overflow: hidden;
      background: linear-gradient(135deg, #fff1e9, #fff);
      border-radius: 16px;

      &:last-child {
        background: linear-gradient(135deg, #e9f8ff, #fff);
      }
    }

    span,
    strong {
      display: block;
    }

    span {
      margin-bottom: 6px;
      font-size: 16px;
      font-weight: 700;
    }

    strong {
      color: #ff5a36;
      font-size: 12px;
    }

    i {
      position: absolute;
      right: 12px;
      bottom: 8px;
      color: rgb(255 90 54 / 25%);
      font-size: 43px;
    }
  }

  .recommend-section {
    margin-top: 12px;
    padding-top: 0;

    .section-heading {
      small {
        color: #ff7a45;
        font-size: 9px;
        font-weight: 800;
        letter-spacing: 2px;
      }

      h2 {
        margin-top: 2px;
      }
    }
  }

  .home-blog-list,
  .shop-list {
    display: grid;
    gap: 12px;
  }
}
</style>
