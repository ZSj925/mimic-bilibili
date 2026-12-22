<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Trash2 } from 'lucide-vue-next'
import { api, ApiError } from '../api'
import { useAuth } from '../auth'
import type { Video } from '../types'

const props = defineProps<{ video: Video; compact?: boolean }>()
const emit = defineEmits<{ removed: [] }>()
const auth = useAuth()
const isOwner = computed(() => !!auth.user && auth.user.id === props.video.author?.id)
const pending = ref(false)

async function remove() {
  if (!isOwner.value || pending.value) return
  const { id, title } = props.video
  pending.value = true
  try {
    await ElMessageBox.confirm(
      `确定删除《${title}》吗？删除后，其他人将无法在站内观看，你也无法在页面上恢复这条投稿。`,
      '删除视频',
      {
        type: 'warning',
        confirmButtonText: '确认删除',
        confirmButtonClass: 'el-button--danger',
        cancelButtonText: '取消',
        closeOnClickModal: false,
      },
    )
    if (!isOwner.value || props.video.id !== id) return
    await api.deleteVideo(id)
    ElMessage.success('视频已删除')
  } catch (error) {
    // 取消及请求失败保留原页面。若其他窗口已经删除该视频，同步清理过期列表。
    if (!(error instanceof ApiError && error.code === 20002)) return
  } finally {
    pending.value = false
  }
  window.dispatchEvent(new Event('bili:video-removed'))
  emit('removed')
}
</script>

<template>
  <button
    v-if="isOwner"
    type="button"
    class="delete-video"
    :disabled="pending"
    :aria-label="'删除视频《' + video.title + '》'"
    @click="remove"
  >
    <Trash2 :size="14" aria-hidden="true" />{{ compact ? '删除' : '删除视频' }}
  </button>
</template>

<style scoped>
.delete-video {
  display: inline-flex;
  align-items: center;
  flex: none;
  gap: 4px;
  margin-left: auto;
  min-height: 26px;
  color: #656b75;
  font-size: 13px;
}
.delete-video:hover,
.delete-video:focus-visible {
  color: var(--danger);
}
.delete-video:disabled {
  opacity: 0.5;
}
</style>
