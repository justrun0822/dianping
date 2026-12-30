<script setup lang="ts">
import { computed } from 'vue'
import type { Voucher } from '@/types'
import { formatPrice } from '@/utils/format'

const props = defineProps<{ voucher: Voucher; loading?: boolean }>()
defineEmits<{ seckill: [voucher: Voucher] }>()

const isSeckill = computed(() => props.voucher.type === 1)

const state = computed(() => {
  if (!isSeckill.value) {
    return { text: '到店核销', disabled: true }
  }
  const now = Date.now()
  const begin = props.voucher.beginTime ? new Date(props.voucher.beginTime.replace(' ', 'T')).getTime() : 0
  const end = props.voucher.endTime ? new Date(props.voucher.endTime.replace(' ', 'T')).getTime() : Infinity
  if ((props.voucher.stock ?? 0) <= 0) return { text: '已售罄', disabled: true }
  if (now < begin) return { text: '未开始', disabled: true }
  if (now > end) return { text: '已结束', disabled: true }
  return { text: '立即抢购', disabled: false }
})
</script>

<template>
  <article class="voucher-card">
    <div class="voucher-value">
      <span>¥</span>
      <strong>{{ formatPrice(voucher.payValue) }}</strong>
      <small>抵 ¥{{ formatPrice(voucher.actualValue) }}</small>
    </div>
    <div class="voucher-main">
      <h3>{{ voucher.title }}</h3>
      <p>{{ voucher.subTitle || '全场通用 · 节假日可用' }}</p>
      <span v-if="isSeckill">剩余 {{ voucher.stock ?? 0 }} 张</span>
      <span v-else>普通优惠券 · 到店可用</span>
    </div>
    <van-button
      class="seckill-button"
      round
      size="small"
      type="primary"
      :loading="loading"
      :disabled="state.disabled"
      @click="$emit('seckill', voucher)"
    >
      {{ state.text }}
    </van-button>
  </article>
</template>

<style scoped lang="scss">
.voucher-card {
  position: relative;
  display: grid;
  grid-template-columns: 82px 1fr auto;
  align-items: center;
  gap: 12px;
  min-height: 108px;
  padding: 14px;
  overflow: hidden;
  background: linear-gradient(135deg, #fff9f5, #fff);
  border: 1px solid #ffe1d7;
  border-radius: 16px;

  &::before,
  &::after {
    position: absolute;
    left: 80px;
    width: 16px;
    height: 16px;
    content: '';
    background: #f7f7f7;
    border-radius: 50%;
  }

  &::before {
    top: -8px;
  }

  &::after {
    bottom: -8px;
  }

  .voucher-value {
    display: flex;
    flex-direction: column;
    align-items: center;
    color: #ff4f2e;

    span {
      margin-right: 42px;
      font-size: 14px;
    }

    strong {
      margin-top: -11px;
      font-size: 32px;
      line-height: 1;
    }

    small {
      margin-top: 7px;
      color: #999;
      font-size: 11px;
    }
  }

  .voucher-main {
    min-width: 0;

    h3 {
      margin: 0;
      font-size: 15px;
    }

    p {
      margin: 7px 0;
      color: #777;
      font-size: 12px;
    }

    span {
      color: #ff7a45;
      font-size: 11px;
    }
  }

  .seckill-button {
    padding: 0 13px;
  }
}
</style>
