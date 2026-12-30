<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast, showLoadingToast, showSuccessToast } from 'vant'
import BottomTabbar from '@/components/BottomTabbar.vue'
import { publishBlog } from '@/api/blog'
import { searchShopsByName } from '@/api/shop'
import { deleteUploadedAsset, extractUploadedUrl, uploadAsset } from '@/api/upload'
import { mockEnabled } from '@/config/runtime'
import { mockShops } from '@/mock/data'
import type { Shop } from '@/types'
import { splitImages } from '@/utils/format'

interface UploadedPreview {
  id?: number
  url: string
}

const router = useRouter()
const title = ref('')
const content = ref('')
const selectedShop = ref<Shop | null>(mockEnabled ? mockShops[0] ?? null : null)
const images = ref<UploadedPreview[]>([])
const uploading = ref(false)
const publishing = ref(false)
const showShopPicker = ref(false)
const shopKeyword = ref('')
const shopOptions = ref<Shop[]>([])
const loadingShops = ref(false)
const tagList = ['美食', '咖啡', '甜品', '夜宵', '约会', '亲子', '商圈', '打卡']
const activeTags = ref<string[]>(['本地生活'])

const canPublish = computed(() =>
  title.value.trim().length > 0
  && content.value.trim().length > 0
  && images.value.length > 0
  && selectedShop.value !== null,
)

const loadShopOptions = async () => {
  loadingShops.value = true
  try {
    shopOptions.value = await searchShopsByName(shopKeyword.value.trim() || undefined, 1)
  } catch {
    shopOptions.value = mockEnabled ? mockShops : []
  } finally {
    loadingShops.value = false
  }
}

const openShopPicker = () => {
  showShopPicker.value = true
  loadShopOptions()
}

const chooseShop = (shop: Shop) => {
  selectedShop.value = shop
  showShopPicker.value = false
}

const pickImages = async () => {
  const input = document.createElement('input')
  input.type = 'file'
  input.accept = 'image/jpeg,image/png,image/webp'
  input.multiple = true
  input.onchange = async () => {
    const files = Array.from(input.files || [])
    if (!files.length) return
    uploading.value = true
    const toast = showLoadingToast({ message: '正在上传图片...', forbidClick: true, duration: 0 })
    try {
      for (const file of files.slice(0, 9 - images.value.length)) {
        const uploaded = await uploadAsset(file)
        const url = extractUploadedUrl(uploaded)
        const id = typeof uploaded === 'string' ? undefined : uploaded.id
        images.value.push({ id, url })
      }
    } catch {
      showFailToast('图片上传失败，请检查图片格式和大小')
    } finally {
      toast.close()
      uploading.value = false
    }
  }
  input.click()
}

const removeImage = async (index: number) => {
  const [removed] = images.value.splice(index, 1)
  if (removed?.id) {
    try {
      await deleteUploadedAsset(removed.id)
    } catch {
      // Deletion failure does not block removing the local preview.
    }
  }
}

const toggleTag = (tag: string) => {
  if (activeTags.value.includes(tag)) {
    activeTags.value = activeTags.value.filter(item => item !== tag)
  } else {
    activeTags.value.push(tag)
  }
}

const submit = async () => {
  if (!title.value.trim() || !content.value.trim()) {
    showFailToast('请填写标题和正文')
    return
  }
  if (!images.value.length) {
    showFailToast('请至少上传一张探店图片')
    return
  }
  if (!selectedShop.value) {
    showFailToast('请选择关联店铺')
    openShopPicker()
    return
  }
  publishing.value = true
  const toast = showLoadingToast({ message: '发布中...', forbidClick: true, duration: 0 })
  try {
    const payload = {
      title: title.value.trim(),
      content: content.value.trim(),
      images: images.value.map(item => item.url).join(','),
      shopId: selectedShop.value.id,
    }
    const id = await publishBlog(payload)
    showSuccessToast('发布成功')
    router.replace(`/blog/${id}`)
  } catch {
    // Error toast is already displayed by the shared request client.
  } finally {
    toast.close()
    publishing.value = false
  }
}
</script>

