<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink, onBeforeRouteLeave, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { FolderOpen, Image as ImageIcon, Loader, RefreshCw, Scissors, Upload } from 'lucide-vue-next'
import { api, ApiError } from '../api'
import { useAuth } from '../auth'
import type { Category, Detail } from '../types'

const { original } = defineProps<{ original?: Detail }>()
const emit = defineEmits<{
  updated: [detail: Detail]
  removed: []
  cancel: []
  saving: [saving: boolean]
}>()

interface Leaf {
  id: number
  name: string
}
interface LeafGroup {
  id: number
  name: string
  leaves: Leaf[]
}

const MAX_VIDEO = 500 * 1024 * 1024
const MAX_COVER = 5 * 1024 * 1024
const router = useRouter(),
  auth = useAuth()
const mineLink = computed(() => (auth.user ? `/space/${auth.user.id}` : ''))
const videoInput = ref<HTMLInputElement | null>(null),
  coverInput = ref<HTMLInputElement | null>(null)
const videoEl = ref<HTMLVideoElement | null>(null),
  videoFile = ref<File | null>(null),
  coverFile = ref<File | null>(null)
const videoPreview = ref(''),
  coverPreview = ref(''),
  uploadedVideo = ref(''),
  uploadedCover = ref(original?.coverUrl ?? '')
const videoReady = ref(false),
  coverFromCapture = ref(false),
  uploading = ref(false),
  probing = ref(false),
  failed = ref(false)
const duration = ref(0),
  categoryId = ref(original?.categoryId ?? 0),
  progress = ref(0)
const title = ref(original?.title ?? ''),
  description = ref(original?.description ?? '')
const categories = ref<Category[]>([]),
  categoriesLoading = ref(false),
  categoriesFailed = ref(false)
const stage = ref<'' | 'video' | 'cover' | 'publish'>(''),
  dragActive = ref(false)
let dragDepth = 0,
  probeToken = 0

const busy = computed(() => uploading.value || probing.value)
const shownCover = computed(() => coverPreview.value || original?.coverUrl)
const unchanged = computed(
  () =>
    !!original &&
    !coverFile.value &&
    title.value.trim() === original.title &&
    description.value.trim() === (original.description ?? '') &&
    categoryId.value === original.categoryId,
)
const canCapture = computed(() => !!videoFile.value && videoReady.value)
const formattedDuration = computed(() => formatDuration(duration.value))
const stageText = computed(() => {
  if (original) {
    if (failed.value) return '保存失败，请重试'
    return stage.value === 'cover' ? '正在上传封面…' : '正在保存修改…'
  }
  if (failed.value) return '上传中断，可点击重试'
  return uploading.value
    ? { video: '正在上传视频…', cover: '正在上传封面…', publish: '正在发布投稿…', '': '准备上传…' }[
        stage.value
      ]
    : ''
})
const submitText = computed(() => {
  if (original) return uploading.value ? '保存中…' : '保存修改'
  return uploading.value ? '上传中…' : failed.value ? '重新发布' : '立即投稿'
})
const categoryGroups = computed<LeafGroup[]>(() => {
  const walk = (node: Category, trail: string[], out: Leaf[]) => {
    const children = node.children ?? []
    if (!children.length) {
      out.push({ id: node.id, name: trail.join(' / ') || node.name })
      return
    }
    children.forEach((child) => walk(child, [...trail, child.name], out))
  }
  return categories.value
    .map((root) => {
      const leaves: Leaf[] = [],
        children = root.children ?? []
      if (children.length) children.forEach((child) => walk(child, [child.name], leaves))
      else leaves.push({ id: root.id, name: root.name })
      return { id: root.id, name: children.length ? root.name : '', leaves }
    })
    .filter((group) => group.leaves.length > 0)
})

