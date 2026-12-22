<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Check, Coins, LoaderCircle, Share2, Star, ThumbsUp, X } from 'lucide-vue-next'
import { api } from '../api'
import { numberLabel as formatCount } from '../format'
import { useAuth } from '../auth'
import type { Interaction } from '../types'

const props = defineProps<{
  videoId: string
  initial: {
    likeCount: number
    coinCount: number
    favoriteCount: number
  }
}>()

const auth = useAuth()

const likeCount = ref(props.initial.likeCount)
const coinCount = ref(props.initial.coinCount)
const favoriteCount = ref(props.initial.favoriteCount)

const liked = ref(false)
const coined = ref(false)
const favorited = ref(false)
const myCoinCount = ref(0)

const interactionLoading = ref(false)
const likePending = ref(false)
const favoritePending = ref(false)
const coinPending = ref(false)
const copying = ref(false)
const copied = ref(false)

// 用于重放图标弹出动效
const likePulse = ref(0)
const coinPulse = ref(0)
const favoritePulse = ref(0)
const sharePulse = ref(0)

const coinDialogVisible = ref(false)
const coinChoice = ref<1 | 2>(1)

let contextVersion = 0
let copyTimer: number | null = null

const loggedIn = computed(() => !!auth.user)
const coinActive = computed(() => coined.value || myCoinCount.value > 0)
const coinAlreadyMaxed = computed(() => coined.value || myCoinCount.value >= 2)
const coinRemainingForVideo = computed(() => Math.max(0, 2 - myCoinCount.value))
const coinMaxSelectable = computed(() => {
  const userCoins = Math.max(0, Math.floor(auth.user?.coin ?? 0))
  return Math.min(coinRemainingForVideo.value, userCoins)
})
const coinLimitHint = computed(() => {
  if (coinMaxSelectable.value >= 2) return ''
  if (coinMaxSelectable.value <= 0) return '硬币不足'
  if (coinRemainingForVideo.value < 2) return '本视频最多还可投 1 枚'
  return '硬币不足，最多可投 1 枚'
})
const userCoinDisplay = computed(() => auth.user?.coin ?? 0)

function applyInteraction(data: Interaction) {
  likeCount.value = data.likeCount
  coinCount.value = data.coinCount
  favoriteCount.value = data.favoriteCount
  liked.value = data.liked
  coined.value = data.coined
  myCoinCount.value = data.myCoinCount
  favorited.value = data.favorited
}

function resetState() {
  likeCount.value = props.initial.likeCount
  coinCount.value = props.initial.coinCount
  favoriteCount.value = props.initial.favoriteCount
  liked.value = false
  coined.value = false
  favorited.value = false
  myCoinCount.value = 0
  interactionLoading.value = false
  likePending.value = false
  favoritePending.value = false
  coinPending.value = false
  coinDialogVisible.value = false
  coinChoice.value = 1
}

function ensureLogin(): boolean {
  if (auth.user) return true
  return auth.requireLogin()
}

// 登录后拉取该视频的互动状态；登录态或视频切换时忽略过期请求
function syncInteraction() {
  const version = ++contextVersion
  resetState()
  if (!auth.user) return

  interactionLoading.value = true
  api
    .interaction(props.videoId)
    .then((data) => {
      if (version !== contextVersion) return
      applyInteraction(data)
    })
    .catch(() => {
      // 错误提示统一由 api 层处理，这里保留 initial 计数
    })
    .finally(() => {
      if (version === contextVersion) interactionLoading.value = false
    })
}

watch(
  [() => auth.user?.id ?? null, () => props.videoId],
  () => {
    syncInteraction()
  },
  { immediate: true },
)

async function toggleLike() {
  if (likePending.value || interactionLoading.value) return
  if (!ensureLogin() || !auth.user) return

  const version = contextVersion
  const desired = !liked.value
  const previousLiked = liked.value
  const previousCount = likeCount.value

  likePending.value = true
  liked.value = desired
  likeCount.value = Math.max(0, previousCount + (desired ? 1 : -1))
  likePulse.value += 1

  try {
    const res = await api.like(props.videoId, desired)
    if (version !== contextVersion) return
    liked.value = res.liked
    likeCount.value = res.likeCount
  } catch {
    if (version !== contextVersion) return
    liked.value = previousLiked
    likeCount.value = previousCount
  } finally {
    if (version === contextVersion) likePending.value = false
  }
}

