<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import BottomTabbar from '@/components/BottomTabbar.vue'
import ShopCard from '@/components/ShopCard.vue'
import { getShopsByType } from '@/api/shop'
import { mockShops } from '@/mock/data'
import type { Shop } from '@/types'
import { useAppStore } from '@/stores/app'
import { mockEnabled } from '@/config/runtime'

const router = useRouter()
const appStore = useAppStore()
const shops = ref<Shop[]>(mockEnabled ? mockShops : [])
const locating = ref(false)
const radius = ref(5)

const loadNearby = async () => {
  try {
    shops.value = await getShopsByType(
      1,
      1,
      appStore.location.x,
      appStore.location.y,
    )
  } catch {
    shops.value = mockEnabled ? mockShops : []
  }
}

const locate = () => {
  locating.value = true
  if (!navigator.geolocation) {
    locating.value = false
    return showToast('当前设备不支持定位，已使用杭州示例坐标')
  }
  navigator.geolocation.getCurrentPosition(
    (position) => {
      appStore.setLocation(position.coords.longitude, position.coords.latitude)
      locating.value = false
      showToast('定位成功')
      loadNearby()
    },
    () => {
      locating.value = false
      showToast('定位未授权，已使用杭州示例坐标')
    },
  )
}

onMounted(loadNearby)
</script>

<template>
  <div class="page nearby-page">
    <header class="nearby-header">
      <div>
        <small>AROUND YOU</small>
        <h1>附近好去处</h1>
        <p><van-icon name="location" /> {{ appStore.city }} · 当前定位附近</p>
      </div>
      <van-button round size="small" :loading="locating" icon="aim" @click="locate">
        重新定位
      </van-button>
    </header>

    <section class="map-placeholder">
      <div class="map-grid" />
      <div class="map-pin"><van-icon name="location" /></div>
      <span>你在这里</span>
      <i class="point p1" /><i class="point p2" /><i class="point p3" />
    </section>

    <div class="radius-row">
      <span>搜索范围</span>
      <button v-for="item in [1, 3, 5, 10]" :key="item" :class="{ active: radius === item }" @click="radius = item">
        {{ item }}km
      </button>
    </div>

    <div class="nearby-list">
      <ShopCard
        v-for="shop in shops"
        :key="shop.id"
        :shop="shop"
        @click="router.push(`/shop/${shop.id}`)"
      />
    </div>
    <BottomTabbar />
  </div>
</template>

<style scoped lang="scss">
.nearby-page {
  .nearby-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 22px 18px 14px;
    background: #fff;

    small {
      color: #ff7043;
      font-size: 9px;
      font-weight: 800;
      letter-spacing: 2px;
    }

    h1 {
      margin: 3px 0 6px;
      font-size: 25px;
    }

    p {
      margin: 0;
      color: #888;
      font-size: 12px;
    }
  }

  .map-placeholder {
    position: relative;
    height: 180px;
    margin: 0 12px;
    overflow: hidden;
    background: #e9ece6;
    border-radius: 20px;
  }

  .map-grid {
    position: absolute;
    inset: -30px;
    opacity: 0.7;
    background:
      linear-gradient(35deg, transparent 47%, #fff 48% 51%, transparent 52%),
      linear-gradient(145deg, transparent 47%, #fff 48% 51%, transparent 52%);
    background-size: 75px 75px;
  }

  .map-pin {
    position: absolute;
    top: 58px;
    left: 50%;
    display: grid;
    width: 46px;
    height: 46px;
    place-items: center;
    color: #fff;
    font-size: 25px;
    background: #ff5a36;
    border: 4px solid #fff;
    border-radius: 50% 50% 50% 0;
    box-shadow: 0 8px 22px rgb(255 90 54 / 35%);
    transform: translateX(-50%) rotate(-45deg);

    i {
      transform: rotate(45deg);
    }
  }

  .map-placeholder > span {
    position: absolute;
    top: 112px;
    left: 50%;
    padding: 4px 9px;
    font-size: 11px;
    background: #fff;
    border-radius: 8px;
    transform: translateX(-50%);
  }

  .point {
    position: absolute;
    width: 12px;
    height: 12px;
    background: #ffb020;
    border: 3px solid #fff;
    border-radius: 50%;
  }

  .p1 { top: 35px; left: 70px; }
  .p2 { right: 65px; bottom: 42px; }
  .p3 { bottom: 30px; left: 110px; }

  .radius-row {
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 14px 16px;

    span {
      margin-right: auto;
      font-size: 13px;
      font-weight: 700;
    }

    button {
      padding: 5px 9px;
      color: #888;
      font-size: 11px;
      background: #fff;
      border: 0;
      border-radius: 8px;

      &.active {
        color: #fff;
        background: #ff5a36;
      }
    }
  }

  .nearby-list {
    display: grid;
    gap: 12px;
    padding: 0 12px 18px;
  }
}
</style>
