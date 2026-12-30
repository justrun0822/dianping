import { defineStore } from 'pinia'
import { computed, ref } from 'vue'

export const usePermissionStore = defineStore('permission', () => {
  const permissions = ref<string[]>([])

  const can = computed(() => (code?: string) => {
    if (!code) return true
    if (permissions.value.includes('*')) return true
    if (permissions.value.includes(code)) return true
    const colonIndex = code.indexOf(':')
    if (colonIndex > 0 && permissions.value.includes(code.slice(0, colonIndex))) {
      return true
    }
    return false
  })

  return { permissions, can }
})
