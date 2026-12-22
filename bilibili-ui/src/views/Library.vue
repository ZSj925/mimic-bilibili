<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { History, Star, StarOff, Trash2 } from 'lucide-vue-next'
import { api } from '../api'
import { useAuth } from '../auth'
import VideoCard from '../components/VideoCard.vue'
import { dateLabel, duration } from '../format'
import type { HistoryVideo, Video } from '../types'

const route = useRoute()
const router = useRouter()
const auth = useAuth()
const owner = auth.user?.id
const history = route.name === 'history'
const label = history ? '观看历史' : '我的收藏'
const path = route.path
const videos = ref<(Video | HistoryVideo)[]>([])
const page = ref(1)
const pages = ref(0)
const total = ref(0)
const loading = ref(false)
const failed = ref(false)
const pending = ref(false)
let sequence = 0

function go(target: number, replace = false) {
  void router.push({ path, query: { page: target > 1 ? target : undefined }, replace })
}

async function load() {
  const seq = ++sequence
  loading.value = true
  failed.value = false
  try {
    const params = { page: page.value, size: 20 }
    const result = await (history ? api.history(params) : api.favorites(params))
    if (seq !== sequence || route.path !== path || auth.user?.id !== owner) return
    if (page.value > Math.max(1, result.pages)) {
      go(result.pages, true)
      return
    }
    videos.value = result.records
    total.value = result.total
    pages.value = result.pages
  } catch {
    if (seq === sequence) failed.value = true
  } finally {
    if (seq === sequence) loading.value = false
  }
}

watch(
  () => route.query.page,
  (value) => {
    if (route.path !== path) return
    const n = Number(value)
    page.value = Number.isSafeInteger(n) && n > 0 ? n : 1
    void load()
  },
  { immediate: true },
)

async function remove(item?: Video) {
  if (pending.value || loading.value || !owner || auth.user?.id !== owner) return
  pending.value = true
  try {
    if (!item) {
      if (!history) return
      await ElMessageBox.confirm('将删除所有设备上的观看历史和续播进度，清空后无法恢复。', '清空观看历史', {
        type: 'warning',
        confirmButtonText: '确认清空',
        confirmButtonClass: 'el-button--danger',
        cancelButtonText: '取消',
        closeOnClickModal: false,
      })
      if (route.path !== path || auth.user?.id !== owner) return
      await api.clearHistory()
    } else if (history) {
      await api.deleteHistory(item.id)
    } else {
      await api.favorite(item.id, false)
    }
    if (route.path !== path || auth.user?.id !== owner) return
    ElMessage.success(!item ? '观看历史已清空' : history ? '已删除观看记录' : '已取消收藏')
    if (!item && page.value > 1) go(1, true)
    else await load()
  } catch {
    // 取消操作或接口失败时保留当前列表，接口错误由 api 提示。
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <main v-if="auth.user?.id === owner" class="library wrap">
    <nav aria-label="我的视频">
      <RouterLink to="/favorites"><Star />我的收藏</RouterLink>
      <RouterLink to="/history"><History />观看历史</RouterLink>
    </nav>
    <div v-if="loading" class="grid" aria-label="加载中" aria-busy="true">
      <div v-for="i in 5" :key="i" class="skeleton"></div>
    </div>
    <div v-else-if="failed" class="state">
      <p>{{ label }}加载失败</p>
      <button class="primary" @click="load">重新加载</button>
    </div>
    <div v-else-if="!videos.length" class="state">
      <History v-if="history" :size="54" /><Star v-else :size="54" />
      <h2>{{ history ? '暂无观看历史' : '还没有收藏视频' }}</h2>
      <RouterLink class="primary" to="/">去首页看看</RouterLink>
    </div>
    <template v-else>
      <div class="summary">
        <span>共 {{ total }} 个视频 · {{ history ? '最近观看' : '最近收藏' }}优先</span>
        <button v-if="history" :disabled="pending" @click="remove()"><Trash2 />清空历史</button>
      </div>
      <section class="grid" :aria-label="label">
        <div v-for="item in videos" :key="item.id" class="entry">
          <VideoCard :video="item" :progress-seconds="'progressSeconds' in item ? item.progressSeconds : undefined">
            <template v-if="'lastWatchTime' in item" #byline>
              <RouterLink v-if="item.author" :to="'/space/' + item.author.id">{{ item.author.nickname }}</RouterLink>
              <span v-else>未知作者</span>
              <time :title="item.lastWatchTime">{{ dateLabel(item.lastWatchTime) }} {{ item.lastWatchTime.slice(11, 16) }}</time>
            </template>
          </VideoCard>
          <div class="actions">
            <span v-if="'progressSeconds' in item">
              {{ item.progressSeconds >= item.duration ? '已看完' : '看到 ' + duration(item.progressSeconds) }}
            </span>
            <button
              :disabled="pending"
              :aria-label="(history ? '删除观看记录' : '取消收藏') + '《' + item.title + '》'"
              @click="remove(item)"
            >
              <Trash2 v-if="history" /><StarOff v-else />{{ history ? '删除' : '取消收藏' }}
            </button>
          </div>
        </div>
      </section>
      <div v-if="pages > 1" class="pager">
        <button :disabled="page <= 1 || pending" @click="go(page - 1)">上一页</button>
        <span>{{ page }} / {{ pages }}</span>
        <button :disabled="page >= pages || pending" @click="go(page + 1)">下一页</button>
      </div>
    </template>
  </main>
</template>

<style scoped lang="scss">
.library {
  padding-block: 26px 48px;
}
nav, nav a, .summary, .actions, button, .pager {
  display: flex;
  align-items: center;
}
nav {
  gap: 30px;
  border-bottom: 1px solid var(--border);
  margin-bottom: 18px;
  a {
    gap: 7px;
    padding: 0 0 14px;
    font-size: 17px;
    font-weight: 600;
    border-bottom: 3px solid transparent;
    svg {
      width: 20px;
    }
  }
  .router-link-active {
    color: var(--brand);
    border-color: var(--brand);
  }
}
.summary, .actions {
  justify-content: space-between;
  color: #61666d;
  font-size: 13px;
}
.summary {
  margin-bottom: 16px;
}
.entry {
  min-width: 0;
  display: flex;
  flex-direction: column;
}
.actions {
  margin-top: auto;
  padding-top: 4px;
  color: var(--brand);
}
button {
  gap: 4px;
  min-height: 30px;
  color: #61666d;
  svg {
    width: 15px;
  }
  &:hover:not(:disabled) {
    color: var(--danger);
  }
  &:disabled {
    opacity: 0.5;
  }
}
.pager {
  justify-content: center;
  gap: 16px;
  margin-top: 32px;
  button {
    border: 1px solid var(--border);
    padding: 6px 14px;
    border-radius: 7px;
    &:hover:not(:disabled) {
      color: var(--brand);
    }
  }
}
@media (max-width: 540px) {
  .entry :deep(.byline) {
    flex-wrap: wrap;
    gap: 0 6px;
  }
  .actions {
    flex-wrap: wrap;
    font-size: 12px;
  }
}
</style>
