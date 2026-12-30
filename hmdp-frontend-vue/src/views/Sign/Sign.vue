<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { showSuccessToast } from 'vant'
import BottomTabbar from '@/components/BottomTabbar.vue'
import { getSignCount, getSignMonthDays, signToday } from '@/api/user'

const now = new Date()
const year = now.getFullYear()
const month = now.getMonth()
const today = now.getDate()
const days = new Date(year, month + 1, 0).getDate()
const startWeek = new Date(year, month, 1).getDay()
const signed = ref<number[]>([])
const continuous = ref(0)
const signing = ref(false)
const isSigned = computed(() => signed.value.includes(today))
const calendar = computed(() => [
  ...Array.from({ length: startWeek }, () => null),
  ...Array.from({ length: days }, (_, index) => index + 1),
])

const loadSignStatus = async () => {
  const [countResult, monthResult] = await Promise.allSettled([
    getSignCount(),
    getSignMonthDays(),
  ])
  if (countResult.status === 'fulfilled') {
    continuous.value = countResult.value
  }
  if (monthResult.status === 'fulfilled') {
    signed.value = monthResult.value
  }
}

onMounted(loadSignStatus)

const sign = async () => {
  if (isSigned.value || signing.value) return
  signing.value = true
  try {
    await signToday()
    if (!signed.value.includes(today)) {
      signed.value = [...signed.value, today].sort((a, b) => a - b)
    }
    try {
      continuous.value = await getSignCount()
    } catch {
      continuous.value += 1
    }
    showSuccessToast('签到成功，积分 +5')
  } catch {
    // Error toast is already handled by the request client; do not fake success.
  } finally {
    signing.value = false
  }
}
</script>

<template>
  <div class="page sign-page">
    <section class="sign-hero">
      <small>DAILY CHECK-IN</small>
      <h1>{{ month + 1 }} 月签到</h1>
      <p>坚持一点点，发现生活更多惊喜</p>
      <div class="streak-card">
        <div><strong>{{ continuous }}</strong><span>连续签到/天</span></div>
        <div><strong>{{ signed.length * 5 }}</strong><span>本月积分</span></div>
      </div>
    </section>

    <section class="calendar-card">
      <div class="calendar-heading">
        <strong>{{ year }} 年 {{ month + 1 }} 月</strong>
        <span>已签到 {{ signed.length }} 天</span>
      </div>
      <div class="week-row">
        <span v-for="week in ['日', '一', '二', '三', '四', '五', '六']" :key="week">{{ week }}</span>
      </div>
      <div class="calendar-grid">
        <div
          v-for="(day, index) in calendar"
          :key="index"
          :class="{ signed: day && signed.includes(day), today: day === today, empty: !day }"
        >
          <span v-if="day">{{ day }}</span>
          <van-icon v-if="day && signed.includes(day)" name="success" />
        </div>
      </div>
      <van-button
        block
        round
        size="large"
        type="primary"
        :loading="signing"
        :disabled="isSigned"
        @click="sign"
      >
        {{ isSigned ? '今日已签到' : '立即签到 +5 积分' }}
      </van-button>
    </section>

    <section class="sign-tips">
      <div><van-icon name="gift-o" /><span><b>连续 7 天</b>额外获得 30 积分</span></div>
      <div><van-icon name="coupon-o" /><span><b>积分兑换</b>商户优惠券与限定权益</span></div>
    </section>
    <BottomTabbar />
  </div>
</template>

<style scoped lang="scss">
.sign-page {
  background: #f7f7f7;

  .sign-hero {
    padding: 34px 22px 60px;
    color: #fff;
    background:
      radial-gradient(circle at 80% 15%, rgb(255 221 139 / 45%), transparent 26%),
      linear-gradient(145deg, #ff7a45, #f0442b);
    border-radius: 0 0 32px 32px;

    small {
      font-size: 9px;
      font-weight: 800;
      letter-spacing: 3px;
      opacity: 0.72;
    }

    h1 {
      margin: 8px 0 5px;
      font-size: 30px;
    }

    p {
      margin: 0;
      font-size: 13px;
      opacity: 0.84;
    }
  }

  .streak-card {
    display: grid;
    grid-template-columns: 1fr 1fr;
    margin-top: 24px;
    padding: 14px;
    background: rgb(255 255 255 / 13%);
    border: 1px solid rgb(255 255 255 / 15%);
    border-radius: 17px;
    backdrop-filter: blur(6px);

    div {
      display: flex;
      flex-direction: column;
      align-items: center;

      &:first-child {
        border-right: 1px solid rgb(255 255 255 / 25%);
      }
    }

    strong {
      font-size: 28px;
    }

    span {
      font-size: 11px;
      opacity: 0.8;
    }
  }

  .calendar-card {
    position: relative;
    margin: -34px 12px 12px;
    padding: 18px;
    background: #fff;
    border-radius: 20px;
    box-shadow: 0 10px 30px rgb(58 33 25 / 8%);
  }

  .calendar-heading {
    display: flex;
    justify-content: space-between;
    margin-bottom: 18px;

    span {
      color: #999;
      font-size: 12px;
    }
  }

  .week-row,
  .calendar-grid {
    display: grid;
    grid-template-columns: repeat(7, 1fr);
    gap: 7px;
    text-align: center;
  }

  .week-row {
    margin-bottom: 9px;
    color: #aaa;
    font-size: 11px;
  }

  .calendar-grid {
    margin-bottom: 20px;

    div {
      position: relative;
      display: grid;
      aspect-ratio: 1;
      place-items: center;
      font-size: 12px;
      background: #fafafa;
      border-radius: 10px;

      &.signed {
        color: #ff5a36;
        font-weight: 700;
        background: #fff0eb;
      }

      &.today {
        outline: 2px solid #ff7043;
      }

      &.empty {
        background: transparent;
      }

      i {
        position: absolute;
        right: 2px;
        bottom: 1px;
        font-size: 8px;
      }
    }
  }

  .sign-tips {
    display: grid;
    gap: 10px;
    margin: 12px;

    div {
      display: flex;
      align-items: center;
      gap: 12px;
      padding: 14px 16px;
      color: #777;
      font-size: 12px;
      background: #fff;
      border-radius: 15px;
    }

    i {
      color: #ff7043;
      font-size: 24px;
    }

    b {
      display: block;
      margin-bottom: 3px;
      color: #333;
      font-size: 14px;
    }
  }
}
</style>
