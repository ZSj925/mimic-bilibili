import { ref } from 'vue'
import { defineStore } from 'pinia'
import { api, tokenKey } from './api'
import type { Me, Registration } from './types'

export const useAuth = defineStore('auth', () => {
  const user = ref<Me | null>(null)
  const dialog = ref(false)
  function clear() {
    sessionStorage.removeItem(tokenKey)
    user.value = null
  }
  function requireLogin() {
    if (!user.value) dialog.value = true
    return !!user.value
  }
  window.addEventListener('bili:expired', () => {
    clear()
    dialog.value = true
  })
  async function restore() {
    if (await api.isLogin()) user.value = await api.me()
    else clear()
  }
  async function open(token: string) {
    sessionStorage.setItem(tokenKey, token)
    user.value = await api.me()
    dialog.value = false
  }
  async function login(username: string, password: string) {
    await open(await api.login(username, password))
  }
  async function register(data: Registration) {
    await open((await api.register(data)).token)
  }
  async function logout() {
    await api.logout()
    clear()
  }
  return { user, dialog, requireLogin, restore, login, register, logout }
})
