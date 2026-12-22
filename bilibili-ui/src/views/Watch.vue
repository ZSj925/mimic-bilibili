<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ChevronDown, CirclePlay, MessageSquareText, Trash2 } from 'lucide-vue-next'
import { ElMessageBox } from 'element-plus'
import Artplayer from 'artplayer'
import artplayerPluginDanmuku, {
  type Result as DanmakuPlugin,
  type Danmu,
  type Option,
} from 'artplayer-plugin-danmuku'
import { useStorage } from '@vueuse/core'
import { api, ApiError } from '../api'
import { useAuth } from '../auth'
import { useWatchProgress } from '../useWatchProgress'
import type { Danmaku, Detail, Video } from '../types'
import { duration, numberLabel } from '../format'
import VideoActions from '../components/VideoActions.vue'
import CommentList from '../components/CommentList.vue'
import VideoOwnerActions from '../components/VideoOwnerActions.vue'
import VideoCard from '../components/VideoCard.vue'
import Avatar from '../components/Avatar.vue'

const route = useRoute()
const id = String(route.params.id)
const resumeAt = Number(route.query.t)
const { media, syncFailed, report } = useWatchProgress(id)
const router = useRouter()
const auth = useAuth()
const video = ref<Detail>()
const failed = ref('')
const related = ref<Video[]>([])
const container = ref<HTMLDivElement>()
const bar = ref<HTMLDivElement>()
const expanded = ref(true)
const rows = ref(new Map<string, Danmaku>())
const sorted = computed(() => [...rows.value.values()].sort((a, b) => a.time - b.time))
const mine = ref(new Set<string>())
watch(
  () => auth.user?.id,
  () => mine.value.clear(),
)
const prefs = useStorage<Partial<Pick<Option, 'speed' | 'opacity' | 'fontSize' | 'margin' | 'visible'>>>(
  'bili.danmaku.settings',
  {},
)
const chunks = new Set<number>()
const failedChunks = ref(new Set<number>())
const interval = 120
let player: Artplayer | undefined
let disposed = false

function plugin() {
  return player?.plugins.artplayerPluginDanmuku as DanmakuPlugin | undefined
}
function convert(row: Danmaku): Danmu {
  return {
    text: row.content,
    time: row.time || 0.001,
    mode: ([0, 1, 2] as const)[row.type - 1],
    color: '#' + row.color.toString(16).padStart(6, '0'),
    border: mine.value.has(row.id),
  }
}

