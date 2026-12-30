<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showFailToast, showLoadingToast, showSuccessToast, showToast } from 'vant'
import VoucherCard from '@/components/VoucherCard.vue'
import EmptyView from '@/components/EmptyView.vue'
import { getShopVouchers, pollVoucherOrderStatus, seckillVoucher } from '@/api/voucher'
import { mockVouchers } from '@/mock/data'
import type { Voucher } from '@/types'
import { mockEnabled } from '@/config/runtime'

const route = useRoute()
const router = useRouter()
const shopId = computed(() => Number(route.params.shopId || 1))
const vouchers = ref<Voucher[]>([])
const buying = ref<number>()

const countdownMillis = computed(() => {
  const now = Date.now()
  const activeEnds = vouchers.value
    .filter((v) => v.type === 1 && v.endTime)
    .map((v) => Date.parse(v.endTime!.replace(' ', 'T')))
    .filter((ts) => Number.isFinite(ts) && ts > now)
  if (!activeEnds.length) return 0
  return Math.min(...activeEnds) - now
})

const loadVouchers = async () => {
  try {
    vouchers.value = await getShopVouchers(shopId.value)
  } catch {
    vouchers.value = mockEnabled ? mockVouchers : []
  }
}

onMounted(loadVouchers)
watch(shopId, loadVouchers)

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
  } catch {
    // Error toast is already displayed by request interceptor.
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
      <div v-if="countdownMillis > 0" class="countdown">
        <small>距最近一场结束</small>
        <van-count-down :time="countdownMillis">
          <template #default="timeData">
            <b>{{ String(timeData.days * 24 + timeData.hours).padStart(2, '0') }}</b> :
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
        <p>1. 抢购成功后订单会异步创建，系统会自动确认最终下单状态。</p>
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
      min-width: 29px;
      height: 29px;
      padding: 0 4px;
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
