<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { api } from '../api'
import { useAuth } from '../auth'
import { dateLabel } from '../format'
import type { Sort, User, Video } from '../types'
import Avatar from '../components/Avatar.vue'
import VideoOwnerActions from '../components/VideoOwnerActions.vue'
import VideoCard from '../components/VideoCard.vue'

const props = defineProps<{ keyword: string }>()
const route = useRoute()
const auth = useAuth()
const id = computed(() => String(route.params.id ?? ''))
const user = ref<User | null>(null)
const userLoading = ref(true),
  userError = ref(false)
const videos = ref<Video[]>([]),
  total = ref(0),
  pages = ref(0),
  page = ref(1)
const size = 20,
  sort = ref<Sort>('new')
const loading = ref(false),
  error = ref(false)
let userSeq = 0,
  videoSeq = 0

// 仅本人展示硬币；api 层已统一提示错误，这里只维护状态避免重复提示
const coin = computed(() => (auth.user && auth.user.id === id.value ? auth.user.coin : null))

async function loadUser() {
  const seq = ++userSeq
  userLoading.value = true
  userError.value = false
  try {
    const data = await api.user(id.value)
    if (seq === userSeq) user.value = data
  } catch {
    if (seq === userSeq) {
      user.value = null
      userError.value = true
    }
  } finally {
    if (seq === userSeq) userLoading.value = false
  }
}

async function loadVideos() {
  const seq = ++videoSeq
  loading.value = true
  error.value = false
  try {
    const data = await api.videos({
      page: page.value,
      size,
      sort: sort.value,
      userId: id.value,
      keyword: props.keyword || undefined,
    })
    if (seq !== videoSeq) return
    // 删除或编辑后，当前页可能已没有匹配的投稿。
    if (page.value > 1 && page.value > data.pages) {
      page.value = Math.max(1, data.pages)
      await loadVideos()
      return
    }
    videos.value = data.records
    total.value = data.total
    pages.value = data.pages
  } catch {
    if (seq === videoSeq) {
      videos.value = []
      total.value = 0
      pages.value = 0
      error.value = true
    }
  } finally {
    if (seq === videoSeq) loading.value = false
  }
}

function changeSort(value: Sort) {
  if (sort.value === value) return
  sort.value = value
  page.value = 1
  loadVideos()
}

function go(target: number) {
  if (target < 1 || target > pages.value || target === page.value) return
  page.value = target
  loadVideos()
}

watch(
  () => props.keyword,
  () => {
    page.value = 1
    total.value = 0
    loadVideos()
  },
)
watch(
  id,
  () => {
    page.value = 1
    sort.value = 'new'
    user.value = null
    videos.value = []
    total.value = 0
    pages.value = 0
    loadUser()
    loadVideos()
  },
  { immediate: true },
)
</script>

<template>
  <div class="space wrap">
    <div v-if="userLoading" class="state muted">加载中...</div>
    <div v-else-if="userError" class="state">
      <p>用户信息加载失败</p>
      <button type="button" class="primary" @click="loadUser">重试</button>
    </div>
    <template v-else-if="user">
      <header class="banner">
        <div class="profile">
          <Avatar :user="user" :size="86" />
          <div class="info">
            <div class="name-row">
              <h1>{{ user.nickname }}</h1>
              <span class="level">LV{{ user.level }}</span>
              <span v-if="coin !== null" class="coin">硬币 {{ coin }}</span>
            </div>
            <p class="sign">{{ user.signature || '这个人很懒，什么都没有写~' }}</p>
            <p class="uid">UID {{ user.id }}</p>
          </div>
        </div>
      </header>

      <section class="works">
        <div class="bar">
          <h2>
            {{ keyword ? '匹配投稿' : '投稿' }} <span class="muted count">{{ total }}</span>
          </h2>
          <div class="tabs" role="tablist" aria-label="投稿排序">
            <button
              type="button"
              role="tab"
              :aria-selected="sort === 'new'"
              :class="['tab', { active: sort === 'new' }]"
              @click="changeSort('new')"
            >
              最新
            </button>
            <button
              type="button"
              role="tab"
              :aria-selected="sort === 'hot'"
              :class="['tab', { active: sort === 'hot' }]"
              @click="changeSort('hot')"
            >
              热门
            </button>
          </div>
        </div>

        <div v-if="loading" class="state muted">加载中...</div>
        <div v-else-if="error" class="state">
          <p>投稿加载失败</p>
          <button type="button" class="primary" @click="loadVideos">重试</button>
        </div>
        <div v-else-if="!videos.length && keyword" class="state empty">
          <p>该用户没有匹配的投稿</p>
          <RouterLink class="primary" :to="route.path">查看全部投稿</RouterLink>
        </div>
        <div v-else-if="!videos.length" class="state muted empty">暂无投稿</div>
        <template v-else>
          <div class="grid">
            <VideoCard v-for="item in videos" :key="item.id" :video="item">
              <template v-if="auth.user?.id === id" #byline>
                <time :title="item.createTime">{{ dateLabel(item.createTime) }}</time>
                <VideoOwnerActions :video="item" compact @updated="loadVideos" @removed="loadVideos" />
              </template>
            </VideoCard>
          </div>
          <nav v-if="pages > 1" class="pager" aria-label="投稿分页">
            <button type="button" :disabled="page <= 1" @click="go(page - 1)">上一页</button>
            <span class="muted">{{ page }} / {{ pages }}</span>
            <button type="button" :disabled="page >= pages" @click="go(page + 1)">下一页</button>
          </nav>
        </template>
      </section>
    </template>
  </div>