function formatDuration(value: number) {
  const total = Math.max(0, Math.round(value)),
    h = Math.floor(total / 3600),
    m = Math.floor((total % 3600) / 60),
    s = total % 60
  return `${h ? `${h}:` : ''}${h ? String(m).padStart(2, '0') : m}:${String(s).padStart(2, '0')}`
}
const formatSize = (bytes: number) =>
  bytes >= 1024 * 1024
    ? `${(bytes / 1024 / 1024).toFixed(1)} MB`
    : `${Math.max(1, Math.round(bytes / 1024))} KB`
const isVideoFile = (file: File) =>
  ['video/mp4', 'video/webm'].includes(file.type) || /\.(mp4|webm)$/i.test(file.name)
const isCoverFile = (file: File) =>
  ['image/jpeg', 'image/png', 'image/webp'].includes(file.type) || /\.(jpe?g|png|webp)$/i.test(file.name)

// 本地探测视频时长：四舍五入取整，限制 1-86400 秒
function readVideoDuration(url: string): Promise<number> {
  return new Promise((resolve, reject) => {
    const el = document.createElement('video')
    const done = (fn: () => void) => {
      el.onloadedmetadata = el.onerror = null
      el.removeAttribute('src')
      el.load()
      fn()
    }
    el.preload = 'metadata'
    el.muted = true
    el.onloadedmetadata = () => {
      // 向上取整，保证最后一帧发送弹幕时不会超过后端保存的时长。
      const raw = el.duration,
        seconds = Math.ceil(raw)
      if (Number.isFinite(raw) && seconds >= 1 && seconds <= 86400) done(() => resolve(seconds))
      else done(() => reject(new Error('duration')))
    }
    el.onerror = () => done(() => reject(new Error('metadata')))
    el.src = url
  })
}

async function pickVideo(file?: File) {
  if (!file || busy.value) return
  if (!isVideoFile(file)) {
    ElMessage.warning('仅支持上传 MP4 或 WebM 视频')
    return
  }
  if (file.size <= 0) {
    ElMessage.warning('视频文件无效，请重新选择')
    return
  }
  if (file.size > MAX_VIDEO) {
    ElMessage.warning('视频大小不能超过 500MB')
    return
  }
  const token = ++probeToken,
    url = URL.createObjectURL(file)
  probing.value = true
  try {
    const seconds = await readVideoDuration(url)
    if (token !== probeToken) {
      URL.revokeObjectURL(url)
      return
    }
    if (videoPreview.value) URL.revokeObjectURL(videoPreview.value)
    uploadedVideo.value = ''
    uploadedCover.value = ''
    failed.value = false
    progress.value = 0
    stage.value = ''
    videoFile.value = file
    videoPreview.value = url
    videoReady.value = false
    duration.value = seconds
    if (coverFromCapture.value) {
      if (coverPreview.value) URL.revokeObjectURL(coverPreview.value)
      coverFile.value = null
      coverPreview.value = ''
      coverFromCapture.value = false
    }
  } catch (error) {
    URL.revokeObjectURL(url)
    if (token === probeToken)
      ElMessage.warning(
        error instanceof Error && error.message === 'duration'
          ? '视频时长需在 1 秒至 86400 秒之间'
          : '无法读取视频信息，请确认文件有效',
      )
  } finally {
    if (token === probeToken) probing.value = false
  }
}

function setCover(file: File | null, captured: boolean) {
  if (coverPreview.value) URL.revokeObjectURL(coverPreview.value)
  coverFile.value = file
  coverPreview.value = file ? URL.createObjectURL(file) : ''
  coverFromCapture.value = captured
  uploadedCover.value = file ? '' : original?.coverUrl ?? ''
  failed.value = false
}
function pickCover(file?: File) {
  if (!file || busy.value) return
  if (!isCoverFile(file)) {
    ElMessage.warning('封面仅支持 JPG、PNG 或 WebP 图片')
    return
  }
  if (file.size <= 0) {
    ElMessage.warning('封面文件无效，请重新选择')
    return
  }
  if (file.size > MAX_COVER) {
    ElMessage.warning('封面大小不能超过 5MB')
    return
  }
  setCover(file, false)
}
function captureCover() {
  if (busy.value) return
  const video = videoEl.value
  if (!video || video.readyState < 2 || !video.videoWidth || !video.videoHeight) {
    ElMessage.warning('视频尚未加载完成，请稍后再试')
    return
  }
  try {
    const canvas = document.createElement('canvas'),
      ctx = canvas.getContext('2d')
    canvas.width = video.videoWidth
    canvas.height = video.videoHeight
    if (!ctx) throw new Error('canvas')
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height)
    canvas.toBlob(
      (blob) => {
        if (!blob) {
          ElMessage.error('截取封面失败，请重试')
          return
        }
        if (blob.size > MAX_COVER) {
          ElMessage.warning('封面大小不能超过 5MB')
          return
        }
        setCover(new File([blob], `cover-${Date.now()}.jpg`, { type: 'image/jpeg' }), true)
      },
      'image/jpeg',
      0.9,
    )
  } catch {
    ElMessage.error('截取封面失败，请重试')
  }
}

