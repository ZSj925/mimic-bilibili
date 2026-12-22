<script setup lang="ts">
import { computed, onActivated, onDeactivated, onMounted, ref, shallowRef, watch } from 'vue'
import { useEventListener, useIntersectionObserver, usePreferredReducedMotion } from '@vueuse/core'
import { Swiper, SwiperSlide } from 'swiper/vue'
import type { Swiper as SwiperType } from 'swiper'
import { Autoplay } from 'swiper/modules'
import 'swiper/css'
import {
  ChevronLeft,
  ChevronRight,
  Clock3,
  Flame,
  Gamepad2,
  LayoutGrid,
  RefreshCw,
  TvMinimalPlay,
  UploadCloud,
} from 'lucide-vue-next'
import VideoCard from '../components/VideoCard.vue'
import { api } from '../api'
import type { Video, Category, Sort } from '../types'

defineOptions({ name: 'Home' })
const props = defineProps<{ keyword: string }>()
const categories = ref<Category[]>([])
const selected = ref<number>()
const sort = ref<Sort>('new')
const records = ref<Video[]>([])
const total = ref(0)
const featured = ref<Video[]>([])
const loading = ref(false)
const error = ref(false)
const categoryError = ref(false)
const more = ref(false)
const sentinel = ref<HTMLElement>()
const slider = shallowRef<SwiperType>()
const current = ref(0)
const reduced = usePreferredReducedMotion()
const hiddenCovers = ref(new Set<string>())
const cards = computed(() => records.value.filter((x) => !featured.value.some((f) => f.id === x.id)))
let page = 0
let version = 0
let active = true
let needsRefresh: 'published' | 'changed' | undefined
useEventListener(window, 'bili:published', () => {
  needsRefresh = 'published'
})
useEventListener(window, ['bili:video-removed', 'bili:video-updated'], () => {
  if (active) load(true)
  else needsRefresh = 'changed'
})

async function loadCategories() {
  categoryError.value = false
  try {
    categories.value = await api.categories()
  } catch {
    categoryError.value = true
  }
}

// 搜索、分区或排序变化时从第一页开始，忽略旧请求返回的结果。
async function load(reset = false) {
  if (loading.value && !reset) return
  if (reset) {
    version++
    page = 0
    total.value = 0
    records.value = []
    featured.value = []
    current.value = 0
    more.value = false
  }
  const seq = version
  loading.value = true
  error.value = false
  try {
    const params = {
      page: page + 1,
      size: 20,
      sort: sort.value,
      categoryId: selected.value,
      keyword: props.keyword || undefined,
    }
    const showCarousel = page === 0 && !props.keyword && !selected.value && sort.value === 'new'
    const [result, popular] = await Promise.all([
      api.videos(params),
      showCarousel ? api.videos({ page: 1, size: 5, sort: 'hot' }).catch(() => null) : null,
    ])
    if (seq !== version) return
    if (popular && result.total >= 5) {
      const count = Math.min(5, Math.max(1, result.total - 6))
      featured.value = popular.records.slice(0, count)
    }
    const ids = new Set(records.value.map((item) => item.id))
    records.value.push(...result.records.filter((item) => !ids.has(item.id)))
    page = result.page
    total.value = result.total
    more.value = result.page < result.pages
  } catch {
    if (seq === version) error.value = true
  } finally {
    if (seq === version) loading.value = false
  }
}

function change(categoryId?: number, order = sort.value) {
  selected.value = categoryId
  sort.value = order
  load(true)
}
watch(
  () => props.keyword,
  () => {
    if (active) load(true)
    else needsRefresh = 'changed'
  },
)
onMounted(() => {
  loadCategories()
  load(true)
})
onDeactivated(() => {
  active = false
  slider.value?.autoplay?.stop()
})
onActivated(() => {
  active = true
  if (needsRefresh === 'published') change(undefined, 'new')
  if (needsRefresh === 'changed') load(true)
  needsRefresh = undefined
  if (reduced.value !== 'reduce') slider.value?.autoplay?.start()
})
useIntersectionObserver(
  sentinel,
  ([entry]) => {
    if (active && entry?.isIntersecting && more.value && !error.value) load()
  },
  { rootMargin: '250px' },
)
</script>