</template>

<style scoped lang="scss">
.wrap {
  width: 90%;
  max-width: 1640px;
  margin: 0 auto;
}
.muted {
  color: var(--muted);
}
.primary {
  border: 0;
  padding: 8px 20px;
  border-radius: 8px;
  font-size: 14px;
  cursor: pointer;
  background: var(--brand);
  color: #fff;
  transition: background 0.2s;
  &:hover {
    background: var(--brand-hover);
  }
}
.grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 24px 18px;
}
@media (max-width: 1360px) {
  .grid {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}
@media (max-width: 1024px) {
  .grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 18px 12px;
  }
}
.space {
  padding: 20px 0 48px;
  color: #18191c;
  font-size: 14px;
  button {
    font-family: inherit;
  }
}
.banner {
  position: relative;
  height: 210px;
  overflow: hidden;
  border-radius: 12px;
  background: #e3e5e7 url('../assets/coast.webp') center 45% / cover no-repeat;
  &::after {
    content: '';
    position: absolute;
    inset: 0;
    background: linear-gradient(180deg, rgba(0, 0, 0, 0.08) 30%, rgba(0, 0, 0, 0.52));
  }
}
.profile {
  position: relative;
  z-index: 1;
  box-sizing: border-box;
  height: 100%;
  display: flex;
  align-items: flex-end;
  gap: 20px;
  padding: 28px 32px;
  color: #fff;
}
.info {
  min-width: 0;
  padding-bottom: 2px;
  text-shadow: 0 1px 4px rgba(0, 0, 0, 0.35);
}
.name-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
}
.level {
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--accent);
  font-size: 12px;
  font-weight: 600;
  line-height: 1.5;
}
.coin {
  padding: 1px 8px;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.22);
  font-size: 12px;
  line-height: 1.5;
}
.sign {
  margin: 8px 0 4px;
  font-size: 13px;
  opacity: 0.92;
  word-break: break-word;
}
.uid {
  margin: 0;
  font-size: 12px;
  opacity: 0.8;
}
.works {
  margin-top: 28px;
}
.bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
  padding-bottom: 12px;
  border-bottom: 1px solid #f1f2f3;
  h2 {
    display: flex;
    align-items: center;
    gap: 6px;
    margin: 0;
    font-size: 18px;
  }
}
.count {
  font-size: 13px;
  font-weight: 400;
}
.tabs {
  display: flex;
  gap: 6px;
}
.tab {
  border: 0;
  padding: 6px 14px;
  border-radius: 8px;
  font-size: 14px;
  cursor: pointer;
  background: transparent;
  color: #61666d;
  transition:
    color 0.2s,
    background 0.2s;
  &:hover {
    color: var(--brand);
  }
  &.active {
    background: var(--brand-soft);
    color: var(--brand-hover);
    font-weight: 600;
  }
}
.state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  padding: 72px 16px;
  text-align: center;
  p {
    margin: 0;
  }
}
.empty {
  min-height: 180px;
}
.pager {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-top: 28px;
  font-size: 13px;
  button {
    padding: 7px 16px;
    border: 1px solid #e3e5e7;
    border-radius: 8px;
    background: #fff;
    color: #18191c;
    cursor: pointer;
    transition:
      color 0.2s,
      border-color 0.2s;
    &:hover:not(:disabled) {
      border-color: var(--brand);
      color: var(--brand);
    }
    &:disabled {
      cursor: not-allowed;
      opacity: 0.45;
    }
  }
}
</style>
