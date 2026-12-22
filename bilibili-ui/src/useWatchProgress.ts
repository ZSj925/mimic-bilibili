import { onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { useEventListener } from '@vueuse/core'
import { api } from './api'
import { useAuth } from './auth'

export function useWatchProgress(id: string) {
  const auth = useAuth()
  const media = shallowRef<HTMLVideoElement>()
  const syncFailed = ref(false)
  let started = false
  let lastSeconds = -1
  let lastReport = 0

  function start() {
    if (!auth.user || started) return
    started = true
    lastReport = Date.now()
  }

  async function report() {
    const el = media.value
    const userId = auth.user?.id
    if (!started || !el || !userId) return
    const time = el.ended ? Math.ceil(el.duration) : Math.floor(el.currentTime)
    if (!Number.isFinite(time)) return
    const seconds = Math.max(0, Math.min(86400, time))
    if (seconds === lastSeconds) return
    lastSeconds = seconds
    lastReport = Date.now()
    try {
      await api.reportProgress(id, seconds)
      if (userId === auth.user?.id) syncFailed.value = false
    } catch {
      if (userId !== auth.user?.id || lastSeconds !== seconds) return
      lastSeconds = -1
      syncFailed.value = true
    }
  }

  watch(
    () => auth.user?.id,
    () => {
      started = false
      lastSeconds = -1
      syncFailed.value = false
      if (media.value && !media.value.paused) start()
    },
  )
  // 只打开详情、预加载或拖动未播放的视频都不写历史。
  useEventListener(media, 'playing', start)
  useEventListener(media, 'timeupdate', () => {
    if (Date.now() - lastReport >= 15000 && !media.value?.paused) void report()
  })
  useEventListener(media, ['pause', 'ended'], report)
  useEventListener(document, 'visibilitychange', () => {
    if (document.hidden) void report()
  })
  useEventListener(window, 'pagehide', report)
  onBeforeUnmount(() => {
    void report()
    media.value = undefined
  })
  return { media, syncFailed, report }
}
