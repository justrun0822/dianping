<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ShopCard from '@/components/ShopCard.vue'
import EmptyView from '@/components/EmptyView.vue'
import { getShopsByType, searchShopsByName } from '@/api/shop'
import { mockShops } from '@/mock/data'
import type { Shop } from '@/types'
import { mockEnabled } from '@/config/runtime'

const route = useRoute()
const router = useRouter()
const shops = ref<Shop[]>([])
const current = ref(1)
const loading = ref(false)
const finished = ref(false)
const refreshing = ref(false)
const keyword = computed(() => String(route.query.keyword || '').trim())
const typeId = computed(() => Number(route.query.typeId || 1))
const title = computed(() =>
  keyword.value ? `搜索：${keyword.value}` : String(route.query.title || '附近好店'),
)

let fetching = false

const load = async () => {
  if (fetching || finished.value) {
    loading.value = false
    refreshing.value = false
    return
  }
  fetching = true
  loading.value = true
  try {
    const data = keyword.value
      ? await searchShopsByName(keyword.value, current.value)
      : await getShopsByType(typeId.value, current.value)
    shops.value.push(...data)
    finished.value = data.length < (keyword.value ? 10 : 5)
    current.value++
  } catch {
    if (mockEnabled && current.value === 1) shops.value = mockShops
    finished.value = true
  } finally {
    fetching = false
    loading.value = false
    refreshing.value = false
  }
}

const refresh = () => {
  fetching = false
  finished.value = false
  current.value = 1
  shops.value = []
  load()
}
</script>

<template>
  <div class="page-no-tabbar shop-list-page">
    <van-nav-bar :title="title" left-arrow fixed placeholder @click-left="router.back()" />
    <div class="filter-bar">
      <span>智能排序 <van-icon name="arrow-down" /></span>
      <span>全城 <van-icon name="arrow-down" /></span>
      <span>筛选 <van-icon name="filter-o" /></span>
    </div>
    <van-pull-refresh v-model="refreshing" @refresh="refresh">
      <van-list
        v-model:loading="loading"
        :finished="finished"
        finished-text="没有更多好店了"
        @load="load"
      >
        <div v-if="shops.length" class="shop-list">
          <ShopCard
            v-for="shop in shops"
            :key="shop.id"
            :shop="shop"
            @click="router.push(`/shop/${shop.id}`)"
          />
        </div>
        <EmptyView v-else-if="finished" />
      </van-list>
    </van-pull-refresh>
  </div>
</template>

<style scoped lang="scss">
.shop-list-page {
  .filter-bar {
    position: sticky;
    z-index: 8;
    top: 46px;
    display: grid;
    grid-template-columns: repeat(3, 1fr);
    padding: 13px 0;
    color: #555;
    font-size: 13px;
    text-align: center;
    background: #fff;
    border-top: 1px solid #f7f7f7;
  }

  .shop-list {
    display: grid;
    gap: 12px;
    padding: 12px;
  }
}
</style>