function onVideoPick(e: Event) {
  const input = e.target as HTMLInputElement,
    file = input.files?.[0]
  input.value = ''
  void pickVideo(file)
}
function onCoverPick(e: Event) {
  const input = e.target as HTMLInputElement,
    file = input.files?.[0]
  input.value = ''
  pickCover(file)
}
function onDragEnter() {
  if (!busy.value) {
    dragDepth += 1
    dragActive.value = true
  }
}
function onDragLeave() {
  dragDepth = Math.max(0, dragDepth - 1)
  if (!dragDepth) dragActive.value = false
}
function onDrop(e: DragEvent) {
  dragDepth = 0
  dragActive.value = false
  if (!busy.value) void pickVideo(e.dataTransfer?.files[0])
}

async function loadCategories() {
  if (categoriesLoading.value) return
  categoriesLoading.value = true
  categoriesFailed.value = false
  try {
    const list = await api.categories()
    categories.value = Array.isArray(list) ? list : []
  } catch {
    categoriesFailed.value = true
  } finally {
    categoriesLoading.value = false
  }
}

async function submit() {
  if (busy.value || unchanged.value) return
  const cleanTitle = title.value.trim(),
    video = videoFile.value,
    cover = coverFile.value
  const catId = categoryId.value,
    seconds = duration.value
  if (!cleanTitle || cleanTitle.length > 80) {
    ElMessage.warning('请输入 1-80 个字符的标题')
    return
  }
  if (description.value.length > 2000) {
    ElMessage.warning('简介不能超过 2000 个字符')
    return
  }
  if (!categoryGroups.value.some((group) => group.leaves.some((leaf) => leaf.id === catId))) {
    ElMessage.warning('请选择视频分区')
    return
  }
  if (!original && (!video || !videoPreview.value)) {
    ElMessage.warning('请先选择视频')
    return
  }
  if (!cover && !uploadedCover.value) {
    ElMessage.warning('请截取当前帧或上传封面')
    return
  }
  if (!original && (!Number.isInteger(seconds) || seconds < 1 || seconds > 86400)) {
    ElMessage.warning('视频时长需在 1 秒至 86400 秒之间')
    return
  }
  uploading.value = true
  emit('saving', true)
  failed.value = false
  progress.value = 0
  try {
    let videoUrl = uploadedVideo.value
    if (!original && !videoUrl && video) {
      stage.value = 'video'
      const res = await api.upload('video', video, (percent) => {
        progress.value = Math.min(80, Math.max(0, Math.round(percent * 0.8)))
      })
      videoUrl = res.url
      uploadedVideo.value = videoUrl
    }
    let coverUrl = uploadedCover.value
    if (!coverUrl && cover) {
      stage.value = 'cover'
      const start = original ? 0 : 80
      progress.value = start
      const res = await api.upload('cover', cover, (percent) => {
        progress.value = Math.min(99, start + Math.round((percent * (99 - start)) / 100))
      })
      coverUrl = res.url
      uploadedCover.value = coverUrl
    }
    stage.value = 'publish'
    progress.value = 99
    const fields = {
      title: cleanTitle,
      categoryId: catId,
      description: description.value.trim(),
      coverUrl,
    }
    if (original) {
      const detail = await api.updateVideo(original.id, fields)
      window.dispatchEvent(new Event('bili:video-updated'))
      ElMessage.success('视频信息已更新')
      emit('updated', detail)
      return
    }
    const { id } = await api.publish({ ...fields, videoUrl, duration: seconds })
    progress.value = 100
    uploading.value = false
    window.dispatchEvent(new Event('bili:published'))
    ElMessage.success('投稿成功')
    await router.push(`/video/${id}`)
  } catch (error) {
    // 编辑期间被删除的投稿无法再保存，通知列表或播放页清理旧数据。
    if (original && error instanceof ApiError && error.code === 20002) emit('removed')
    else failed.value = true
    stage.value = ''
  } finally {
    uploading.value = false
    emit('saving', false)
  }
}

