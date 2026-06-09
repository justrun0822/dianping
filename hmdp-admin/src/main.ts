import { createApp } from 'vue'
import ElementPlus from 'element-plus'
import 'element-plus/dist/index.css'
import * as ElementPlusIconsVue from '@element-plus/icons-vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import './styles/global.scss'
import AppBreadcrumb from '@/components/AppBreadcrumb.vue'
import AppHeader from '@/components/AppHeader.vue'
import AppSidebar from '@/components/AppSidebar.vue'
import SearchForm from '@/components/SearchForm.vue'
import StatusTag from '@/components/StatusTag.vue'
import TableToolbar from '@/components/TableToolbar.vue'
import UploadImage from '@/components/UploadImage.vue'

const app = createApp(App)
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {
  app.component(key, component)
}
Object.entries({
  AppBreadcrumb,
  AppHeader,
  AppSidebar,
  SearchForm,
  StatusTag,
  TableToolbar,
  UploadImage,
}).forEach(([name, component]) => app.component(name, component))

app.use(createPinia())
app.use(router)
app.use(ElementPlus)
app.mount('#app')
