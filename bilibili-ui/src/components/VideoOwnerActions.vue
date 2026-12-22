<script setup lang="ts">
import { computed, defineAsyncComponent, ref, watch } from 'vue'
import { ElDialog } from 'element-plus'
import 'element-plus/es/components/dialog/style/css'
import { PencilLine } from 'lucide-vue-next'
import { api, ApiError } from '../api'
import { useAuth } from '../auth'
import type { Detail, Video } from '../types'
import DeleteVideoButton from './DeleteVideoButton.vue'

const Upload = defineAsyncComponent(() => import('../views/Upload.vue'))
const props = defineProps<{ video: Video; compact?: boolean }>()
const emit = defineEmits<{ updated: [detail: Detail]; removed: [] }>()
const auth = useAuth()
const isOwner = computed(() => !!auth.user && auth.user.id === props.video.author?.id)
const original = ref<Detail>()
const loading = ref(false)
const saving = ref(false)
const open = ref(false)

watch(isOwner, (owner) => {
  if (!owner) open.value = false
})

async function edit() {
  if (!isOwner.value || loading.value || open.value) return
  loading.value = true
  try {
    // 使用作者专用的回填接口，打开编辑器不计入播放量。
    const detail = await api.forEdit(props.video.id)
    if (!isOwner.value || detail.author?.id !== auth.user?.id || detail.id !== props.video.id) return
    original.value = detail
    open.value = true
  } catch (error) {
    if (error instanceof ApiError && error.code === 20002) removed()
  } finally {
    loading.value = false
  }
}

function removed() {
  open.value = false
  window.dispatchEvent(new Event('bili:video-removed'))
  emit('removed')
}

function updated(detail: Detail) {
  open.value = false
  emit('updated', detail)
}
</script>

<template>
  <div v-if="isOwner" class="owner-actions" :class="{ compact }">
    <button
      type="button"
      class="edit-video"
      :disabled="loading"
      :aria-busy="loading"
      :aria-label="'编辑视频《' + video.title + '》'"
      @click="edit"
    >
      <PencilLine :size="14" aria-hidden="true" />{{ compact ? '编辑' : loading ? '加载中' : '编辑视频' }}
    </button>
    <DeleteVideoButton :video="video" :compact="compact" @removed="emit('removed')" />
    <ElDialog
      v-if="open"
      v-model="open"
      append-to-body
      title="编辑视频"
      class="video-edit-dialog"
      width="min(640px, 94vw)"
      align-center
      :close-on-click-modal="false"
      :close-on-press-escape="!saving"
      :show-close="!saving"
    >
      <Upload
        v-if="original"
        :original="original"
        @saving="saving = $event"
        @removed="removed"
        @cancel="open = false"
        @updated="updated"
      />
    </ElDialog>
  </div>
</template>

<style scoped>
:global(.el-dialog.video-edit-dialog) {
  max-height: 92dvh;
  overflow-y: auto;
  border-radius: 12px;
  padding: clamp(16px, 3vw, 24px);
}
.owner-actions,
.edit-video {
  display: inline-flex;
  align-items: center;
  flex: none;
  gap: 12px;
  margin-left: auto;
}
.edit-video {
  gap: 4px;
  min-height: 26px;
  font-size: 13px;
  color: var(--brand);
}
.edit-video:hover {
  color: var(--brand-hover);
}
.edit-video:disabled {
  opacity: 0.6;
}
@media (max-width: 420px) {
  .owner-actions.compact {
    gap: 8px;
  }
  .owner-actions.compact :deep(svg) {
    display: none;
  }
}
</style>