async function toggleFavorite() {
  if (favoritePending.value || interactionLoading.value) return
  if (!ensureLogin() || !auth.user) return

  const version = contextVersion
  const desired = !favorited.value
  const previousFavorited = favorited.value
  const previousCount = favoriteCount.value

  favoritePending.value = true
  favorited.value = desired
  favoriteCount.value = Math.max(0, previousCount + (desired ? 1 : -1))
  favoritePulse.value += 1

  try {
    const res = await api.favorite(props.videoId, desired)
    if (version !== contextVersion) return
    favorited.value = res.favorited
    favoriteCount.value = res.favoriteCount
  } catch {
    if (version !== contextVersion) return
    favorited.value = previousFavorited
    favoriteCount.value = previousCount
  } finally {
    if (version === contextVersion) favoritePending.value = false
  }
}

function openCoinDialog() {
  if (coinPending.value || interactionLoading.value) return
  if (!ensureLogin() || !auth.user) return

  if (coinAlreadyMaxed.value) {
    ElMessage.info('每个视频最多投 2 枚硬币')
    return
  }
  if (coinMaxSelectable.value <= 0) {
    ElMessage.warning('硬币不足')
    return
  }

  coinChoice.value = 1
  coinDialogVisible.value = true
}

function closeCoinDialog() {
  if (coinPending.value) return
  coinDialogVisible.value = false
}

async function confirmCoin() {
  if (coinPending.value) return
  if (!auth.user) {
    coinDialogVisible.value = false
    return
  }

  const count = coinChoice.value
  if (coinMaxSelectable.value < count || coinMaxSelectable.value <= 0) return

  const version = contextVersion
  coinPending.value = true

  try {
    const res = await api.coin(props.videoId, count)
    if (version !== contextVersion) return
    coined.value = res.coined
    coinCount.value = res.coinCount
    myCoinCount.value = res.myCoinCount
    if (auth.user) auth.user.coin = res.remainCoin
    coinDialogVisible.value = false
    coinPulse.value += 1
    ElMessage.success('投币成功')
  } catch {
    // 错误提示统一由 api 层处理，避免重复提示
    if (version === contextVersion) coinDialogVisible.value = false
  } finally {
    if (version === contextVersion) coinPending.value = false
  }
}

function legacyCopy(text: string): boolean {
  const textarea = document.createElement('textarea')
  textarea.value = text
  textarea.setAttribute('readonly', '')
  textarea.style.position = 'fixed'
  textarea.style.top = '-9999px'
  textarea.style.opacity = '0'
  document.body.appendChild(textarea)
  textarea.focus()
  textarea.select()

  let succeeded = false
  try {
    succeeded = typeof document.execCommand === 'function' && document.execCommand('copy')
  } catch {
    succeeded = false
  }
  document.body.removeChild(textarea)
  return succeeded
}

async function copyShareUrl() {
  if (copying.value) return

  const url = window.location.href
  copying.value = true
  let succeeded = false

  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(url)
      succeeded = true
    } else {
      succeeded = legacyCopy(url)
    }
  } catch {
    succeeded = legacyCopy(url)
  } finally {
    copying.value = false
  }

  if (!succeeded) {
    ElMessage.warning('复制失败，请手动复制视频链接')
    return
  }

  copied.value = true
  sharePulse.value += 1
  ElMessage.success('视频链接已复制')

  if (copyTimer !== null) window.clearTimeout(copyTimer)
  copyTimer = window.setTimeout(() => {
    copied.value = false
    copyTimer = null
  }, 1600)
}

function handleKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && coinDialogVisible.value) {
    closeCoinDialog()
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  contextVersion += 1
  window.removeEventListener('keydown', handleKeydown)
  if (copyTimer !== null) {
    window.clearTimeout(copyTimer)
    copyTimer = null
  }
})
</script>

