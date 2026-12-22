<script setup lang="ts">
import { computed, ref, watch, defineAsyncComponent } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { onClickOutside, useWindowScroll } from '@vueuse/core'
import { ChevronUp, CircleDollarSign, CloudUpload, History, House, LogOut, Search, Star, UserRound, X } from 'lucide-vue-next'
import { ElDialog } from 'element-plus'
import 'element-plus/es/components/dialog/style/css'
import Avatar from './components/Avatar.vue'
import { useAuth } from './auth'

const AuthForm = defineAsyncComponent(() => import('./components/AuthForm.vue'))
const auth = useAuth()
const route = useRoute()
const router = useRouter()
const { y } = useWindowScroll()
const home = computed(() => route.name === 'home')
const inSpace = computed(() => route.name === 'space')
const searchLabel = computed(() => (inSpace.value ? '搜索空间投稿' : '搜索视频标题或简介'))
const keyword = computed(() => {
  const value = route.query.keyword
  return (home.value || inSpace.value) && typeof value === 'string' ? value.trim().slice(0, 50) : ''
})
const draft = ref('')
function search(value: string) {
  draft.value = value.trim()
  if (!draft.value && !keyword.value) return
  const path = inSpace.value ? route.path : '/'
  void router.push({ path, query: { keyword: draft.value || undefined } })
}
const account = ref<HTMLElement>()
const menu = ref(false)
onClickOutside(account, () => (menu.value = false))
watch(
  () => route.fullPath,
  () => {
    menu.value = false
    draft.value = keyword.value
  },
  { immediate: true },
)
watch(
  () => auth.user,
  (user) => {
    if (!user && route.meta.requiresAuth) void router.replace('/')
  },
)
async function logout() {
  try {
    await auth.logout()
    menu.value = false
  } catch {
    /* 接口已显示原因 */
  }
}
function toTop() {
  window.scrollTo({ top: 0, behavior: 'smooth' })
}
</script>

<template>
  <header :class="{ overlay: home && y < 72 }">
    <div class="nav">
      <RouterLink class="logo" to="/" aria-label="哔哩哔哩首页">
        <svg
          viewBox="0 0 32 32"
          aria-hidden="true"
          fill="none"
          stroke="currentColor"
          stroke-width="2.8"
          stroke-linecap="round"
        >
          <path d="m10 3 5 5m7-5-5 5" />
          <rect x="2" y="8" width="28" height="21" rx="6" />
          <path d="m8 17 4-2m8 0 4 2m-11 5q3 3 6 0" /></svg
        ><span>bilibili</span>
      </RouterLink>
      <RouterLink class="nav-home" to="/"><House :size="17" /> 首页</RouterLink>
      <form class="video-search" role="search" :aria-label="searchLabel" @submit.prevent="search(draft)">
        <input
          v-model="draft"
          type="search"
          maxlength="50"
          enterkeyhint="search"
          :placeholder="searchLabel"
          :aria-label="searchLabel"
          @keydown.esc="!$event.isComposing && search('')"
        />
        <button v-if="draft || keyword" type="button" aria-label="清空搜索" @click="search('')">
          <X :size="16" />
        </button>
        <button type="submit" aria-label="搜索"><Search :size="19" /></button>
      </form>
      <div v-if="auth.user" ref="account" class="account">
        <button class="identity" :aria-expanded="menu" aria-label="用户菜单" @click="menu = !menu">
          <Avatar :user="auth.user" /><span>{{ auth.user.nickname }}</span>
        </button>
        <div v-if="menu" class="menu">
          <p><CircleDollarSign :size="18" /> 硬币 {{ auth.user.coin }}</p>
          <RouterLink :to="'/space/' + auth.user.id"><UserRound :size="18" /> 个人空间</RouterLink>
          <RouterLink to="/favorites"><Star :size="18" /> 我的收藏</RouterLink>
          <RouterLink to="/history"><History :size="18" /> 观看历史</RouterLink>
          <button @click="logout"><LogOut :size="18" /> 退出登录</button>
        </div>
      </div>
      <button v-else-if="route.name !== 'login'" class="signin" @click="auth.requireLogin">登录</button>
      <RouterLink class="upload" to="/creator/upload" aria-label="投稿"><CloudUpload :size="19" /><span>投稿</span></RouterLink>
    </div>
  </header>
  <div v-if="!home" class="spacer"></div>
  <RouterView v-slot="{ Component }">
    <KeepAlive include="Home">
      <component :is="Component" :key="route.path" v-bind="home || inSpace ? { keyword } : {}" />
    </KeepAlive>
  </RouterView>
  <ElDialog
    v-model="auth.dialog"
    width="min(92vw, 730px)"
    align-center
    destroy-on-close
    class="signin-dialog"
    aria-label="账号登录"
  >
    <div class="auth-box">
      <div class="art"></div>
      <div class="form-wrap"><AuthForm @success="auth.dialog = false" /></div>
    </div>
  </ElDialog>
  <button v-if="y > 600" class="totop" aria-label="回到顶部" @click="toTop"><ChevronUp /></button>
