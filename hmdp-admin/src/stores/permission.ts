import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
export const usePermissionStore = defineStore('permission', () => {
  const permissions = ref<string[]>(['*'])
  const can = computed(() => (code: string) => permissions.value.includes('*') || permissions.value.includes(code))
  return { permissions, can }
})