<template>
  <section class="video-actions" aria-label="视频互动">
    <div class="action-bar">
      <button
        type="button"
        class="action-btn"
        :class="{
          'is-active': liked,
          'is-busy': likePending || (loggedIn && interactionLoading),
        }"
        aria-label="点赞"
        title="点赞"
        :aria-pressed="liked"
        :disabled="likePending || (loggedIn && interactionLoading)"
        @click="toggleLike"
      >
        <span :key="`like-${likePulse}`" class="action-icon" :class="{ pulse: likePulse > 0 }">
          <ThumbsUp :size="28" :stroke-width="1.8" />
        </span>
        <span class="action-text">
          <span class="action-label">点赞</span>
          <span class="action-count">{{ formatCount(likeCount) }}</span>
        </span>
      </button>

      <button
        type="button"
        class="action-btn action-coin"
        :class="{
          'is-active': coinActive,
          'is-busy': coinPending || (loggedIn && interactionLoading),
        }"
        aria-label="投币"
        title="投币"
        :disabled="coinPending || (loggedIn && (interactionLoading || coinAlreadyMaxed))"
        @click="openCoinDialog"
      >
        <span :key="`coin-${coinPulse}`" class="action-icon" :class="{ pulse: coinPulse > 0 }">
          <Coins :size="28" :stroke-width="1.8" />
        </span>
        <span class="action-text">
          <span class="action-label">投币</span>
          <span class="action-count">{{ formatCount(coinCount) }}</span>
        </span>
      </button>

      <button
        type="button"
        class="action-btn action-favorite"
        :class="{
          'is-active': favorited,
          'is-busy': favoritePending || (loggedIn && interactionLoading),
        }"
        aria-label="收藏"
        title="收藏"
        :aria-pressed="favorited"
        :disabled="favoritePending || (loggedIn && interactionLoading)"
        @click="toggleFavorite"
      >
        <span :key="`favorite-${favoritePulse}`" class="action-icon" :class="{ pulse: favoritePulse > 0 }">
          <Star :size="28" :stroke-width="1.8" />
        </span>
        <span class="action-text">
          <span class="action-label">收藏</span>
          <span class="action-count">{{ formatCount(favoriteCount) }}</span>
        </span>
      </button>

      <button
        type="button"
        class="action-btn"
        :class="{
          'is-active': copied,
          'is-busy': copying,
        }"
        aria-label="分享并复制视频链接"
        title="复制视频链接"
        :disabled="copying"
        @click="copyShareUrl"
      >
        <span :key="`share-${sharePulse}`" class="action-icon" :class="{ pulse: sharePulse > 0 }">
          <Check v-if="copied" :size="28" :stroke-width="1.8" />
          <Share2 v-else :size="28" :stroke-width="1.8" />
        </span>
        <span class="action-text">
          <span class="action-label">分享</span>
        </span>
      </button>
    </div>

    <Transition name="coin-fade">
      <div v-if="coinDialogVisible" class="coin-mask" @click.self="closeCoinDialog">
        <div class="coin-dialog" role="dialog" aria-modal="true" aria-labelledby="video-coin-title">
          <button
            type="button"
            class="dialog-close"
            aria-label="关闭投币弹窗"
            :disabled="coinPending"
            @click="closeCoinDialog"
          >
            <X :size="18" />
          </button>

          <div class="dialog-head">
            <span class="dialog-emblem">
              <Coins :size="30" :stroke-width="1.8" />
            </span>
            <h3 id="video-coin-title" class="dialog-title">为这个视频投币</h3>
            <p class="dialog-desc">每视频最多可投 2 枚硬币，当前已投 {{ myCoinCount }} 枚</p>
          </div>

          <div class="coin-options" role="radiogroup" aria-label="选择投币数量">
            <button
              type="button"
              role="radio"
              class="coin-option"
              :class="{ selected: coinChoice === 1 }"
              :aria-checked="coinChoice === 1"
              :disabled="coinPending || coinMaxSelectable < 1"
              @click="coinChoice = 1"
            >
              <Coins :size="22" :stroke-width="1.8" />
              <span class="coin-option-title">1 枚</span>
              <span class="coin-option-sub">消耗 1 硬币</span>
            </button>
            <button
              type="button"
              role="radio"
              class="coin-option"
              :class="{ selected: coinChoice === 2 }"
              :aria-checked="coinChoice === 2"
              :disabled="coinPending || coinMaxSelectable < 2"
              @click="coinChoice = 2"
            >
              <Coins :size="22" :stroke-width="1.8" />
              <span class="coin-option-title">2 枚</span>
              <span class="coin-option-sub">消耗 2 硬币</span>
            </button>
          </div>

          <div class="coin-balance">
            <span>我的硬币：{{ userCoinDisplay }} 枚</span>
            <span v-if="coinLimitHint" class="coin-balance-hint">{{ coinLimitHint }}</span>
          </div>

          <div class="dialog-actions">
            <button type="button" class="dialog-btn cancel" :disabled="coinPending" @click="closeCoinDialog">
              再想想
            </button>
            <button
              type="button"
              class="dialog-btn confirm"
              :disabled="coinPending || coinMaxSelectable < coinChoice"
              :aria-busy="coinPending"
              @click="confirmCoin"
            >
              <LoaderCircle v-if="coinPending" :size="16" class="btn-spinner" />
              <span>{{ coinPending ? '投币中…' : `确认投币 ${coinChoice} 枚` }}</span>
            </button>
          </div>
        </div>
      </div>
    </Transition>
  </section>