onBeforeRouteLeave(() => {
  if (uploading.value) {
    ElMessage.info(original ? '正在保存，请稍后再离开' : '正在上传，请稍后再离开投稿页')
    return false
  }
})
onMounted(() => {
  void loadCategories()
})
onBeforeUnmount(() => {
  probeToken += 1
  if (videoPreview.value) URL.revokeObjectURL(videoPreview.value)
  if (coverPreview.value) URL.revokeObjectURL(coverPreview.value)
})
</script>

<template>
  <div class="upload-page" :class="{ editing: original }">
    <div class="shell">
      <aside v-if="!original" class="side">
        <div class="side-title">创作中心</div>
        <nav aria-label="创作中心导航">
          <RouterLink class="nav-item" to="/creator/upload" active-class="active" aria-current="page"
            ><Upload :size="17" />投稿</RouterLink
          >
          <RouterLink v-if="auth.user" class="nav-item" :to="mineLink"
            ><FolderOpen :size="17" />我的投稿</RouterLink
          >
          <span v-else class="nav-item disabled" aria-disabled="true"><FolderOpen :size="17" />我的投稿</span>
        </nav>
        <p class="side-tip">分享你的精彩视频</p>
      </aside>
      <main class="main">
        <header v-if="!original" class="page-head">
          <h1>投稿</h1>
          <p>上传视频并完善信息，发布到黄瓜小站</p>
        </header>
        <form class="form-card" novalidate @submit.prevent="submit">
          <section v-if="!original" class="block">
            <div class="block-head">
              <h2><i class="step">1</i>上传视频</h2>
              <span class="hint">支持 MP4 / WebM，最大 500MB</span>
            </div>
            <div
              class="dropzone"
              :class="{ 'is-drag': dragActive, 'is-disabled': busy }"
              @dragenter.prevent="onDragEnter"
              @dragover.prevent
              @dragleave.prevent="onDragLeave"
              @drop.prevent="onDrop"
            >
              <template v-if="videoFile">
                <video
                  ref="videoEl"
                  class="preview"
                  :src="videoPreview"
                  controls
                  playsinline
                  preload="metadata"
                  @loadeddata="videoReady = true"
                ></video>
                <div class="video-meta">
                  <div class="file-info">
                    <span class="file-name" :title="videoFile.name">{{ videoFile.name }}</span
                    ><span class="file-sub"
                      >{{ formatSize(videoFile.size) }} · 时长 {{ formattedDuration }}</span
                    >
                  </div>
                  <div class="video-actions">
                    <button type="button" class="btn ghost" :disabled="busy" @click="videoInput?.click()">
                      <RefreshCw :size="15" />更换视频
                    </button>
                    <button
                      type="button"
                      class="btn soft"
                      :disabled="busy || !canCapture"
                      @click="captureCover"
                    >
                      <Scissors :size="15" />截取当前帧为封面
                    </button>
                  </div>
                </div>
              </template>
              <button v-else type="button" class="picker" :disabled="busy" @click="videoInput?.click()">
                <span class="pick-icon"><Upload :size="26" /></span>
                <strong>{{ probing ? '正在读取视频信息…' : '拖放视频到此处，或点击选择' }}</strong>
                <span class="pick-sub">支持 MP4、WebM 格式，文件不超过 500MB</span>
              </button>
              <input
                ref="videoInput"
                class="file-input"
                type="file"
                accept="video/mp4,video/webm,.mp4,.webm"
                @change="onVideoPick"
              />
            </div>
          </section>
          <section class="block">
            <div class="block-head">
              <h2 v-if="original">视频封面</h2>
              <h2 v-else><i class="step">2</i>封面与信息</h2>
              <span class="hint">封面支持 JPG / PNG / WebP，最大 5MB</span>
            </div>
            <div class="cover-row">
              <div class="cover-box" :class="{ empty: !shownCover }">
                <img v-if="shownCover" :src="shownCover" alt="视频封面预览" />
                <div v-else class="cover-empty"><ImageIcon :size="24" /><span>暂无封面</span></div>
              </div>
              <div class="cover-side">
                <p v-if="!original" class="cover-tip">可从视频当前画面截取封面，也可以手动上传图片作为封面。</p>
                <div class="cover-actions">
                  <button
                    v-if="!original"
                    type="button"
                    class="btn soft"
                    :disabled="busy || !canCapture"
                    @click="captureCover"
                  >
                    <Scissors :size="15" />截取当前帧
                  </button>
                  <button type="button" class="btn ghost" :disabled="busy" @click="coverInput?.click()">
                    <ImageIcon :size="15" />{{ shownCover ? '更换封面' : '上传封面' }}
                  </button>
                  <button
                    v-if="original && coverFile"
                    type="button"
                    class="link-btn"
                    :disabled="busy"
                    @click="setCover(null, false)"
                  >
                    恢复原封面
                  </button>
                </div>
                <span v-if="coverFile" class="cover-name" :title="coverFile.name">{{ coverFile.name }}</span>
              </div>
            </div>
            <input
              ref="coverInput"
              class="file-input"
              type="file"
              accept="image/jpeg,image/png,image/webp,.jpg,.jpeg,.png,.webp"
              @change="onCoverPick"
            />
            <div class="fields">
              <div class="field">
                <label for="video-title"
                  ><span>标题 <em>*</em></span
                  ><small>{{ title.length }}/80</small></label
                >
                <input
                  id="video-title"
                  v-model="title"
                  class="text-input"
                  type="text"
                  maxlength="80"
                  placeholder="请输入视频标题"
                  :disabled="uploading"
                />
              </div>
              <div class="field">
                <label
                  ><span>分区 <em>*</em></span></label
                >
                <div class="cat-box">
                  <div v-if="categoriesLoading" class="cat-state">
                    <Loader class="spin" :size="15" />正在加载分区…
                  </div>
                  <div v-else-if="categoriesFailed" class="cat-state">
                    分区加载失败，<button type="button" class="link-btn" @click="loadCategories">
                      点击重试
                    </button>
                  </div>
                  <div v-else-if="!categoryGroups.length" class="cat-state">暂无可选分区</div>
                  <div v-else class="cat-groups">
                    <div v-for="group in categoryGroups" :key="group.id" class="cat-group">
                      <span v-if="group.name" class="cat-name">{{ group.name }}</span>
                      <div class="cat-leaves">
                        <button
                          v-for="leaf in group.leaves"
                          :key="leaf.id"
                          type="button"
                          class="cat-leaf"
                          :class="{ active: categoryId === leaf.id }"
                          :aria-pressed="categoryId === leaf.id"
                          :disabled="uploading"
                          @click="categoryId = leaf.id"
                        >
                          {{ leaf.name }}
                        </button>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
              <div class="field">
                <label for="video-desc"
                  ><span>简介</span><small>{{ description.length }}/2000</small></label
                >
                <textarea
                  id="video-desc"
                  v-model="description"
                  class="textarea"
                  maxlength="2000"
                  placeholder="介绍一下视频内容吧（选填）"
                  :disabled="uploading"
                ></textarea>
              </div>
            </div>
          </section>
          <div v-if="uploading || failed" class="status-box" aria-live="polite">
            <div class="status-top">
              <span class="status-left"
                ><Loader v-if="uploading" class="spin" :size="14" />{{ stageText }}</span
              ><span class="status-right"
                ><strong>{{ progress }}%</strong
                ><button v-if="failed" type="button" class="link-btn" @click="submit">重试</button></span
              >
            </div>
            <div
              class="progress-track"
              role="progressbar"
              aria-valuemin="0"
              aria-valuemax="100"
              :aria-valuenow="progress"
            >
              <i :style="{ width: `${progress}%` }"></i>
            </div>
          </div>
          <div class="actions">
            <button v-if="original" type="button" class="btn ghost" :disabled="busy" @click="emit('cancel')">
              取消
            </button>
            <span v-else class="actions-note">请确认视频与信息无误后发布</span>
            <button type="submit" class="btn primary" :disabled="busy || unchanged">
              <Loader v-if="uploading" class="spin" :size="15" />{{ submitText }}
            </button>
          </div>
        </form>
      </main>
    </div>
  </div>
