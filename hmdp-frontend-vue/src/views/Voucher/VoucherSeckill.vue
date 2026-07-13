<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast } from 'vant'
import VoucherCard from '@/components/VoucherCard.vue'
import EmptyView from '@/components/EmptyView.vue'
import { getShopVouchers, seckillVoucher } from '@/api/voucher'
import { mockVouchers } from '@/mock/data'
import type { Voucher } from '@/types'
import { mockEnabled } from '@/config/runtime'

const route = useRoute()
const router = useRouter()
const shopId = Number(route.params.shopId || 1)
const vouchers = ref<Voucher[]>([])
const buying = ref<number>()

onMounted(async () => {
  try {
    vouchers.value = await getShopVouchers(shopId)
  } catch {
    vouchers.value = mockEnabled ? mockVouchers : []
  }
})

const buy = async (voucher: Voucher) => {
  buying.value = voucher.id
  try {
    const orderId = await seckillVoucher(voucher.id)
    showSuccessToast(`已抢到，订单号 ${orderId}`)
  } finally {
    buying.value = undefined
  }
}
</script>

<template>
  <div class="page-no-tabbar voucher-page">
    <van-nav-bar title="限时秒杀" left-arrow fixed placeholder @click-left="router.back()" />
    <div class="seckill-hero">
      <span>FLASH SALE</span>
      <h1>好券限时抢</h1>
      <p>本地人气商户 · 每日精选优惠</p>
      <div class="countdown">
        <small>距本场结束</small>
        <van-count-down :time="8 * 60 * 60 * 1000">
          <template #default="timeData">
            <b>{{ String(timeData.hours).padStart(2, '0') }}</b> :
            <b>{{ String(timeData.minutes).padStart(2, '0') }}</b> :
            <b>{{ String(timeData.seconds).padStart(2, '0') }}</b>
          </template>
        </van-count-down>
      </div>
    </div>

    <div v-if="vouchers.length" class="voucher-list">
      <VoucherCard
        v-for="voucher in vouchers"
        :key="voucher.id"
        :voucher="voucher"
        :loading="buying === voucher.id"
        @seckill="buy"
      />
      <div class="rules">
        <h3>抢购须知</h3>
        <p>1. 抢购成功后订单会异步创建，请勿重复提交。</p>
        <p>2. 优惠券使用规则以商户详情为准，过期不退。</p>
        <p>3. 同一用户对同一秒杀券限购一张。</p>
      </div>
    </div>
    <EmptyView v-else text="暂无秒杀券" />
  </div>
</template>

<style scoped lang="scss">
.voucher-page {
  .seckill-hero {
    position: relative;
    min-height: 205px;
    padding: 32px 22px;
    color: #fff;
    overflow: hidden;
    background: linear-gradient(135deg, #ff7a45, #ef3924);
    border-radius: 0 0 28px 28px;

    &::after {
      position: absolute;
      right: -40px;
      bottom: -70px;
      width: 190px;
      height: 190px;
      content: '';
      border: 34px solid rgb(255 255 255 / 10%);
      border-radius: 50%;
    }

    > span {
      font-size: 10px;
      font-weight: 800;
      letter-spacing: 3px;
      opacity: 0.72;
    }

    h1 {
      margin: 10px 0 5px;
      font-size: 30px;
    }

    p {
      margin: 0;
      font-size: 13px;
      opacity: 0.85;
    }
  }

  .countdown {
    display: flex;
    align-items: center;
    gap: 12px;
    margin-top: 24px;

    small {
      font-size: 12px;
    }

    :deep(.van-count-down) {
      color: #fff;
    }

    b {
      display: inline-grid;
      width: 29px;
      height: 29px;
      place-items: center;
      color: #ef3924;
      background: #fff;
      border-radius: 7px;
    }
  }

  .voucher-list {
    display: grid;
    gap: 12px;
    padding: 14px 12px;
  }

  .rules {
    margin-top: 6px;
    padding: 16px;
    color: #777;
    font-size: 12px;
    line-height: 1.7;
    background: #fff;
    border-radius: 16px;

    h3 {
      margin: 0 0 8px;
      color: #333;
      font-size: 15px;
    }

    p {
      margin: 3px 0;
    }
  }
}
</style>