</template>

<style scoped lang="scss">
.video-actions {
  --action-border: #e3e5e7;
  --action-text: #18191c;
  --action-text-soft: #61666d;
  width: 100%;
  background: #fff;
  color: var(--action-text);
  font-size: 13px;
  line-height: 1.5;

  *,
  *::before,
  *::after {
    box-sizing: border-box;
  }

  button {
    font-family: inherit;
    cursor: pointer;
    appearance: none;
  }

  button:disabled {
    cursor: not-allowed;
  }
}

.action-bar {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  align-items: start;
  gap: 4px;
  width: 100%;
  padding: 10px 4px;
  background: #fff;
}

.action-btn {
  display: inline-flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-start;
  gap: 4px;
  min-width: 0;
  width: 100%;
  padding: 8px 4px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: var(--muted, #9499a0);
  font-size: 13px;
  line-height: 1.3;
  transition:
    color 0.2s ease,
    background-color 0.2s ease,
    transform 0.2s ease;
  -webkit-tap-highlight-color: transparent;
  user-select: none;

  &:hover:not(:disabled) {
    color: var(--brand);
    background: rgba(39, 127, 58, 0.06);
  }

  &:active:not(:disabled) {
    transform: scale(0.96);
  }

  &:focus-visible {
    outline: 2px solid var(--brand);
    outline-offset: 2px;
  }

  &:disabled {
    opacity: 0.45;
  }

  &.is-active {
    color: var(--brand);
  }

  &.is-active .action-icon :deep(svg) {
    fill: currentColor;
    fill-opacity: 0.18;
  }

  &.action-coin:hover:not(:disabled) {
    color: var(--gold-text);
    background: var(--gold-soft);
  }

  &.action-coin.is-active {
    color: var(--gold-text);
  }

  &.action-favorite:hover:not(:disabled) {
    color: var(--accent-hover);
    background: var(--accent-soft);
  }

  &.action-favorite.is-active {
    color: var(--accent);
  }

  &.is-busy:disabled {
    opacity: 0.65;
    cursor: wait;
  }
}

.action-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  transition: background-color 0.2s ease;

  :deep(svg) {
    display: block;
  }

  &.pulse {
    animation: video-action-pop 0.38s cubic-bezier(0.22, 1.2, 0.36, 1);
  }
}

.action-btn:hover:not(:disabled) .action-icon {
  background: rgba(39, 127, 58, 0.08);
}

.action-btn.action-coin:hover:not(:disabled) .action-icon {
  background: var(--gold-soft);
}

.action-btn.action-favorite:hover:not(:disabled) .action-icon {
  background: var(--accent-soft);
}

.action-text {
  display: inline-flex;
  align-items: baseline;
  justify-content: center;
  gap: 4px;
  max-width: 100%;
  white-space: nowrap;
  font-size: 13px;
  line-height: 1.25;
  font-variant-numeric: tabular-nums;
}

.action-label {
  color: inherit;
}

.action-count {
  color: inherit;
  font-weight: 500;
}

// 投币确认弹窗
.coin-mask {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 16px;
  background: rgba(0, 0, 0, 0.45);
  backdrop-filter: blur(2px);
}

.coin-dialog {
  position: relative;
  width: min(360px, 100%);
  padding: 24px 20px 18px;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 12px 40px rgba(0, 0, 0, 0.18);
  color: var(--action-text);
}

.dialog-close {
  position: absolute;
  top: 10px;
  right: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--muted, #9499a0);
  transition:
    color 0.2s ease,
    background-color 0.2s ease;

  &:hover:not(:disabled) {
    color: var(--action-text);
    background: #f1f2f3;
  }

  &:focus-visible {
    outline: 2px solid var(--brand);
    outline-offset: 2px;
  }

  &:disabled {
    opacity: 0.45;
  }
}

