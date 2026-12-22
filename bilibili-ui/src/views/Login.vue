<script setup lang="ts">
import { useRouter, useRoute } from 'vue-router'
import AuthForm from '../components/AuthForm.vue'
const router = useRouter()
const route = useRoute()
function done() {
  const next = route.query.next
  router.replace(next === 'upload' || next === 'history' || next === 'favorites' ? { name: next } : '/')
}
</script>
<template>
  <main>
    <div class="auth-box">
      <div class="art"></div>
      <div class="form-wrap"><AuthForm @success="done" /></div>
    </div>
  </main>
</template>
<style scoped>
main {
  display: grid;
  place-items: center;
  min-height: calc(100dvh - var(--header));
  padding: 26px 0;
  background: var(--brand-tint);
}
.auth-box {
  width: min(92%, 760px);
  box-shadow: 0 14px 55px rgba(39, 127, 58, 0.11);
}
</style>
