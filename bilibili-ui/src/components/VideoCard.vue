<script setup lang="ts">
import { computed, ref } from 'vue'
import { MessageSquareText, PlaySquare, TvMinimalPlay } from 'lucide-vue-next'
import { dateLabel, duration, numberLabel } from '../format'
import type { Video } from '../types'
const props = defineProps<{ video: Video; compact?: boolean; progressSeconds?: number }>()
const target = computed(() => {
  const path = '/video/' + props.video.id
  const t = props.progressSeconds
  if (t == null) return path
  return { path, query: { t: t > 0 && t < props.video.duration ? t : 0 } }
})
const failed = ref(false)
</script>
<template>
  <article :class="{ compact }">
    <RouterLink class="cover" :to="target" :aria-label="video.title">
      <img v-if="!failed" :src="video.coverUrl" loading="lazy" alt="" @error="failed = true" />
      <TvMinimalPlay v-else :size="36" />
      <span class="stats">
        <span><PlaySquare /> {{ numberLabel(video.playCount) }}</span>
        <span><MessageSquareText /> {{ numberLabel(video.danmakuCount) }}</span>
        <time>{{ duration(video.duration) }}</time>
      </span>
      <span
        v-if="progressSeconds != null && video.duration > 0"
        class="progress"
        :style="{ width: Math.min(100, (progressSeconds / video.duration) * 100) + '%' }"
      ></span>
    </RouterLink>
    <div class="text">
      <RouterLink class="title" :to="target" :title="video.title">{{ video.title }}</RouterLink>
      <div class="byline">
        <slot name="byline">
          <RouterLink v-if="video.author" :to="'/space/' + video.author.id"
            ><b>UP</b> {{ video.author.nickname }}</RouterLink
          >
          <span v-else>未知作者</span>
          <span>· {{ dateLabel(video.createTime) }}</span>
        </slot>
      </div>
      <div v-if="compact" class="views">
        <PlaySquare :size="14" /> {{ numberLabel(video.playCount) }}　<MessageSquareText :size="14" />
        {{ numberLabel(video.danmakuCount) }}
      </div>
    </div>
  </article>
</template>
<style scoped lang="scss">
article,
.text {
  min-width: 0;
}
.cover {
  display: grid;
  place-items: center;
  aspect-ratio: 16/9;
  background: #e9eff4;
  color: #b9c9d4;
  border-radius: 8px;
  overflow: hidden;
  position: relative;
}
.cover img {
  position: absolute;
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.35s;
}
.cover:hover img {
  transform: scale(1.05);
}
.progress {
  position: absolute;
  inset: auto auto 0 0;
  height: 3px;
  background: var(--brand);
}
.stats {
  position: absolute;
  inset: auto 0 0;
  display: flex;
  align-items: center;
  gap: 13px;
  font-size: 13px;
  color: #fff;
  padding: 28px 10px 6px;
  background: linear-gradient(transparent, var(--accent));
  text-shadow: 0 1px 2px #0003;
}
.stats svg {
  width: 16px;
  height: 16px;
  margin-bottom: 2px;
}
time {
  margin-left: auto;
}
.title {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  overflow-wrap: anywhere;
  font-size: 15px;
  line-height: 22px;
  margin: 9px 0 5px;
  font-weight: 500;
}
.text a:hover {
  color: var(--brand);
}
.byline,
.views {
  font-size: 13px;
  color: #80868e;
  line-height: 20px;
}
.byline {
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}
.byline a {
  overflow: hidden;
  text-overflow: ellipsis;
}
.byline b {
  font: 700 10px Arial;
  display: inline-block;
  padding: 0 2px;
  border: 1px solid;
  border-radius: 3px;
  vertical-align: 1px;
}
.compact {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}
.compact .cover {
  flex: 0 0 43%;
  border-radius: 6px;
}
.compact .title {
  margin: 0 0 3px;
  font-size: 14px;
  line-height: 20px;
}
.compact .stats span,
.compact .byline span {
  display: none;
}
.compact .stats {
  padding: 15px 6px 3px;
}
.compact .views,
.compact .byline {
  font-size: 12px;
}
@media (max-width: 700px) {
  .title {
    font-size: 14px;
    line-height: 20px;
    margin: 6px 0 3px;
  }
  .stats {
    padding: 24px 6px 4px;
    gap: 8px;
    font-size: 11px;
  }
  .stats svg {
    width: 13px;
  }
  .byline {
    font-size: 12px;
  }
}
</style>