</template>

<style scoped lang="scss">
.upload-page {
  --muted: #9499a0;
  min-height: 100%;
  padding: 20px 20px 48px;
  color: #18191c;
  font:
    14px/1.5 -apple-system,
    BlinkMacSystemFont,
    'Segoe UI',
    'PingFang SC',
    'Microsoft YaHei',
    sans-serif;
  background: #f6f7f8;
}
.upload-page *,
.upload-page *::before,
.upload-page *::after {
  box-sizing: border-box;
}
.shell {
  max-width: 1080px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: 184px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}
.side {
  position: sticky;
  top: 80px;
  padding: 14px 10px 12px;
  background: #fff;
  border: 1px solid #eef0f2;
  border-radius: 10px;
}
.side-title {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 2px 10px 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--muted);
}
.side-title::before {
  content: '';
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
}
.side nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.nav-item {
  display: flex;
  align-items: center;
  gap: 9px;
  height: 40px;
  padding: 0 12px;
  border-radius: 7px;
  color: #18191c;
  text-decoration: none;
  transition:
    background 0.18s,
    color 0.18s;
}
.nav-item:hover,
.nav-item.active {
  color: var(--brand-hover);
}
.nav-item:hover {
  background: #f4f5f6;
}
.nav-item.active {
  background: var(--brand-soft);
  font-weight: 600;
}
.nav-item.disabled {
  color: #b5b9be;
  cursor: not-allowed;
}
.side-tip {
  margin: 14px 6px 2px;
  padding: 10px 10px 4px;
  border-top: 1px solid #f1f2f3;
  font-size: 12px;
  line-height: 1.6;
  color: var(--muted);
}
.main {
  min-width: 0;
}
.page-head {
  margin-bottom: 14px;
}
.page-head h1 {
  margin: 0;
  font-size: 22px;
  font-weight: 600;
  line-height: 1.4;
}
.page-head p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--muted);
}
.form-card {
  padding: 20px 24px 22px;
  background: #fff;
  border: 1px solid #eef0f2;
  border-radius: 10px;
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.02);
}
.block + .block {
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px solid #f1f2f3;
}
.block-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}
.block-head h2 {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}
.step {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand-hover);
  font-size: 12px;
  font-style: normal;
  font-weight: 600;
}
.hint {
  font-size: 12px;
  color: var(--muted);
}
.dropzone {
  position: relative;
  overflow: hidden;
  background: #fafbfc;
  border: 1px dashed #d6d9dc;
  border-radius: 8px;
  transition:
    border-color 0.18s,
    background 0.18s,
    box-shadow 0.18s;
}
.dropzone:hover,
.dropzone.is-drag {
  border-color: var(--brand);
}
.dropzone.is-drag {
  background: var(--brand-tint);
  box-shadow: inset 0 0 0 1px rgba(39, 127, 58, 0.2);
}
.dropzone.is-disabled {
  opacity: 0.72;
}
.picker {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  width: 100%;
  min-height: 180px;
  padding: 24px;
  background: transparent;
  border: 0;
  border-radius: 8px;
  color: #18191c;
  cursor: pointer;
}
.picker:hover:not(:disabled) .pick-icon {
  background: var(--brand-border);
  transform: translateY(-2px);
}
.picker strong {
  margin-top: 2px;
  font-size: 14px;
  font-weight: 500;
}
.pick-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand);
  transition:
    background 0.18s,
    transform 0.18s;
}
.pick-sub {
  font-size: 12px;
  color: var(--muted);
}
.file-input {
  display: none;
}
.upload-page button {
  font-family: inherit;
}
.preview {
  display: block;
  width: 100%;
  max-height: 360px;
  background: #000;
}
.video-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  background: #fafbfc;
  border-top: 1px solid #eef0f2;
}
.file-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1;
  min-width: 0;
}
.file-name,
.cover-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.file-name {
  font-size: 13px;
  font-weight: 500;
}
.file-sub {
  font-size: 12px;
  color: var(--muted);
}
.video-actions,
.cover-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 32px;
  padding: 0 12px;
  border: 1px solid transparent;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
  transition:
    background 0.18s,
    color 0.18s,
    border-color 0.18s;
}
.btn:disabled,
.picker:disabled,
.cat-leaf:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.btn.soft {
  color: var(--brand-hover);
  background: var(--brand-soft);
}
.btn.soft:hover:not(:disabled) {
  background: var(--brand-border);
  color: var(--brand-active);
}
.btn.ghost {
  color: #61666d;
  background: #fff;
  border-color: #dcdfe3;
}
.btn.ghost:hover:not(:disabled) {
  color: var(--brand);
  border-color: var(--brand);
}
.btn.primary {
  height: 36px;
  min-width: 124px;
  padding: 0 24px;
  color: #fff;
  background: var(--brand);
}
.btn.primary:hover:not(:disabled) {
  background: var(--brand-hover);
}
.link-btn {
  padding: 0 2px;
  border: 0;
  background: none;
  color: var(--brand);
  font-size: 12px;
  cursor: pointer;
}
.link-btn:hover {
  text-decoration: underline;
}
.cover-row {
  display: flex;
  align-items: flex-start;
  gap: 18px;
}
.cover-box {
  flex: 0 0 184px;
  width: 184px;
  aspect-ratio: 16 / 9;
  overflow: hidden;
  background: #f1f2f3;
  border: 1px solid #e5e7ea;
  border-radius: 6px;
}
.cover-box.empty {
  background: #fafbfc;
  border-style: dashed;
}
.cover-box img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.cover-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 100%;
  font-size: 12px;
  color: var(--muted);
}
.cover-side {
  flex: 1;
  min-width: 0;
  padding-top: 2px;
}
.cover-tip {
  margin: 0 0 10px;
  font-size: 12px;
  line-height: 1.6;
  color: #61666d;
}
.cover-name {
  display: block;
  margin-top: 8px;
  font-size: 12px;
  color: var(--muted);
}
.fields {
  display: flex;
  flex-direction: column;
  gap: 15px;
  margin-top: 18px;
}
.field label {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 7px;
  font-size: 13px;
  font-weight: 500;
}
.field em {
  color: var(--accent);
  font-style: normal;
}
.field small {
  font-size: 12px;
  font-weight: 400;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}
