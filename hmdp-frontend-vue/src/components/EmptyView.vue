<script setup lang="ts">
withDefaults(defineProps<{ text?: string; description?: string }>(), {
  text: '这里还没有内容',
  description: '去别处逛逛，发现更多本地好店',
})
</script>

<template>
  <div class="empty-view">
    <div class="empty-icon">
      <van-icon name="search" />
    </div>
    <strong>{{ text }}</strong>
    <span>{{ description }}</span>
  </div>
</template>

<style scoped lang="scss">
.empty-view {
  display: flex;
  min-height: 260px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #999;

  .empty-icon {
    display: grid;
    width: 72px;
    height: 72px;
    margin-bottom: 14px;
    place-items: center;
    color: #ff8a65;
    font-size: 34px;
    background: #fff2ed;
    border-radius: 50%;
  }

  strong {
    margin-bottom: 6px;
    color: #555;
    font-size: 16px;
  }

  span {
    font-size: 13px;
  }
}
</style>
