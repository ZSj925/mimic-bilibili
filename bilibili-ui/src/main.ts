import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHistory } from 'vue-router'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import './style.scss'
import App from './App.vue'
import Home from './views/Home.vue'
import { useAuth } from './auth'

const app = createApp(App).use(createPinia())
const auth = useAuth()
const sessionReady = auth.restore().catch(() => {})
const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/', name: 'home', component: Home },
    { path: '/video/:id(\\d+)', name: 'video', component: () => import('./views/Watch.vue') },
    { path: '/space/:id(\\d+)', name: 'space', component: () => import('./views/Space.vue') },
    {
      path: '/creator/upload',
      name: 'upload',
      component: () => import('./views/Upload.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/favorites',
      name: 'favorites',
      component: () => import('./views/Library.vue'),
      meta: { requiresAuth: true },
    },
    {
      path: '/history',
      name: 'history',
      component: () => import('./views/Library.vue'),
      meta: { requiresAuth: true },
    },
    { path: '/login', name: 'login', component: () => import('./views/Login.vue') },
    { path: '/:pathMatch(.*)*', component: () => import('./views/NotFound.vue') },
  ],
  scrollBehavior: (_to, _from, position) => position || { top: 0 },
})
router.beforeEach(async (to) => {
  if (to.meta.requiresAuth || to.name === 'login') {
    await sessionReady
    if (to.meta.requiresAuth && !auth.user) return { name: 'login', query: { next: String(to.name) } }
    if (to.name === 'login' && auth.user) return '/'
  }
  document.title = '黄瓜小站 · 视频社区'
})
app.use(router).mount('#app')