<template>
  <div class="page-no-tabbar publish-page">
    <van-nav-bar title="发布笔记" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <button class="publish-top-btn" :disabled="!canPublish || uploading || publishing" @click="submit">
          发布
        </button>
      </template>
    </van-nav-bar>

    <section class="hero-card">
      <small>SHARE YOUR STORY</small>
      <h1>写下这次探店发现</h1>
      <p>记录美食、店铺和你的真实感受，让更多人发现好生活。</p>
    </section>

    <section class="form-card">
      <van-field v-model="title" label="标题" placeholder="取一个吸引人的标题" maxlength="30" />
      <van-field
        v-model="content"
        label="正文"
        type="textarea"
        rows="7"
        autosize
        maxlength="500"
        show-word-limit
        placeholder="写下店铺环境、口味、价格、推荐理由等"
      />

      <div class="section-title">
        <h2>添加图片（必选）</h2>
        <span>{{ images.length }}/9</span>
      </div>
      <div class="image-grid">
        <button
          v-if="images.length < 9"
          class="upload-card"
          :disabled="uploading || publishing"
          @click="pickImages"
        >
          <van-icon name="plus" />
          <span>添加图片</span>
        </button>
        <div v-for="(image, index) in images" :key="image.url + index" class="image-card">
          <van-image :src="image.url" fit="cover" radius="14" width="100%" height="100%" />
          <button class="remove-img" type="button" @click="removeImage(index)">
            <van-icon name="cross" />
          </button>
        </div>
      </div>

      <div class="section-title">
        <h2>关联店铺（必选）</h2>
        <span>提高推荐准确度</span>
      </div>
      <div class="shop-pick" @click="openShopPicker">
        <template v-if="selectedShop">
          <van-image round width="52" height="52" fit="cover" :src="splitImages(selectedShop.images)[0]" />
          <div>
            <strong>{{ selectedShop.name }}</strong>
            <p>{{ selectedShop.area || selectedShop.address || '点击更换关联店铺' }}</p>
          </div>
          <van-icon name="arrow" />
        </template>
        <template v-else>
          <van-icon name="shop-o" />
          <div>
            <strong>选择一个店铺</strong>
            <p>点击搜索并选择本次探店关联的商户</p>
          </div>
          <van-icon name="arrow" />
        </template>
      </div>

      <div class="section-title">
        <h2>推荐话题</h2>
        <span>选几个更容易被看到</span>
      </div>
      <div class="tag-cloud">
        <button
          v-for="tag in tagList"
          :key="tag"
          type="button"
          :class="{ active: activeTags.includes(tag) }"
          @click="toggleTag(tag)"
        >
          #{{ tag }}
        </button>
      </div>
    </section>

    <section class="tip-card">
      <van-icon name="info-o" />
      <p>建议标题简短有重点，正文包含体验、价格和推荐理由，系统会优先推荐优质内容。</p>
    </section>

    <van-popup v-model:show="showShopPicker" position="bottom" round :style="{ height: '70%' }">
      <div class="shop-picker-sheet">
        <div class="picker-header">
          <strong>选择关联店铺</strong>
          <van-icon name="cross" @click="showShopPicker = false" />
        </div>
        <van-search
          v-model="shopKeyword"
          shape="round"
          placeholder="输入店名搜索"
          @search="loadShopOptions"
          @clear="loadShopOptions"
        />
        <div class="picker-list">
          <div v-if="loadingShops" class="picker-empty">加载中...</div>
          <div v-else-if="!shopOptions.length" class="picker-empty">未找到匹配商户</div>
          <button
            v-for="shop in shopOptions"
            :key="shop.id"
            type="button"
            class="picker-item"
            :class="{ selected: selectedShop?.id === shop.id }"
            @click="chooseShop(shop)"
          >
            <van-image round width="44" height="44" fit="cover" :src="splitImages(shop.images)[0]" />
            <div>
              <strong>{{ shop.name }}</strong>
              <p>{{ shop.area ? `${shop.area} · ` : '' }}{{ shop.address }}</p>
            </div>
            <van-icon v-if="selectedShop?.id === shop.id" name="success" color="#ff5a36" />
          </button>
        </div>
      </div>
    </van-popup>

    <div class="bottom-spacer" />
    <BottomTabbar />
  </div>
</template>