.dialog-head {
  text-align: center;
}

.dialog-emblem {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 56px;
  height: 56px;
  margin-bottom: 10px;
  border-radius: 50%;
  background: var(--gold-soft);
  color: var(--gold-text);
}

.dialog-title {
  margin: 0 0 6px;
  font-size: 17px;
  font-weight: 600;
  line-height: 1.4;
  color: var(--action-text);
}

.dialog-desc {
  margin: 0;
  font-size: 13px;
  line-height: 1.5;
  color: var(--muted, #9499a0);
}

.coin-options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  margin: 18px 0 12px;
}

.coin-option {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 12px 8px;
  border: 1.5px solid var(--action-border);
  border-radius: 10px;
  background: #fff;
  color: var(--action-text-soft);
  transition:
    border-color 0.2s ease,
    background-color 0.2s ease,
    color 0.2s ease;

  &:hover:not(:disabled) {
    border-color: rgba(39, 127, 58, 0.55);
    color: var(--brand);
  }

  &.selected {
    border-color: var(--brand);
    background: rgba(39, 127, 58, 0.07);
    color: var(--brand);
    box-shadow: inset 0 0 0 1px rgba(39, 127, 58, 0.18);
  }

  &:focus-visible {
    outline: 2px solid var(--brand);
    outline-offset: 2px;
  }

  &:disabled {
    opacity: 0.42;
  }
}

.coin-option-title {
  font-size: 15px;
  font-weight: 600;
  line-height: 1.3;
  color: var(--action-text);
}

.coin-option.selected .coin-option-title {
  color: var(--brand);
}

.coin-option-sub {
  font-size: 11px;
  line-height: 1.3;
  color: var(--muted, #9499a0);
}

.coin-balance {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 14px;
  padding: 8px 10px;
  border-radius: 6px;
  background: #f6f7f8;
  color: var(--action-text-soft);
  font-size: 12px;
  line-height: 1.4;
}

.coin-balance-hint {
  color: var(--danger);
  text-align: right;
}

.dialog-actions {
  display: flex;
  gap: 10px;
}

.dialog-btn {
  flex: 1;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  height: 38px;
  padding: 0 12px;
  border: 0;
  border-radius: 8px;
  font-size: 14px;
  font-weight: 500;
  line-height: 1;
  transition:
    background-color 0.2s ease,
    border-color 0.2s ease,
    opacity 0.2s ease;

  &:focus-visible {
    outline: 2px solid var(--brand);
    outline-offset: 2px;
  }

  &:disabled {
    opacity: 0.5;
  }
}

.dialog-btn.cancel {
  border: 1px solid var(--action-border);
  background: #fff;
  color: var(--action-text-soft);

  &:hover:not(:disabled) {
    border-color: #c9ccd0;
    background: #f6f7f8;
  }
}

.dialog-btn.confirm {
  background: var(--brand);
  color: #fff;

  &:hover:not(:disabled) {
    background: var(--brand-hover);
  }

  &:active:not(:disabled) {
    background: var(--brand-active);
  }
}

.btn-spinner {
  animation: video-coin-spin 0.8s linear infinite;
}

.coin-fade-enter-active,
.coin-fade-leave-active {
  transition: opacity 0.18s ease;
}

.coin-fade-enter-active .coin-dialog,
.coin-fade-leave-active .coin-dialog {
  transition: transform 0.2s ease;
}

.coin-fade-enter-from,
.coin-fade-leave-to {
  opacity: 0;
}

.coin-fade-enter-from .coin-dialog,
.coin-fade-leave-to .coin-dialog {
  transform: translateY(8px) scale(0.97);
}

@keyframes video-action-pop {
  0% {
    transform: scale(1);
  }

  35% {
    transform: scale(1.26);
  }

  65% {
    transform: scale(0.92);
  }

  100% {
    transform: scale(1);
  }
}

@keyframes video-coin-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 480px) {
  .action-bar {
    gap: 0;
    padding: 6px 0;
  }

  .action-btn {
    gap: 2px;
    padding: 6px 2px;
  }

  .action-icon {
    width: 32px;
    height: 32px;

    :deep(svg) {
      width: 24px;
      height: 24px;
    }
  }

  .action-text {
    gap: 3px;
    font-size: 12px;
  }

  .coin-dialog {
    padding: 20px 14px 16px;
  }

  .coin-options {
    gap: 8px;
  }
}
</style>
