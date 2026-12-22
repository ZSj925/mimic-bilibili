<script setup lang="ts">
import { ref, watch } from 'vue'
import type { Brief } from '../types'
const props = withDefaults(defineProps<{ user?: Brief | null; size?: number }>(), { size: 36 })
const failed = ref(false)
watch(
  () => props.user?.avatar,
  () => (failed.value = false),
)
</script>
<template>
  <span class="portrait" :style="{ width: size + 'px', height: size + 'px', fontSize: size * 0.42 + 'px' }">
    <img v-if="user?.avatar && !failed" :src="user.avatar" alt="" @error="failed = true" />
    <template v-else-if="user?.nickname">{{ Array.from(user.nickname)[0] }}</template>
    <img v-else class="mascot" src="/cucumber.png" alt="" />
  </span>
</template>
<style scoped>
.portrait {
  display: inline-grid;
  vertical-align: middle;
  place-items: center;
  overflow: hidden;
  flex: none;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand-hover);
  font-weight: 600;
}
img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.mascot {
  width: 64%;
  height: 64%;
}
</style>