<template>
  <main>
    <div class="panorama"></div>
    <div class="wrap">
      <div class="filters">
        <div class="sorting">
          <button :aria-pressed="sort === 'new'" @click="change(selected, 'new')">
            <i><Clock3 /></i>最新
          </button>
          <button class="hot" :aria-pressed="sort === 'hot'" @click="change(selected, 'hot')">
            <i><Flame /></i>热门
          </button>
        </div>
        <div class="channels">
          <button class="channel" :aria-pressed="!selected" @click="change()">
            <LayoutGrid :size="16" />全部分区
          </button>
          <div v-for="root in categories" :key="root.id" class="group">
            <strong v-if="root.children.length"
              ><Gamepad2 v-if="root.name === '游戏'" /><TvMinimalPlay v-else />{{ root.name }}</strong
            >
            <button
              v-for="item in root.children.length ? root.children : [root]"
              :key="item.id"
              class="channel"
              :aria-pressed="selected === item.id"
              @click="change(item.id)"
            >
              {{ item.name }}
            </button>
          </div>
          <button v-if="categoryError" class="channel" @click="loadCategories">重试分区</button>
        </div>
        <button class="refresh" :disabled="loading" @click="load(true)">
          <RefreshCw :size="16" :class="{ spin: loading }" /> 刷新
        </button>
      </div>
      <div v-if="keyword" class="results" role="status">
        <strong :title="keyword">{{ keyword }}</strong>
        <span v-if="loading && !records.length">搜索中…</span>
        <span v-else-if="!error">共 {{ total }} 个视频</span>
        <RouterLink to="/">清空搜索</RouterLink>
      </div>
      <section class="grid" aria-label="视频列表">
        <div v-if="featured.length" class="showcase">
          <Swiper
            :modules="[Autoplay]"
            :rewind="true"
            :autoplay="
              reduced === 'reduce'
                ? false
                : { delay: 5500, disableOnInteraction: false, pauseOnMouseEnter: true }
            "
            @swiper="slider = $event"
            @slide-change="current = $event.activeIndex"
          >
            <SwiperSlide v-for="video in featured" :key="video.id">
              <RouterLink :to="'/video/' + video.id">
                <img
                  v-if="!hiddenCovers.has(video.id)"
                  :src="video.coverUrl"
                  alt=""
                  @error="hiddenCovers.add(video.id)"
                />
                <TvMinimalPlay v-else class="fallback" :size="60" />
                <div class="caption">
                  <span><Flame :size="16" /> 热门</span>
                  <h2>{{ video.title }}</h2>
                </div>
              </RouterLink>
            </SwiperSlide>
          </Swiper>
          <div v-if="featured.length > 1" class="carousel-controls">
            <button
              v-for="(item, index) in featured"
              :key="item.id"
              class="dot"
              :class="{ active: current === index }"
              :aria-label="'第' + (index + 1) + '张'"
              @click="slider?.slideTo(index)"
            ></button>
            <button class="prev" aria-label="上一张" @click="slider?.slidePrev()"><ChevronLeft /></button>
            <button aria-label="下一张" @click="slider?.slideNext()"><ChevronRight /></button>
          </div>
        </div>
        <VideoCard v-for="video in cards" :key="video.id" :video="video" />
        <template v-if="loading"><div v-for="i in 10" :key="i" class="skeleton"></div></template>
      </section>
      <div v-if="error" class="state">
        <p>视频列表加载失败</p>
        <button class="primary" @click="load()">重新加载</button>
      </div>
      <div v-else-if="!loading && !records.length && keyword" class="state">
        <TvMinimalPlay :size="60" />
        <h2>{{ selected ? '当前分区没有匹配的视频' : '没有找到相关视频' }}</h2>
        <button v-if="selected" class="primary" @click="change()">搜索全部分区</button>
        <p v-else>试试更短的关键词，或检查一下拼写</p>
      </div>
      <div v-else-if="!loading && !records.length" class="state">
        <TvMinimalPlay :size="60" />
        <h2>{{ selected ? '这个分区还没有视频' : '还没有人投稿' }}</h2>
        <RouterLink class="primary" to="/creator/upload"><UploadCloud :size="18" />发布第一个视频</RouterLink>
      </div>
      <div v-if="more && !loading && !error" ref="sentinel" class="end">
        <button @click="load()">加载更多</button>
      </div>
      <div v-else-if="!loading && !error && records.length" class="end">已经到底啦 (。・ω・。)</div>
    </div>
  </main>
</template>

