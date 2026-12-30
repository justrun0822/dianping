<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showLoadingToast, showSuccessToast, showToast } from 'vant'
import VoucherCard from '@/components/VoucherCard.vue'
import BlogCard from '@/components/BlogCard.vue'
import { getShopBlogs } from '@/api/blog'
import { getShopDetail } from '@/api/shop'
import { getShopVouchers, pollVoucherOrderStatus, seckillVoucher } from '@/api/voucher'
import { mockBlogs, mockShops, mockVouchers } from '@/mock/data'
import type { Blog, Shop, Voucher } from '@/types'
import { formatScore, splitImages } from '@/utils/format'
import { mockEnabled } from '@/config/runtime'

const route = useRoute()
const router = useRouter()
const id = Number(route.params.id)
const mockShop = mockShops.find((item) => item.id === id) || mockShops[0]
const shop = ref<Shop | null>(mockEnabled ? mockShop : null)
const vouchers = ref<Voucher[]>(mockEnabled ? mockVouchers : [])
const blogs = ref<Blog[]>(mockEnabled ? mockBlogs.filter((item) => item.shopId === id) : [])
const favorite = ref(false)
const buying = ref<number>()
const gallery = computed(() => shop.value ? splitImages(shop.value.images) : [])

onMounted(async () => {
  try {
    shop.value = await getShopDetail(id)
  } catch {}
  try {
    vouchers.value = await getShopVouchers(id)
  } catch {}
  try {
    blogs.value = await getShopBlogs(id, 1)
  } catch {
    if (mockEnabled && !blogs.value.length) blogs.value = mockBlogs.slice(0, 2)
  }
})

const buy = async (voucher: Voucher) => {
  buying.value = voucher.id
  try {
    const orderId = await seckillVoucher(voucher.id)
    const toast = showLoadingToast({
      message: `已受理(${orderId})，确认订单中...`,
      forbidClick: true,
      duration: 0,
    })
    try {
      const outcome = await pollVoucherOrderStatus(orderId)
      toast.close()
      if (outcome.status === 'SUCCEEDED') {
        if (typeof voucher.stock === 'number' && voucher.stock > 0) {
          voucher.stock -= 1
        }
        showSuccessToast(`抢购成功，订单号 ${orderId}`)
      } else if (outcome.status === 'FAILED') {
        showFailToast('下单失败，名额已释放，请重试')
      } else {
        showToast(`订单 ${orderId} 正在处理中，请稍后刷新查看`)
      }
    } catch {
      toast.close()
      showToast(`订单 ${orderId} 已提交，请稍后查询结果`)
    }
  } finally {
    buying.value = undefined
  }
}
</script>

<template>
  <div class="page-no-tabbar detail-page">
    <div class="hero">
      <van-swipe height="265" indicator-color="#fff">
        <van-swipe-item v-for="image in gallery" :key="image">
          <van-image width="100%" height="265" fit="cover" :src="image" />
        </van-swipe-item>
      </van-swipe>
      <button class="round-action back" @click="router.back()"><van-icon name="arrow-left" /></button>
      <button class="round-action collect" @click="favorite = !favorite">
        <van-icon :name="favorite ? 'star' : 'star-o'" :color="favorite ? '#ffb020' : '#fff'" />
      </button>
    </div>

    <section v-if="shop" class="shop-summary">
      <div class="summary-title">
        <h1>{{ shop.name }}</h1>
        <span>{{ shop.area }}</span>
      </div>
      <div class="score-line">
        <strong>{{ formatScore(shop.score).toFixed(1) }}</strong>
        <van-rate :model-value="formatScore(shop.score)" readonly allow-half size="15" color="#ff9f1c" />
        <span>{{ shop.comments }} 条评价</span>
        <span>人均 ¥{{ shop.avgPrice }}</span>
      </div>
      <div class="info-row">
        <van-icon name="location-o" />
        <span>{{ shop.address }}</span>
        <van-icon name="arrow" />
      </div>
      <div class="info-row">
        <van-icon name="clock-o" />
        <span>营业时间 {{ shop.openHours || '10:00-22:00' }}</span>
      </div>
      <div class="info-row">
        <van-icon name="phone-o" />
        <span>{{ shop.phone || '0571-88886666' }}</span>
        <b>拨打</b>
      </div>
    </section>

    <section v-if="shop" class="detail-section">
      <div class="section-heading">
        <h2>优惠团购</h2>
        <span @click="router.push(`/vouchers/${shop.id}`)">全部 <van-icon name="arrow" /></span>
      </div>
      <div class="voucher-list">
        <VoucherCard
          v-for="voucher in vouchers.slice(0, 2)"
          :key="voucher.id"
          :voucher="voucher"
          :loading="buying === voucher.id"
          @seckill="buy"
        />
      </div>
    </section>

    <section class="detail-section">
      <div class="section-heading">
        <h2>达人探店</h2>
        <span @click="router.push('/blogs')">更多笔记 <van-icon name="arrow" /></span>
      </div>
      <div class="blog-grid">
        <BlogCard
          v-for="blog in blogs.slice(0, 2)"
          :key="blog.id"
          :blog="blog"
          @click="router.push(`/blog/${blog.id}`)"
        />
      </div>
    </section>
  </div>
</template>

<style scoped lang="scss">
.detail-page {
  .hero {
    position: relative;
  }

  .round-action {
    position: absolute;
    z-index: 3;
    top: 18px;
    display: grid;
    width: 38px;
    height: 38px;
    place-items: center;
    color: #fff;
    font-size: 21px;
    background: rgb(0 0 0 / 32%);
    border: 0;
    border-radius: 50%;
    backdrop-filter: blur(7px);
  }

  .back { left: 14px; }
  .collect { right: 14px; }

  .shop-summary,
  .detail-section {
    margin: 12px;
    padding: 18px;
    background: #fff;
    border-radius: 18px;
  }

  .shop-summary {
    margin-top: -24px;
    position: relative;
    z-index: 2;
  }

  .summary-title {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;

    h1 {
      margin: 0;
      font-size: 22px;
    }

    span {
      padding: 4px 8px;
      color: #ff5a36;
      font-size: 11px;
      background: #fff0eb;
      border-radius: 5px;
    }
  }

  .score-line {
    display: flex;
    align-items: center;
    gap: 7px;
    margin: 12px 0 15px;
    color: #999;
    font-size: 12px;

    strong {
      color: #f08300;
      font-size: 18px;
    }
  }

  .info-row {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 11px 0;
    color: #555;
    font-size: 13px;
    border-top: 1px solid #f3f3f3;

    span {
      flex: 1;
    }

    b {
      color: #ff5a36;
    }
  }

  .voucher-list {
    display: grid;
    gap: 10px;
  }

  .blog-grid {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }
}
</style>