.text-input,
.textarea {
  width: 100%;
  padding: 8px 11px;
  border: 1px solid #dcdfe3;
  border-radius: 6px;
  background: #fff;
  color: #18191c;
  font: inherit;
  outline: none;
  transition:
    border-color 0.18s,
    box-shadow 0.18s;
}
.text-input {
  height: 36px;
}
.textarea {
  min-height: 86px;
  line-height: 1.6;
  resize: vertical;
}
.text-input::placeholder,
.textarea::placeholder {
  color: #b5b9be;
}
.text-input:hover:not(:disabled),
.textarea:hover:not(:disabled) {
  border-color: #b9bdc2;
}
.text-input:focus,
.textarea:focus {
  border-color: var(--brand);
  box-shadow: 0 0 0 2px rgba(39, 127, 58, 0.12);
}
.text-input:disabled,
.textarea:disabled {
  background: #f7f8f9;
  color: var(--muted);
  cursor: not-allowed;
}
.cat-box {
  max-height: 184px;
  overflow-y: auto;
  padding: 10px 12px;
  background: #fcfcfd;
  border: 1px solid #e5e7ea;
  border-radius: 6px;
}
.cat-state {
  display: flex;
  align-items: center;
  gap: 7px;
  min-height: 30px;
  font-size: 12px;
  color: var(--muted);
}
.cat-groups {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.cat-group {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}
.cat-name {
  flex: 0 0 66px;
  font-size: 12px;
  line-height: 26px;
  color: #61666d;
}
.cat-leaves {
  display: flex;
  flex: 1;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}
.cat-leaf {
  height: 26px;
  padding: 0 10px;
  border: 1px solid #e3e5e8;
  border-radius: 4px;
  background: #fff;
  color: #61666d;
  font-size: 12px;
  cursor: pointer;
  transition:
    color 0.16s,
    border-color 0.16s,
    background 0.16s;
}
.cat-leaf:hover:not(:disabled),
.cat-leaf.active {
  color: var(--brand);
  border-color: var(--brand);
}
.cat-leaf.active {
  background: var(--brand-soft);
  color: var(--brand-hover);
  font-weight: 500;
}
.status-box {
  margin-top: 18px;
  padding: 11px 12px;
  background: #fafbfc;
  border: 1px solid #e5e7ea;
  border-radius: 8px;
}
.status-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-size: 12px;
  color: #61666d;
}
.status-left,
.status-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.status-left {
  gap: 6px;
  min-width: 0;
}
.status-right {
  flex-shrink: 0;
}
.status-right strong {
  color: var(--brand);
  font-variant-numeric: tabular-nums;
}
.progress-track {
  height: 5px;
  margin-top: 8px;
  overflow: hidden;
  border-radius: 999px;
  background: #e9ebee;
}
.progress-track i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, var(--brand), var(--accent));
  transition: width 0.22s ease;
}
.actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 20px;
}
.actions-note {
  font-size: 12px;
  color: var(--muted);
}
.spin {
  animation: spin 1s linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
@media (max-width: 860px) {
  .shell {
    grid-template-columns: 1fr;
    gap: 14px;
  }
  .side {
    position: static;
    padding: 10px;
  }
  .side-title,
  .side-tip {
    display: none;
  }
  .side nav {
    flex-direction: row;
  }
  .nav-item {
    flex: 1;
    justify-content: center;
    height: 36px;
  }
  .form-card {
    padding: 16px;
  }
}
@media (max-width: 560px) {
  .upload-page {
    padding: 14px 12px 32px;
  }
  .block-head {
    flex-direction: column;
    align-items: flex-start;
    gap: 4px;
  }
  .video-meta {
    flex-direction: column;
    align-items: stretch;
  }
  .video-actions .btn {
    flex: 1;
  }
  .cover-row {
    flex-direction: column;
    gap: 12px;
  }
  .cover-box {
    flex-basis: auto;
    width: 100%;
    max-width: 300px;
  }
  .cat-group {
    flex-direction: column;
    gap: 4px;
  }
  .cat-name {
    flex: none;
    line-height: 1.4;
  }
  .actions-note {
    display: none;
  }
  .btn.primary {
    width: 100%;
  }
}
.upload-page.editing {
  padding: 0;
  background: #fff;
  .shell {
    display: block;
  }
  .form-card {
    padding: 0;
    border: 0;
    box-shadow: none;
  }
  .cover-row {
    flex-direction: row;
    align-items: center;
  }
  .cover-box {
    flex-basis: 38%;
    max-width: 168px;
  }
  .cat-groups {
    max-height: 22vh;
    overflow-y: auto;
  }
  .actions {
    justify-content: flex-end;
    .btn {
      width: auto;
    }
  }
}
</style>
