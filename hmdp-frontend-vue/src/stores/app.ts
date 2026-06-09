import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useAppStore = defineStore('app', () => {
  const city = ref('杭州')
  const location = ref({ x: 120.149, y: 30.316 })

  const setLocation = (x: number, y: number) => {
    location.value = { x, y }
  }

  return { city, location, setLocation }
})