</template>

<style lang="scss">
#app > header {
  position: fixed;
  inset: 0 0 auto;
  z-index: 50;
  background: #fff;
  box-shadow: 0 2px 7px #001f4112;
  transition: background 0.2s;
}
.nav {
  width: min(94%, 1840px);
  margin: auto;
  display: flex;
  align-items: center;
  height: var(--header);
  gap: 26px;
}
.logo {
  font-size: 27px;
  letter-spacing: -1.7px;
  font-weight: 950;
  font-family: 'Arial Rounded MT Bold', Arial, sans-serif;
  color: var(--blue);
  transform: rotate(-3deg);
}
.logo svg {
  width: 32px;
  margin: -5px 6px 0 0;
}
.video-search {
  display: flex;
  align-items: center;
  flex: 1 1 480px;
  max-width: 520px;
  min-width: 0;
  margin-inline: auto;
  padding: 3px 4px 3px 14px;
  border: 1px solid var(--border);
  border-radius: 9px;
  color: #18191c;
  background: #f6f7f8;
  &:focus-within {
    background: white;
    border-color: var(--blue);
    box-shadow: 0 0 0 2px #00aeec26;
  }
  input {
    flex: 1;
    min-width: 0;
    border: 0;
    outline: 0;
    background: transparent;
    padding: 0;
    &::-webkit-search-cancel-button {
      display: none;
    }
  }
  button {
    flex: none;
    width: 30px;
    height: 30px;
    border-radius: 6px;
    color: #61666d;
    &:hover {
      color: #009ed7;
      background: #dff4fc;
    }
  }
}
.overlay .video-search {
  background: #fffffff2;
}
.nav > :not(.video-search) {
  flex: none;
}
.nav-home,
.identity,
.upload,
.menu > * {
  display: flex;
  align-items: center;
  gap: 7px;
}
.nav-home:hover,
.identity:hover {
  color: var(--blue);
}
#app > header.overlay {
  color: white;
  background: linear-gradient(#003a6780, transparent);
  box-shadow: none;
}
.overlay .logo {
  color: white;
}
.overlay .nav-home:hover,
.overlay .identity:hover {
  color: white;
  text-decoration: underline;
}
.signin {
  background: var(--blue);
  border-radius: 50%;
  width: 38px;
  height: 38px;
  color: white;
  font-size: 13px;
}
.overlay .signin {
  background: #fff;
  color: #009ed7;
}
.upload {
  border-radius: 8px;
  background: var(--pink);
  color: #fff;
  padding: 7px 23px;
}
.upload:hover {
  background: #ff8aae;
}
.account {
  position: relative;
}
.identity > span:last-child {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  max-width: 136px;
}
.menu {
  background: #fff;
  color: #18191c;
  position: absolute;
  right: 0;
  top: calc(100% + 12px);
  width: 165px;
  border-radius: 10px;
  padding: 8px;
  box-shadow: 0 6px 24px #16294624;
}
.menu > * {
  width: 100%;
  padding: 10px;
  gap: 11px;
  border-radius: 6px;
}
.menu p {
  color: #ea9e38;
}
.menu a:hover,
.menu button:hover {
  background: #f4f6f8;
}
.spacer {
  height: var(--header);
}
.signin-dialog.el-dialog {
  padding: 0;
  border-radius: 15px;
  overflow: hidden;
}
.signin-dialog .el-dialog__header {
  padding: 0;
}
.signin-dialog .el-dialog__headerbtn {
  z-index: 1;
}
.auth-box {
  display: grid;
  grid-template-columns: 40% 60%;
  min-height: 390px;
  background: white;
  border-radius: 15px;
  overflow: hidden;
}
.art {
  background: url('./assets/coast.webp') 75% center/cover;
}
.form-wrap {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 42px 24px;
  min-width: 0;
}
.totop {
  position: fixed;
  right: 15px;
  bottom: 40px;
  background: white;
  color: #61666d;
  border: 1px solid var(--border);
  border-radius: 9px;
  width: 40px;
  height: 40px;
  z-index: 12;
}
@media (max-width: 900px) {
  .identity > span:last-child {
    display: none;
  }
}
@media (max-width: 700px) {
  .nav {
    gap: 12px;
  }
  .logo {
    font-size: 22px;
  }
  .logo svg {
    width: 26px;
  }
  .nav-home,
  .art {
    display: none;
  }
  .upload {
    padding: 6px 13px;
  }
  .auth-box {
    display: block;
    min-height: 0;
  }
  .form-wrap {
    padding: 40px 22px;
  }
  .signin {
    width: 33px;
    height: 33px;
  }
}
@media (max-width: 520px) {
  .nav {
    gap: 8px;
  }
  .logo span,
  .upload span {
    display: none;
  }
  .logo svg {
    margin: 0;
  }
  .upload {
    padding: 7px;
  }
  .video-search {
    padding: 1px 2px 1px 9px;
    input::placeholder {
      font-size: 13px;
    }
  }
}
</style>
