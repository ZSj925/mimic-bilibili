<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import type { ComponentPublicInstance } from 'vue'
import { RouterLink } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Heart,
  MessageCircle,
  RefreshCw,
} from 'lucide-vue-next'
import { api } from '../api'
import type { Comment, Reply } from '../types'
import { useAuth } from '../auth'
import Avatar from './Avatar.vue'

const props = defineProps<{
  videoId: string
  uploaderId?: string
  count: number
}>()

const emit = defineEmits<{
  (e: 'update:count', value: number): void
}>()

type SortMode = 'hot' | 'new'

interface ReplyTarget {
  commentId: string
  replyId: string | null
  replyToUserId: string | null
  replyToNickname: string
}

const PAGE_SIZE = 10
const REPLY_LIMIT = 10
const INITIAL_REPLY_COUNT = 3
const MAX_COMMENT_LENGTH = 500

const auth = useAuth()

const comments = ref<Comment[]>([])
const page = ref(1)
const pages = ref(1)
const sort = ref<SortMode>('hot')
const loading = ref(false)
const loadFailed = ref(false)
const expandedCommentIds = ref<string[]>([])
const deletingId = ref<string | null>(null)

const composerContent = ref('')
const submitting = ref(false)
const composerRef = ref<HTMLTextAreaElement | null>(null)

const replyTarget = ref<ReplyTarget | null>(null)
const replyContent = ref('')
const replySubmitting = ref(false)
const replyInputRef = ref<HTMLTextAreaElement | null>(null)

let requestSeq = 0
let disposed = false

const canSubmitComment = computed(() => {
  const length = composerContent.value.trim().length
  return !!auth.user && !submitting.value && length > 0 && length <= MAX_COMMENT_LENGTH
})

const canSubmitReply = computed(() => {
  const length = replyContent.value.trim().length
  return !!replyTarget.value && !replySubmitting.value && length > 0 && length <= MAX_COMMENT_LENGTH
})

const replyPlaceholder = computed(() => {
  const target = replyTarget.value
  if (!target) return '回复评论'
  return target.replyToUserId ? `回复 @${target.replyToNickname}` : '回复评论'
})

function authorName(author: Comment['author']): string {
  return author?.nickname?.trim() || '匿名用户'
}

function spacePath(userId: string): string {
  return `/space/${userId}`
}

function formatTime(value: string): string {
  if (!value) return ''
  const normalized = value.replace('T', ' ').trim()
  return normalized.length > 16 ? normalized.slice(0, 16) : normalized
}

function isOwnAuthor(author: Comment['author']): boolean {
  return !!auth.user && !!author && author.id === auth.user.id
}

function canDeleteComment(comment: Comment): boolean {
  return isOwnAuthor(comment.author)
}

function canDeleteReply(reply: Reply): boolean {
  return isOwnAuthor(reply.author)
}

function isRepliesExpanded(commentId: string): boolean {
  return expandedCommentIds.value.includes(commentId)
}

function toggleReplies(commentId: string): void {
  const index = expandedCommentIds.value.indexOf(commentId)
  if (index >= 0) expandedCommentIds.value.splice(index, 1)
  else expandedCommentIds.value.push(commentId)
}

function visibleReplies(comment: Comment): Reply[] {
  const limit = isRepliesExpanded(comment.id) ? REPLY_LIMIT : INITIAL_REPLY_COUNT
  return comment.replies.slice(0, limit)
}

function expandReplyLabel(comment: Comment): string {
  const count = Math.max(0, Math.min(comment.replies.length, REPLY_LIMIT) - INITIAL_REPLY_COUNT)
  return `展开 ${count} 条回复`
}

function hasMoreReplies(comment: Comment): boolean {
  return comment.replyCount > Math.min(comment.replies.length, REPLY_LIMIT)
}

function replyLimitText(comment: Comment): string {
  return comment.replyCount > REPLY_LIMIT ? `仅展示前 ${REPLY_LIMIT} 条回复` : '仅展示部分回复'
}