<style scoped lang="scss">
.publish-page {
  .publish-top-btn {
    padding: 6px 13px;
    color: #fff;
    background: linear-gradient(135deg, #ff7a45, #ff4e2e);
    border: 0;
    border-radius: 14px;
    box-shadow: 0 8px 18px rgb(255 90 54 / 22%);

    &:disabled {
      opacity: 0.5;
    }
  }

  .hero-card,
  .form-card,
  .tip-card {
    margin: 12px;
    background: #fff;
    border-radius: 18px;
  }

  .hero-card {
    padding: 20px 18px;
    color: #fff;
    background:
      radial-gradient(circle at 85% 20%, rgb(255 226 164 / 40%), transparent 26%),
      linear-gradient(145deg, #ff7a45, #ff4e2e);

    small {
      font-size: 10px;
      font-weight: 800;
      letter-spacing: 2px;
      opacity: 0.75;
    }

    h1 {
      margin: 8px 0 6px;
      font-size: 26px;
    }

    p {
      margin: 0;
      font-size: 13px;
      line-height: 1.7;
      opacity: 0.92;
    }
  }

  .form-card {
    padding: 10px 12px 16px;
  }

  :deep(.van-field) {
    margin-top: 8px;
    background: #f8f8f8;
    border-radius: 14px;

    &::after {
      display: none;
    }
  }

  .section-title {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin: 18px 4px 10px;

    h2 {
      margin: 0;
      font-size: 16px;
    }

    span {
      color: #999;
      font-size: 12px;
    }
  }

  .image-grid {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 10px;
  }

  .upload-card,
  .image-card {
    position: relative;
    aspect-ratio: 1;
    overflow: hidden;
    border: 0;
    border-radius: 16px;
  }

  .upload-card {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 6px;
    color: #ff5a36;
    background: #fff1ec;

    span {
      font-size: 12px;
    }
  }

  .image-card {
    background: #f3f3f3;
  }

  .remove-img {
    position: absolute;
    top: 6px;
    right: 6px;
    display: grid;
    width: 22px;
    height: 22px;
    place-items: center;
    color: #fff;
    font-size: 12px;
    background: rgb(0 0 0 / 55%);
    border: 0;
    border-radius: 50%;
  }

  .shop-pick {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 14px;
    background: linear-gradient(135deg, #fff3ed, #fff);
    border-radius: 16px;

    > div {
      min-width: 0;
      flex: 1;
    }

    strong {
      display: block;
      font-size: 15px;
    }

    p {
      margin: 5px 0 0;
      color: #888;
      font-size: 12px;
    }
  }

  .tag-cloud {
    display: flex;
    flex-wrap: wrap;
    gap: 10px;

    button {
      padding: 7px 11px;
      color: #555;
      font-size: 12px;
      background: #f7f7f7;
      border: 0;
      border-radius: 999px;

      &.active {
        color: #ff5a36;
        background: #fff1ec;
      }
    }
  }

  .tip-card {
    display: flex;
    gap: 10px;
    margin-bottom: 20px;
    padding: 14px 16px;
    color: #8a6a4d;
    background: #fffaf3;

    p {
      margin: 0;
      font-size: 12px;
      line-height: 1.7;
    }
  }
}

.shop-picker-sheet {
  display: flex;
  height: 100%;
  flex-direction: column;
  padding: 16px 12px;

  .picker-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 0 4px 8px;
    font-size: 16px;
  }

  .picker-list {
    flex: 1;
    overflow-y: auto;
    display: grid;
    gap: 8px;
    padding-top: 6px;
  }

  .picker-empty {
    padding: 36px 0;
    color: #999;
    font-size: 13px;
    text-align: center;
  }

  .picker-item {
    display: flex;
    width: 100%;
    align-items: center;
    gap: 10px;
    padding: 10px 12px;
    text-align: left;
    background: #f9f9f9;
    border: 1px solid transparent;
    border-radius: 14px;

    &.selected {
      background: #fff4ef;
      border-color: #ff7a45;
    }

    > div {
      min-width: 0;
      flex: 1;
    }

    strong {
      display: block;
      font-size: 14px;
      color: #222;
    }

    p {
      margin: 4px 0 0;
      color: #888;
      font-size: 12px;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
  }
}
</style>