<style scoped lang="scss">
.panorama {
  height: clamp(176px, 14vw, 330px);
  background: var(--brand-soft) url('../assets/coast.webp') center 43% / cover;
}
.filters,
.channels,
.sorting,
.group,
.filters button,
.group strong,
.caption span,
.carousel-controls {
  display: flex;
  align-items: center;
}
.filters {
  gap: 24px;
  padding: 23px 0;
}
.sorting {
  gap: 18px;
  border-right: 1px solid var(--border);
  padding-right: 22px;
}
.sorting button {
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
}
.sorting i {
  display: grid;
  place-items: center;
  width: 40px;
  aspect-ratio: 1;
  background: var(--brand);
  border-radius: 50%;
  color: white;
}
.sorting .hot i {
  background: var(--accent);
}
.sorting [aria-pressed='true'] {
  font-weight: 600;
  color: var(--brand);
}
.sorting .hot[aria-pressed='true'] {
  color: var(--accent);
}
.sorting button:hover i {
  filter: brightness(1.08);
}
.channels {
  gap: 24px;
  flex-wrap: wrap;
}
.group {
  gap: 10px;
}
.group strong {
  gap: 6px;
  font-weight: 500;
  margin-right: 3px;
}
.group svg {
  width: 19px;
  color: var(--brand);
}
.group:last-child svg {
  color: var(--accent-bright);
}
.filters button,
.group {
  white-space: nowrap;
}
.channel,
.refresh {
  gap: 6px;
  background: #f6f7f8;
  justify-content: center;
  padding: 6px clamp(13px, 1.5vw, 30px);
  border-radius: 7px;
  color: #50545a;
}
.channel:hover {
  background: #e9eaec;
}
.channel[aria-pressed='true'] {
  background: var(--brand-soft);
  color: var(--brand-hover);
}
.refresh {
  margin-left: auto;
  background: white;
  padding: 6px 13px;
  border: 1px solid var(--border);
}
.refresh:hover {
  background: #f6f7f8;
}
.spin {
  animation: rotate 1s linear infinite;
}
@keyframes rotate {
  to {
    transform: rotate(360deg);
  }
}
.results {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 20px;
  color: #61666d;
  white-space: nowrap;
  strong {
    overflow: hidden;
    text-overflow: ellipsis;
    color: #18191c;
    font-size: 17px;
  }
  a {
    color: var(--brand);
  }
}
.showcase {
  grid-column: span 2;
  grid-row: span 2;
  height: auto;
  position: relative;
  overflow: hidden;
  border-radius: 10px;
  background: #3a5645;
  min-height: 240px;
}
.swiper {
  position: absolute;
  inset: 0;
}
.swiper-slide a {
  display: grid;
  place-items: center;
  height: 100%;
  color: white;
}
.swiper-slide img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  position: absolute;
}
.fallback {
  opacity: 0.65;
}
.caption {
  position: absolute;
  inset: auto 0 0;
  background: linear-gradient(transparent, #0f2318cf 70%, #0f2318e8);
  padding: 92px 22px 53px;
}
.caption span {
  display: inline-flex;
  gap: 3px;
  padding: 2px 7px;
  background: var(--accent);
  color: white;
  border-radius: 5px;
  font-size: 12px;
}
.caption h2 {
  font-size: 20px;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
  font-weight: 500;
  margin-top: 6px;
}
.carousel-controls {
  position: absolute;
  inset: auto 18px 13px 22px;
  gap: 7px;
  z-index: 2;
  color: #fff;
}
.carousel-controls button {
  width: 30px;
  height: 28px;
  background: #ffffff30;
  border-radius: 7px;
}
.carousel-controls .prev {
  margin-left: auto;
}
.carousel-controls .dot {
  background: #ffffff80;
  width: 9px;
  height: 9px;
  border-radius: 50%;
}
.carousel-controls .active {
  width: 21px;
  background: white;
  border-radius: 12px;
}
.carousel-controls svg {
  width: 18px;
}
.end {
  color: #9499a0;
  text-align: center;
  padding: 38px 0;
}
@media (max-width: 1150px) {
  .filters,
  .channels {
    gap: 14px;
  }
  .group {
    gap: 7px;
  }
  .channel {
    padding: 6px 12px;
  }
  .sorting {
    padding-right: 14px;
    gap: 10px;
  }
}
@media (max-width: 980px) {
  .filters {
    padding: 16px 0;
  }
  .channels {
    flex-wrap: nowrap;
    overflow: auto;
    scrollbar-width: none;
  }
  .sorting i {
    width: 34px;
  }
  .sorting svg {
    width: 20px;
  }
  .refresh {
    display: none;
  }
}
@media (max-width: 700px) {
  .panorama {
    background-position: 66% 35%;
    height: 142px;
  }
  .filters {
    flex-wrap: wrap;
    gap: 10px;
  }
  .channels {
    order: 3;
    width: 100%;
  }
  .group strong {
    display: none;
  }
  .sorting {
    border: 0;
    gap: 20px;
  }
  .sorting button {
    flex-direction: row;
    font-size: 15px;
    gap: 6px;
  }
  .sorting i {
    width: 28px;
  }
  .sorting svg {
    width: 17px;
  }
  .refresh {
    display: flex;
    border: 0;
    font-size: 13px;
    padding: 4px 0;
  }
  .showcase {
    aspect-ratio: 1.85;
    min-height: 0;
    grid-row: span 1;
  }
  .caption {
    padding: 42px 15px 38px;
  }
  .caption h2 {
    font-size: 16px;
  }
  .carousel-controls {
    inset: auto 12px 8px 15px;
  }
}
</style>