async function loadComments(targetPage = page.value): Promise<void> {
  const requestedPage = Math.max(1, targetPage)
  const seq = ++requestSeq
  loading.value = true
  loadFailed.value = false
  page.value = requestedPage

  try {
    const result = await api.comments(props.videoId, {
      page: requestedPage,
      size: PAGE_SIZE,
      sort: sort.value,
      replyLimit: REPLY_LIMIT,
    })
    if (disposed || seq !== requestSeq) return
    comments.value = result.records
    page.value = result.page > 0 ? result.page : requestedPage
    pages.value = Math.max(1, result.pages)
  } catch {
    if (disposed || seq !== requestSeq) return
    comments.value = []
    loadFailed.value = true
  } finally {
    if (!disposed && seq === requestSeq) loading.value = false
  }
}

function closeReplyEditor(): void {
  replyTarget.value = null
  replyContent.value = ''
}

function resetForVideo(): void {
  requestSeq += 1
  loading.value = false
  loadFailed.value = false
  comments.value = []
  page.value = 1
  pages.value = 1
  sort.value = 'hot'
  expandedCommentIds.value = []
  deletingId.value = null
  composerContent.value = ''
  closeReplyEditor()
}

function changeSort(mode: SortMode): void {
  if (sort.value === mode) return
  sort.value = mode
  closeReplyEditor()
  void loadComments(1)
}

async function goToPage(target: number): Promise<void> {
  if (loading.value || target < 1 || target > pages.value || target === page.value) return
  closeReplyEditor()
  await loadComments(target)
}

function handleComposerFocus(): void {
  if (auth.user) return
  auth.requireLogin()
  composerRef.value?.blur()
}

function handleComposerKeydown(event: KeyboardEvent): void {
  if (event.isComposing || event.key !== 'Enter' || !(event.ctrlKey || event.metaKey)) return
  event.preventDefault()
  void submitComment()
}

async function submitComment(): Promise<void> {
  const content = composerContent.value.trim()
  if (!content || submitting.value) return
  if (!auth.requireLogin()) return

  const videoId = props.videoId
  submitting.value = true
  try {
    const result = await api.comment(videoId, { content })
    if (disposed || props.videoId !== videoId) return
    emit('update:count', result.commentCount)
    composerContent.value = ''
    ElMessage.success('评论已发布')
    await loadComments(1)
  } catch {
    // 失败提示由 api 层统一处理，保留输入内容便于重试
  } finally {
    submitting.value = false
  }
}

function openReply(comment: Comment, reply?: Reply): void {
  if (replySubmitting.value) return
  if (!auth.requireLogin()) return

  const target: ReplyTarget = reply
    ? {
        commentId: comment.id,
        replyId: reply.id,
        replyToUserId: reply.author?.id ?? null,
        replyToNickname: authorName(reply.author),
      }
    : {
        commentId: comment.id,
        replyId: null,
        replyToUserId: null,
        replyToNickname: '',
      }

  const current = replyTarget.value
  const sameTarget = current?.commentId === target.commentId && current?.replyId === target.replyId
  replyTarget.value = target
  if (!sameTarget) replyContent.value = ''

  void nextTick(() => {
    replyInputRef.value?.focus()
  })
}

function setReplyInputRef(el: Element | ComponentPublicInstance | null): void {
  replyInputRef.value =
    typeof HTMLTextAreaElement !== 'undefined' && el instanceof HTMLTextAreaElement ? el : null
}

function cancelReply(): void {
  if (replySubmitting.value) return
  closeReplyEditor()
}

function handleReplyKeydown(event: KeyboardEvent, comment: Comment): void {
  if (event.isComposing || event.key !== 'Enter' || !(event.ctrlKey || event.metaKey)) return
  event.preventDefault()
  void submitReply(comment)
}

async function submitReply(comment: Comment): Promise<void> {
  const target = replyTarget.value
  const content = replyContent.value.trim()
  if (!target || target.commentId !== comment.id || !content || replySubmitting.value) return
  if (!auth.requireLogin()) return

  const videoId = props.videoId
  const payload: { content: string; parentId: string; replyToUserId?: string } = {
    content,
    parentId: comment.id,
  }
  if (target.replyToUserId) payload.replyToUserId = target.replyToUserId

  replySubmitting.value = true
  try {
    const result = await api.comment(videoId, payload)
    if (disposed || props.videoId !== videoId) return
    emit('update:count', result.commentCount)
    if (!expandedCommentIds.value.includes(comment.id)) {
      expandedCommentIds.value.push(comment.id)
    }
    closeReplyEditor()
    ElMessage.success('回复已发布')
    await loadComments(page.value)
  } catch {
    // 失败提示由 api 层统一处理，保留回复内容便于重试
  } finally {
    replySubmitting.value = false
  }
}

