<script setup lang="ts">
import type { Shop } from '@/types'
import { firstImage, formatDistance, formatScore } from '@/utils/format'

defineProps<{ shop: Shop }>()
defineEmits<{ click: [shop: Shop] }>()
</script>

<template>
  <article class="shop-card" @click="$emit('click', shop)">
    <van-image
      class="shop-cover"
      width="108"
      height="108"
      fit="cover"
      radius="12"
      :src="firstImage(shop.images)"
    >
      <template #loading><van-loading type="spinner" size="20" /></template>
    </van-image>
    <div class="shop-info">
      <div class="shop-title">
        <h3>{{ shop.name }}</h3>
        <span v-if="formatDistance(shop.distance)">{{ formatDistance(shop.distance) }}</span>
      </div>
      <div class="rating-row">
        <van-rate
          :model-value="formatScore(shop.score)"
          readonly
          allow-half
          size="13"
          color="#ff9f1c"
          void-color="#ddd"
        />
        <b>{{ formatScore(shop.score).toFixed(1) }}</b>
        <span>{{ shop.comments ?? 0 }} 条评价</span>
      </div>
      <div class="shop-meta">
        <span>{{ shop.area || '热门商圈' }}</span>
        <span v-if="shop.avgPrice != null">人均 ¥{{ shop.avgPrice }}</span>
      </div>
      <p class="line-clamp-2">
        {{ shop.description || '本地人气好店，环境舒适，适合朋友聚会与周末打卡。' }}
      </p>
      <div class="shop-tag">
        <van-icon name="coupon-o" />
        <span>到店立减 · 新客专享</span>
      </div>
    </div>
  </article>
</template>

<style scoped lang="scss">
.shop-card {
  display: flex;
  gap: 12px;
  padding: 14px;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 4px 18px rgb(37 37 37 / 5%);

  .shop-cover {
    flex: 0 0 108px;
    overflow: hidden;
  }

  .shop-info {
    min-width: 0;
    flex: 1;
  }

  .shop-title {
    display: flex;
    align-items: flex-start;
    justify-content: space-between;
    gap: 8px;

    h3 {
      overflow: hidden;
      margin: 0;
      font-size: 16px;
      text-overflow: ellipsis;
      white-space: nowrap;
    }

    span {
      flex: none;
      color: #888;
      font-size: 12px;
    }
  }

  .rating-row {
    display: flex;
    align-items: center;
    gap: 5px;
    margin-top: 8px;
    font-size: 11px;

    b {
      color: #f08300;
    }

    span {
      color: #999;
    }
  }

  .shop-meta {
    display: flex;
    gap: 12px;
    margin-top: 7px;
    color: #666;
    font-size: 12px;
  }

  p {
    margin: 7px 0;
    color: #777;
    font-size: 12px;
    line-height: 1.5;
  }

  .shop-tag {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    padding: 3px 7px;
    color: #f05a35;
    font-size: 11px;
    background: #fff2ed;
    border-radius: 5px;
  }
}
</style>