// 后端起止时间均包含端点，相邻片段用弹幕 ID 去重。
async function chunk(index: number) {
  const start = index * interval
  if (!video.value || start > video.value.duration || chunks.has(index) || disposed) return
  chunks.add(index)
  failedChunks.value.delete(index)
  try {
    const data = await api.danmaku(id, start, Math.min(start + interval, video.value.duration))
    if (disposed) return
    const fresh = data.filter((row) => !rows.value.has(row.id))
    fresh.forEach((row) => rows.value.set(row.id, row))
    await plugin()?.load(fresh.map(convert))
  } catch {
    failedChunks.value.add(index)
  }
}
function retryChunks() {
  for (const index of [...failedChunks.value]) {
    chunks.delete(index)
    chunk(index)
  }
}
function loadAhead() {
  const time = player?.currentTime || 0
  chunk(Math.floor(time / interval))
  if (time % interval > interval - 15) chunk(Math.floor(time / interval) + 1)
}
async function send(message: Danmu) {
  if (!auth.requireLogin() || !video.value) return false
  const data: Omit<Danmaku, 'id'> = {
    content: message.text.trim(),
    type: ([1, 2, 3] as const)[message.mode ?? 0],
    time: Math.min(video.value.duration, Number((player?.currentTime ?? 0).toFixed(3))),
    color: parseInt((message.color || '#ffffff').slice(1), 16),
  }
  try {
    const result = await api.send(id, data)
    if (disposed) return false
    video.value.danmakuCount = result.danmakuCount
    mine.value.add(result.id)
    rows.value.set(result.id, { ...data, id: result.id })
    return true
  } catch {
    return false
  }
}
async function remove(did: string) {
  if (!mine.value.has(did) || !video.value) return
  try {
    await ElMessageBox.confirm('确定删除这条弹幕吗？', '删除弹幕', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
    await api.deleteDanmaku(id, did)
    mine.value.delete(did)
    rows.value.delete(did)
    video.value.danmakuCount = Math.max(0, video.value.danmakuCount - 1)
    await plugin()?.load()
    await plugin()?.load(sorted.value.map(convert))
  } catch {
    /* 用户取消或请求失败 */
  }
}

function init(data: Detail) {
  if (!container.value || !bar.value) return
  const fromHistory = Number.isInteger(resumeAt) && resumeAt >= 0 && resumeAt < data.duration
  player = new Artplayer({
    container: container.value,
    url: data.videoUrl,
    poster: data.coverUrl,
    theme: '#277f3a',
    lang: 'zh-cn',
    hotkey: true,
    pip: true,
    fullscreen: true,
    fullscreenWeb: true,
    setting: true,
    playbackRate: true,
    autoPlayback: !fromHistory,
    id,
    plugins: [
      artplayerPluginDanmuku({
        danmuku: [],
        mount: bar.value,
        theme: 'light',
        maxLength: 100,
        antiOverlap: true,
        synchronousPlayback: true,
        ...prefs.value,
        beforeEmit: send,
      }),
    ],
  })
  media.value = player.video
  if (fromHistory && resumeAt > 0) {
    player.once('video:loadedmetadata', () => {
      if (player && resumeAt < player.duration) player.currentTime = resumeAt
    })
  }
  player.on('artplayerPluginDanmuku:config', (value) => {
    const { speed, opacity, fontSize, margin, visible } = value as Option
    prefs.value = { speed, opacity, fontSize, margin, visible }
  })
  player.on('video:timeupdate', loadAhead)
  player.on('video:seeked', loadAhead)
  loadAhead()
}
function seek(time: number) {
  if (player) player.seek = time
}

async function loadRelated(categoryId: number) {
  related.value = []
  try {
    const page = await api.videos({ page: 1, size: 11, categoryId, sort: 'hot' })
    if (!disposed && video.value?.categoryId === categoryId) {
      related.value = page.records.filter((v) => v.id !== id).slice(0, 10)
    }
  } catch {
    // 推荐列表失败时仍可播放当前视频。
  }
}

function applyUpdate({ title, description, coverUrl, categoryId, categoryName }: Detail) {
  if (!video.value) return
  const changedCategory = categoryId !== video.value.categoryId
  if (player && coverUrl !== video.value.coverUrl) player.poster = coverUrl
  // 原地修改元数据，避免触发播放器重新初始化或覆盖本地互动计数。
  Object.assign(video.value, { title, description, coverUrl, categoryId, categoryName })
  document.title = title + ' - 黄瓜小站'
  if (changedCategory) void loadRelated(categoryId)
}

async function load() {
  failed.value = ''
  try {
    // 每次请求详情都会增加播放量。后续更新仅修改当前页的对应计数。
    const data = await api.detail(id)
    if (disposed) return
    video.value = data
    document.title = data.title + ' - 黄瓜小站'
    void loadRelated(data.categoryId)
  } catch (error) {
    failed.value = error instanceof ApiError ? error.message : '视频加载失败'
  }
}
watch(
  video,
  (data) => {
    if (data) init(data)
  },
  { flush: 'post' },
)
onMounted(load)
onBeforeUnmount(() => {
  disposed = true
  player?.destroy()
  player = undefined
})
</script>

<template>
  <main v-if="video" class="watch wrap">
    <div class="heading">
      <h1>{{ video.title }}</h1>
      <div class="meta">
        <span><CirclePlay /> {{ numberLabel(video.playCount) }}</span>
        <span><MessageSquareText /> {{ numberLabel(video.danmakuCount) }}</span>
        <span>{{ video.createTime }}</span>
        <VideoOwnerActions
          v-if="video.author"
          :video="video"
          @updated="applyUpdate"
          @removed="router.replace('/space/' + video.author.id)"
        />
      </div>
    </div>
    <RouterLink v-if="video.author" :to="'/space/' + video.author.id" class="author">
      <Avatar :user="video.author" :size="48" />
      <div>
        <strong>{{ video.author.nickname }}</strong
        ><small>LV{{ video.author.level }}</small>
        <p>{{ video.author.signature || '这个人很懒，什么都没有写~' }}</p>
      </div>
    </RouterLink>
    <div class="body">
      <div class="player-box">
        <div class="player" ref="container"></div>
        <div class="bar" ref="bar"></div>
      </div>
      <p v-if="syncFailed" class="sync-failed" role="status">
        观看进度暂未同步 <button @click="report">重试</button>
      </p>
      <VideoActions :video-id="id" :initial="video" />
      <div class="about">
        <p v-if="video.description">{{ video.description }}</p>
        <span v-if="video.categoryName">{{ video.categoryName }}</span>
      </div>
    </div>
    <aside>
      <div class="list">
        <button class="toggle" :aria-expanded="expanded" @click="expanded = !expanded">
          弹幕列表 ({{ video.danmakuCount }}) <ChevronDown :size="18" :class="{ up: expanded }" />
        </button>
        <div v-if="expanded" class="danmaku">
          <div v-for="row in sorted" :key="row.id" class="line">
            <button :title="row.content" @click="seek(row.time)">
              <time>{{ duration(row.time) }}</time
              >{{ row.content }}
            </button>
            <button v-if="mine.has(row.id)" aria-label="删除弹幕" @click="remove(row.id)">
              <Trash2 :size="15" />
            </button>
          </div>
          <button v-if="failedChunks.size" class="retry" @click="retryChunks">重新加载弹幕</button>
          <p v-else-if="!sorted.length">当前片段暂无弹幕</p>
        </div>
      </div>
      <div v-if="related.length" class="related">
        <h2>同分区热门</h2>
        <VideoCard v-for="item in related" :key="item.id" :video="item" compact />
      </div>
    </aside>
    <div class="comments">
      <CommentList v-model:count="video.commentCount" :video-id="id" :uploader-id="video.author?.id" />
    </div>
  </main>
  <main v-else-if="failed" class="state">
    <h2>{{ failed }}</h2>
    <button class="primary" @click="load">重新加载</button><RouterLink to="/">返回首页</RouterLink>
  </main>
  <main v-else class="wrap"><div class="skeleton"></div></main>
</template>

<style scoped lang="scss">
.watch {
  display: grid;
  grid-template-columns: minmax(0, 1fr) clamp(290px, 24vw, 385px);
  gap: 16px 30px;
  margin-top: 23px;
  padding-bottom: 60px;
}
.heading {
  grid-area: 1/1;
}
.author {
  grid-area: 1/2;
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}
.author div {
  min-width: 0;
}
.author strong {
  color: var(--accent);
  font-size: 16px;
  overflow-wrap: anywhere;
}
.author small {
  margin-left: 8px;
  padding: 0 4px;
  background: var(--gold);
  color: #3d2a0c;
  border-radius: 3px;
  font-weight: bold;
}
.author p {
  margin-top: 4px;
  color: #9499a0;
  font-size: 13px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.body {
  grid-area: 2/1;
}
.comments {
  grid-area: 3/1;
  min-width: 0;
}
aside {
  grid-area: 2/2/5/3;
}
h1 {
  font-size: 21px;
  font-weight: 500;
  overflow-wrap: anywhere;
}
.meta {
  display: flex;
  align-items: center;
  gap: 16px;
  font-size: 13px;
  color: #858b92;
  margin-top: 6px;
}
.meta svg {
  width: 17px;
  height: 17px;
  margin-right: 3px;
  vertical-align: -4px;
}
.player-box {
  box-shadow: 0 1px 10px rgba(20, 41, 27, 0.11);
  border-radius: 7px;
}
.sync-failed {
  margin-top: 10px;
  color: #61666d;
  font-size: 13px;
  button {
    color: var(--brand);
    margin-left: 6px;
  }
}
.player {
  height: auto;
  aspect-ratio: 16/9;
  background: #000;
}
.bar {
  height: 52px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 0 14px;
}
.bar :deep(.artplayer-plugin-danmuku) {
  width: 100%;
}
.about {
  padding: 16px 0;
  border-bottom: 1px solid var(--border);
}
.about p {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.8;
  margin-bottom: 13px;
}
.about span {
  display: inline-block;
  color: #61666d;
  background: #f1f2f3;
  border-radius: 16px;
  padding: 4px 13px;
  font-size: 13px;
}
.list {
  border: 1px solid #f1f2f3;
  border-radius: 8px;
  overflow: hidden;
}
.toggle {
  background: #f5f6f7;
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 11px 16px;
  font-weight: 500;
}
.up {
  transform: rotate(180deg);
}
.danmaku {
  max-height: 230px;
  overflow: auto;
  font-size: 13px;
}
.line {
  display: flex;
  justify-content: space-between;
  gap: 5px;
  padding: 6px 14px;
  color: #50545a;
}
.line:hover {
  background: #f5f7fa;
}
.line time {
  margin-right: 16px;
  color: var(--muted);
}
.line button:first-child {
  flex: 1;
  min-width: 0;
  text-align: left;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
}
.line button:hover {
  color: var(--brand);
}
.danmaku p,
.retry {
  display: block;
  margin: 20px auto;
  text-align: center;
  color: var(--muted);
}
.retry {
  color: var(--brand);
}
.related {
  margin-top: 20px;
  display: grid;
  gap: 14px;
}
h2 {
  font-size: 16px;
  font-weight: 500;
}
@media (max-width: 920px) {
  .watch {
    display: flex;
    flex-direction: column;
    margin-top: 16px;
  }
  .heading {
    order: 0;
  }
  .body {
    order: 1;
  }
  .author {
    order: 2;
  }
  aside {
    display: contents;
  }
  .list {
    order: 3;
  }
  .comments {
    order: 4;
  }
  .related {
    order: 5;
  }
  .bar {
    padding: 0 5px;
  }
  .meta {
    font-size: 12px;
    flex-wrap: wrap;
    gap: 8px;
  }
  h1 {
    font-size: 18px;
  }
}
</style>

<style lang="scss">
/* 弹幕插件默认把发送按钮、滑杆和图标写成 B 站蓝，这里统一成站点主题色。
   插件全屏时会把挂载节点移入播放器内部，所以作用域用 .watch，而不是 .bar。 */
.watch .artplayer-plugin-danmuku {
  .apd-send:not(.apd-lock) {
    background-color: var(--brand);
    color: #fff;

    &:hover {
      background-color: var(--brand-hover);
    }
  }

  path[fill='#00AEEC' i] {
    fill: var(--brand);
  }

  /* 设置浮层是近黑底，用更亮的青瓜绿保证文字、图标和滑杆的可读性。 */
  .apd-config-panel-inner,
  .apd-style-panel-inner {
    path[fill='#00AEEC' i] {
      fill: var(--brand-bright);
    }

    .apd-slider .apd-slider-progress,
    .apd-slider .apd-slider-dot {
      background-color: var(--brand-bright);
    }

    .apd-mode:hover,
    .apd-other:hover {
      color: var(--brand-bright);
    }
  }
}

/* 全屏时图标落在深色控制栏上，使用亮绿色；发送按钮仍保留主色底白字。 */
.watch .art-video-player .artplayer-plugin-danmuku {
  path[fill='#00AEEC' i] {
    fill: var(--brand-bright);
  }
}

.watch [data-danmuku-mode='0'] .artplayer-plugin-danmuku .apd-style-mode [data-mode='0'],
.watch [data-danmuku-mode='1'] .artplayer-plugin-danmuku .apd-style-mode [data-mode='1'],
.watch [data-danmuku-mode='2'] .artplayer-plugin-danmuku .apd-style-mode [data-mode='2'] {
  color: var(--brand-bright);

  path {
    fill: var(--brand-bright);
  }
}
</style>