async function confirmDelete(message: string, title = '删除评论'): Promise<boolean> {
  try {
    await ElMessageBox.confirm(message, title, {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
    return true
  } catch {
    return false
  }
}

async function handleDeleteComment(comment: Comment): Promise<void> {
  if (deletingId.value || !canDeleteComment(comment)) return
  if (!auth.requireLogin()) return
  const videoId = props.videoId
  const confirmed = await confirmDelete('确定删除这条评论吗？删除后不可恢复。')
  if (!confirmed || disposed || props.videoId !== videoId) return

  deletingId.value = comment.id
  try {
    await api.deleteComment(videoId, comment.id)
    if (disposed || props.videoId !== videoId) return
    comments.value = comments.value.filter((item) => item.id !== comment.id)
    emit('update:count', Math.max(0, props.count - 1))
    if (replyTarget.value?.commentId === comment.id) closeReplyEditor()
    ElMessage.success('评论已删除')
    const nextPage = comments.value.length === 0 && page.value > 1 ? page.value - 1 : page.value
    await loadComments(nextPage)
  } catch {
    // 失败提示由 api 层统一处理
  } finally {
    deletingId.value = null
  }
}

async function handleDeleteReply(comment: Comment, reply: Reply): Promise<void> {
  if (deletingId.value || !canDeleteReply(reply)) return
  if (!auth.requireLogin()) return
  const videoId = props.videoId
  const confirmed = await confirmDelete('确定删除这条回复吗？删除后不可恢复。', '删除回复')
  if (!confirmed || disposed || props.videoId !== videoId) return

  deletingId.value = reply.id
  try {
    await api.deleteComment(videoId, reply.id)
    if (disposed || props.videoId !== videoId) return
    const parent = comments.value.find((item) => item.id === comment.id)
    if (parent) {
      parent.replies = parent.replies.filter((item) => item.id !== reply.id)
      parent.replyCount = Math.max(0, parent.replyCount - 1)
    }
    emit('update:count', Math.max(0, props.count - 1))
    if (replyTarget.value?.replyId === reply.id) closeReplyEditor()
    ElMessage.success('回复已删除')
    await loadComments(page.value)
  } catch {
    // 失败提示由 api 层统一处理
  } finally {
    deletingId.value = null
  }
}

watch(
  () => props.videoId,
  (videoId) => {
    resetForVideo()
    if (videoId) void loadComments(1)
  },
  { immediate: true },
)

onBeforeUnmount(() => {
  disposed = true
  requestSeq += 1
})
</script>

<template>
  <section class="comment-section" aria-label="评论区">
    <header class="comment-header">
      <h2 class="comment-title">
        评论
        <span class="comment-count">{{ props.count }}</span>
      </h2>
      <div class="sort-tabs" aria-label="评论排序">
        <button
          type="button"
          class="sort-tab"
          :class="{ active: sort === 'hot' }"
          :aria-pressed="sort === 'hot'"
          @click="changeSort('hot')"
        >
          最热
        </button>
        <button
          type="button"
          class="sort-tab"
          :class="{ active: sort === 'new' }"
          :aria-pressed="sort === 'new'"
          @click="changeSort('new')"
        >
          最新
        </button>
      </div>
    </header>

    <div class="composer">
      <RouterLink v-if="auth.user" :to="spacePath(auth.user.id)" class="avatar-link" aria-label="我的主页">
        <Avatar :user="auth.user" :size="40" />
      </RouterLink>
      <span v-else class="avatar-wrap">
        <Avatar :user="null" :size="40" />
      </span>

      <div class="composer-main">
        <div class="composer-box">
          <textarea
            ref="composerRef"
            v-model="composerContent"
            class="composer-input"
            :readonly="!auth.user"
            :placeholder="auth.user ? '发一条友善的评论' : '登录后发表评论'"
            :maxlength="MAX_COMMENT_LENGTH"
            rows="3"
            aria-label="评论内容"
            @focus="handleComposerFocus"
            @keydown="handleComposerKeydown"
          ></textarea>
          <div class="composer-footer">
            <span class="char-count" :class="{ limit: composerContent.length >= MAX_COMMENT_LENGTH }">
              {{ composerContent.length }}/{{ MAX_COMMENT_LENGTH }}
            </span>
            <button type="button" class="publish-btn" :disabled="!canSubmitComment" @click="submitComment">
              {{ submitting ? '发布中...' : '发布' }}
            </button>
          </div>
        </div>
      </div>
    </div>

    <div v-if="loading" class="state-block" role="status" aria-live="polite">
      <span class="spinner" aria-hidden="true"></span>
      <span>评论加载中...</span>
    </div>

    <div v-else-if="loadFailed" class="state-block">
      <RefreshCw :size="28" class="state-icon" aria-hidden="true" />
      <p>评论加载失败，请稍后重试</p>
      <button type="button" class="retry-btn" @click="loadComments(page)">
        <RefreshCw :size="14" aria-hidden="true" />
        重新加载
      </button>
    </div>

    <div v-else-if="comments.length === 0" class="state-block">
      <MessageCircle :size="32" class="state-icon" aria-hidden="true" />
      <p>还没有评论，快来抢沙发吧～</p>
    </div>

    <template v-else>
      <ul class="comment-list">
        <li v-for="comment in comments" :key="comment.id" class="comment-item">
          <div class="comment-main">
            <RouterLink
              v-if="comment.author"
              :to="spacePath(comment.author.id)"
              class="avatar-link"
              aria-label="用户主页"
            >
              <Avatar :user="comment.author" :size="40" />
            </RouterLink>
            <span v-else class="avatar-wrap">
              <Avatar :user="null" :size="40" />
            </span>

            <div class="comment-body">
              <div class="comment-meta">
                <RouterLink v-if="comment.author" :to="spacePath(comment.author.id)" class="author-name">
                  {{ authorName(comment.author) }}
                  <b v-if="comment.author.id === uploaderId" class="uploader">UP</b>
                </RouterLink>
                <span v-else class="author-name muted">匿名用户</span>
              </div>
              <p class="comment-content">{{ comment.content }}</p>
              <div class="comment-actions">
                <span class="comment-time">{{ formatTime(comment.createTime) }}</span>
                <span class="like-stat" title="点赞数">
                  <Heart :size="14" aria-hidden="true" />
                  {{ comment.likeCount }}
                </span>
                <button type="button" class="action-btn" @click="openReply(comment)">回复</button>
                <button
                  v-if="canDeleteComment(comment)"
                  type="button"
                  class="action-btn danger"
                  :disabled="deletingId !== null"
                  @click="handleDeleteComment(comment)"
                >
                  {{ deletingId === comment.id ? '删除中...' : '删除' }}
                </button>
              </div>
            </div>
          </div>

          <div v-if="comment.replies.length > 0" class="replies-wrap">
            <ul class="reply-list">
              <li v-for="reply in visibleReplies(comment)" :key="reply.id" class="reply-item">
                <RouterLink
                  v-if="reply.author"
                  :to="spacePath(reply.author.id)"
                  class="avatar-link"
                  aria-label="用户主页"
                >
                  <Avatar :user="reply.author" :size="28" />
                </RouterLink>
                <span v-else class="avatar-wrap">
                  <Avatar :user="null" :size="28" />
                </span>

                <div class="reply-body">
                  <div class="reply-meta">
                    <RouterLink v-if="reply.author" :to="spacePath(reply.author.id)" class="author-name">
                      {{ authorName(reply.author) }}
                      <b v-if="reply.author.id === uploaderId" class="uploader">UP</b>
                    </RouterLink>
                    <span v-else class="author-name muted">匿名用户</span>
                    <template v-if="reply.replyToUser">
                      <span class="reply-to-label">回复</span>
                      <RouterLink :to="spacePath(reply.replyToUser.id)" class="reply-to-user">
                        @{{ authorName(reply.replyToUser) }}
                      </RouterLink>
                    </template>
                  </div>
                  <p class="reply-content">{{ reply.content }}</p>
                  <div class="reply-actions">
                    <span class="comment-time">{{ formatTime(reply.createTime) }}</span>
                    <button type="button" class="action-btn" @click="openReply(comment, reply)">回复</button>
                    <button
                      v-if="canDeleteReply(reply)"
                      type="button"
                      class="action-btn danger"
                      :disabled="deletingId !== null"
                      @click="handleDeleteReply(comment, reply)"
                    >
                      {{ deletingId === reply.id ? '删除中...' : '删除' }}
                    </button>
                  </div>
                </div>
              </li>
            </ul>

            <button
              v-if="comment.replies.length > INITIAL_REPLY_COUNT"
              type="button"
              class="expand-replies-btn"
              @click="toggleReplies(comment.id)"
            >
              <ChevronUp v-if="isRepliesExpanded(comment.id)" :size="14" aria-hidden="true" />
              <ChevronDown v-else :size="14" aria-hidden="true" />
              {{ isRepliesExpanded(comment.id) ? '收起回复' : expandReplyLabel(comment) }}
            </button>
            <p v-if="isRepliesExpanded(comment.id) && hasMoreReplies(comment)" class="reply-limit-tip">
              {{ replyLimitText(comment) }}
            </p>
          </div>

          <div v-if="replyTarget && replyTarget.commentId === comment.id" class="reply-editor">
            <div class="reply-editor-box">
              <textarea
                :ref="setReplyInputRef"
                v-model="replyContent"
                class="reply-textarea"
                :placeholder="replyPlaceholder"
                :maxlength="MAX_COMMENT_LENGTH"
                rows="2"
                aria-label="回复内容"
                @keydown="handleReplyKeydown($event, comment)"
              ></textarea>
              <div class="reply-editor-footer">
                <span v-if="replyTarget?.replyToUserId" class="reply-target">
                  回复 @{{ replyTarget?.replyToNickname }}
                </span>
                <span class="char-count" :class="{ limit: replyContent.length >= MAX_COMMENT_LENGTH }">
                  {{ replyContent.length }}/{{ MAX_COMMENT_LENGTH }}
                </span>
                <div class="reply-editor-actions">
                  <button type="button" class="cancel-btn" :disabled="replySubmitting" @click="cancelReply">
                    取消
                  </button>
                  <button
                    type="button"
                    class="publish-btn compact"
                    :disabled="!canSubmitReply"
                    @click="submitReply(comment)"
                  >
                    {{ replySubmitting ? '发布中...' : '发布' }}
                  </button>
                </div>
              </div>
            </div>
          </div>
        </li>
      </ul>

      <div v-if="pages > 1" class="pagination">
        <button type="button" class="page-btn" :disabled="page <= 1 || loading" @click="goToPage(page - 1)">
          <ChevronLeft :size="14" aria-hidden="true" />
          上一页
        </button>
        <span class="page-info">{{ page }} / {{ pages }}</span>
        <button
          type="button"
          class="page-btn"
          :disabled="page >= pages || loading"
          @click="goToPage(page + 1)"
        >
          下一页
          <ChevronRight :size="14" aria-hidden="true" />
        </button>
      </div>
    </template>
  </section>
</template>

<style scoped lang="scss">
.comment-section {
  --comment-border: #e3e5e7;
  --comment-bg-soft: #f6f7f8;
  --comment-text: #18191c;
  --comment-text-secondary: #61666d;
  width: 100%;
  min-width: 0;
  color: var(--comment-text);
  font-size: 14px;
  line-height: 1.5;

  *,
  *::before,
  *::after {
    box-sizing: border-box;
  }

  a {
    text-decoration: none;
  }

  button {
    font-family: inherit;
    cursor: pointer;
  }

  button:disabled {
    cursor: not-allowed;
  }

  button:focus-visible,
  a:focus-visible {
    outline: 2px solid var(--blue, #00aeec);
    outline-offset: 2px;
  }
}

@keyframes comment-spin {
  to {
    transform: rotate(360deg);
  }
}

.comment-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}

.comment-title {
  display: flex;
  align-items: baseline;
  gap: 6px;
  margin: 0;
  color: var(--comment-text);
  font-size: 20px;
  font-weight: 600;
  line-height: 1.3;
}

.comment-count {
  color: var(--muted, #9499a0);
  font-size: 14px;
  font-weight: 400;
}

.sort-tabs {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px;
  border-radius: 999px;
  background: var(--comment-bg-soft);
}

.sort-tab {
  padding: 4px 12px;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: var(--comment-text-secondary);
  font-size: 13px;
  line-height: 1.5;
  transition:
    color 0.2s ease,
    background-color 0.2s ease,
    box-shadow 0.2s ease;
}

.sort-tab:hover {
  color: var(--blue, #00aeec);
}

.sort-tab.active {
  background: #fff;
  color: var(--blue, #00aeec);
  font-weight: 600;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
}

.composer {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 12px;
}

.avatar-link,
.avatar-wrap {
  display: inline-flex;
  flex-shrink: 0;
  border-radius: 50%;
  line-height: 0;
}

.avatar-link {
  transition: opacity 0.2s ease;
}

.avatar-link:hover {
  opacity: 0.85;
}

.composer-main {
  flex: 1;
  min-width: 0;
}

.composer-box {
  overflow: hidden;
  border: 1px solid var(--comment-border);
  border-radius: 8px;
  background: #fff;
  transition:
    border-color 0.2s ease,
    box-shadow 0.2s ease;
}

.composer-box:focus-within {
  border-color: var(--blue, #00aeec);
  box-shadow: 0 0 0 2px rgba(0, 174, 236, 0.1);
}

.composer-input {
  display: block;
  width: 100%;
  min-height: 74px;
  padding: 10px 12px;
  border: 0;
  outline: none;
  resize: vertical;
  background: transparent;
  color: var(--comment-text);
  font-family: inherit;
  font-size: 14px;
  line-height: 1.6;
}

.composer-input::placeholder,
.reply-textarea::placeholder {
  color: #a0a6ad;
}

.composer-input[readonly] {
  cursor: pointer;
}

.composer-footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  padding: 6px 10px;
  border-top: 1px solid #f1f2f3;
  background: #fff;
}

.char-count {
  color: var(--muted, #9499a0);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.char-count.limit {
  color: var(--pink, #fb7299);
}

.publish-btn {
  padding: 6px 18px;
  border: 0;
  border-radius: 6px;
  background: var(--blue, #00aeec);
  color: #fff;
  font-size: 13px;
  font-weight: 500;
  line-height: 1.5;
  transition:
    background-color 0.2s ease,
    opacity 0.2s ease;
}

.publish-btn:hover:not(:disabled) {
  background: #009ee0;
}

.publish-btn:active:not(:disabled) {
  background: #008fcc;
}

.publish-btn:disabled {
  opacity: 0.45;
}

.publish-btn.compact {
  padding: 5px 14px;
}

.state-block {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 44px 16px;
  color: var(--muted, #9499a0);
  font-size: 14px;
  text-align: center;
}

.state-block p {
  margin: 0;
}

.state-icon {
  color: #c9cdd2;
}

.spinner {
  width: 20px;
  height: 20px;
  border: 2px solid #e3e5e7;
  border-top-color: var(--blue, #00aeec);
  border-radius: 50%;
  animation: comment-spin 0.8s linear infinite;
}

.retry-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: 4px;
  padding: 6px 16px;
  border: 1px solid var(--blue, #00aeec);
  border-radius: 999px;
  background: #fff;
  color: var(--blue, #00aeec);
  font-size: 13px;
  line-height: 1.5;
  transition:
    background-color 0.2s ease,
    color 0.2s ease;
}

.retry-btn:hover {
  background: var(--blue, #00aeec);
  color: #fff;
}

.comment-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.comment-item {
  padding: 16px 0;
}

.comment-item:first-child {
  padding-top: 4px;
}

.comment-item + .comment-item {
  border-top: 1px solid #f1f2f3;
}

.comment-main {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.comment-body {
  flex: 1;
  min-width: 0;
}

.comment-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 3px;
}

.author-name {
  max-width: 100%;
  overflow: hidden;
  color: var(--comment-text-secondary);
  font-size: 14px;
  font-weight: 500;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
  transition: color 0.2s ease;
}

.author-name:hover {
  color: var(--blue, #00aeec);
}

.author-name.muted {
  color: var(--muted, #9499a0);
  cursor: default;
}

.comment-content {
  margin: 0;
  color: var(--comment-text);
  font-size: 15px;
  line-height: 1.65;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.comment-actions,
.reply-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 6px;
  color: var(--muted, #9499a0);
  font-size: 12px;
  line-height: 1.5;
}

.comment-time {
  color: var(--muted, #9499a0);
  font-variant-numeric: tabular-nums;
}

.like-stat {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  color: var(--muted, #9499a0);
  font-variant-numeric: tabular-nums;
}

.action-btn {
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--muted, #9499a0);
  font-size: 12px;
  line-height: 1.5;
  transition: color 0.2s ease;
}

.action-btn:hover:not(:disabled) {
  color: var(--blue, #00aeec);
}

.action-btn.danger:hover:not(:disabled) {
  color: #f56c6c;
}

.action-btn:disabled {
  opacity: 0.55;
}

.replies-wrap {
  margin: 10px 0 0 52px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f8f9fa;
}

.reply-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.reply-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.reply-body {
  flex: 1;
  min-width: 0;
}

.reply-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  line-height: 1.5;
}

.reply-meta .author-name {
  font-size: 13px;
}

.reply-to-label {
  color: var(--muted, #9499a0);
  font-size: 12px;
}

.reply-to-user {
  max-width: 100%;
  overflow: hidden;
  color: var(--blue, #00aeec);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.reply-to-user:hover {
  text-decoration: underline;
}

.reply-content {
  margin: 2px 0 0;
  color: var(--comment-text);
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.reply-actions {
  margin-top: 3px;
  gap: 12px;
}

.expand-replies-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-top: 10px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--blue, #00aeec);
  font-size: 12px;
  line-height: 1.5;
  transition: color 0.2s ease;
}

.expand-replies-btn:hover {
  color: #009ee0;
}

.expand-replies-btn svg {
  flex-shrink: 0;
}

.reply-limit-tip {
  margin: 8px 0 0;
  color: var(--muted, #9499a0);
  font-size: 12px;
  line-height: 1.5;
}

.reply-editor {
  margin: 10px 0 0 52px;
}

.reply-editor-box {
  overflow: hidden;
  border: 1px solid var(--comment-border);
  border-radius: 8px;
  background: #fff;
  transition:
    border-color 0.2s ease,
    box-shadow 0.2s ease;
}

.reply-editor-box:focus-within {
  border-color: var(--blue, #00aeec);
  box-shadow: 0 0 0 2px rgba(0, 174, 236, 0.1);
}

.reply-textarea {
  display: block;
  width: 100%;
  min-height: 58px;
  padding: 8px 10px;
  border: 0;
  outline: none;
  resize: vertical;
  background: transparent;
  color: var(--comment-text);
  font-family: inherit;
  font-size: 13px;
  line-height: 1.6;
}

.reply-editor-footer {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 6px 8px;
  border-top: 1px solid #f1f2f3;
  background: #fff;
}

.reply-target {
  max-width: 100%;
  overflow: hidden;
  color: var(--blue, #00aeec);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.reply-editor-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
}

.cancel-btn {
  padding: 5px 8px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--comment-text-secondary);
  font-size: 13px;
  line-height: 1.5;
  transition:
    background-color 0.2s ease,
    color 0.2s ease;
}

.cancel-btn:hover:not(:disabled) {
  background: #f1f2f3;
  color: var(--comment-text);
}

.cancel-btn:disabled {
  opacity: 0.55;
}

.pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 16px 0 4px;
  border-top: 1px solid #f1f2f3;
}

.page-btn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 6px 12px;
  border: 1px solid var(--comment-border);
  border-radius: 6px;
  background: #fff;
  color: var(--comment-text-secondary);
  font-size: 13px;
  line-height: 1.5;
  transition:
    border-color 0.2s ease,
    color 0.2s ease,
    background-color 0.2s ease;
}

.page-btn:hover:not(:disabled) {
  border-color: var(--blue, #00aeec);
  color: var(--blue, #00aeec);
}

.page-btn:disabled {
  opacity: 0.45;
}

.page-info {
  min-width: 56px;
  color: var(--comment-text-secondary);
  font-size: 13px;
  text-align: center;
  font-variant-numeric: tabular-nums;
}

@media (max-width: 640px) {
  .comment-header {
    margin-bottom: 12px;
  }

  .comment-title {
    font-size: 18px;
  }

  .composer {
    gap: 8px;
  }

  .comment-main {
    gap: 10px;
  }

  .replies-wrap,
  .reply-editor {
    margin-left: 0;
  }

  .replies-wrap {
    padding: 10px;
  }

  .comment-content {
    font-size: 14px;
  }

  .reply-content {
    font-size: 13px;
  }

  .comment-actions,
  .reply-actions {
    gap: 12px;
  }

  .publish-btn {
    padding: 6px 16px;
  }

  .pagination {
    gap: 8px;
  }

  .page-btn {
    padding: 6px 10px;
  }
}
.uploader {
  background: var(--pink);
  color: white;
  padding: 1px 4px;
  margin-left: 4px;
  border-radius: 3px;
  font: bold 11px Arial;
}
</style>
