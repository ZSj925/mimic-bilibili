<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { Eye, EyeOff, LockKeyhole, Smile, UserRound } from 'lucide-vue-next'
import { useAuth } from '../auth'

type Mode = 'login' | 'register'
type FieldName = 'username' | 'password' | 'confirmPassword' | 'nickname' | 'gender'

const emit = defineEmits<{
  (e: 'success'): void
}>()

const auth = useAuth()

const mode = ref<Mode>('login')
const loading = ref(false)
const showPassword = ref(false)
const showConfirmPassword = ref(false)

const form = reactive({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
  gender: 0,
})

const errors = reactive<Record<FieldName, string>>({
  username: '',
  password: '',
  confirmPassword: '',
  nickname: '',
  gender: '',
})

const USERNAME_PATTERN = /^[A-Za-z0-9_]{4,32}$/
const genderOptions = [
  { value: 0, label: '保密' },
  { value: 1, label: '男' },
  { value: 2, label: '女' },
] as const

const submitLabel = computed(() => {
  if (loading.value) return mode.value === 'login' ? '登录中...' : '注册中...'
  return mode.value === 'login' ? '登录' : '注册并登录'
})

function clearError(field: FieldName): void {
  errors[field] = ''
}

function clearErrors(): void {
  errors.username = ''
  errors.password = ''
  errors.confirmPassword = ''
  errors.nickname = ''
  errors.gender = ''
}

function validateField(field: FieldName): boolean {
  switch (field) {
    case 'username': {
      const value = form.username.trim()
      if (!value) errors.username = '请输入用户名'
      else if (!USERNAME_PATTERN.test(value)) errors.username = '用户名需为 4-32 位字母、数字或下划线'
      else errors.username = ''
      break
    }
    case 'password': {
      if (!form.password) errors.password = '请输入密码'
      else if (form.password.length < 6 || form.password.length > 32) errors.password = '密码长度需为 6-32 位'
      else errors.password = ''
      break
    }
    case 'confirmPassword': {
      if (mode.value !== 'register') {
        errors.confirmPassword = ''
      } else if (!form.confirmPassword) {
        errors.confirmPassword = '请再次输入密码'
      } else if (form.confirmPassword !== form.password) {
        errors.confirmPassword = '两次输入的密码不一致'
      } else {
        errors.confirmPassword = ''
      }
      break
    }
    case 'nickname': {
      if (mode.value !== 'register') {
        errors.nickname = ''
      } else {
        const value = form.nickname.trim()
        if (!value) errors.nickname = '请输入昵称'
        else if (value.length > 32) errors.nickname = '昵称长度不能超过 32 位'
        else errors.nickname = ''
      }
      break
    }
    case 'gender': {
      if (mode.value !== 'register') {
        errors.gender = ''
      } else if (![0, 1, 2].includes(form.gender)) {
        errors.gender = '请选择性别'
      } else {
        errors.gender = ''
      }
      break
    }
  }
  return !errors[field]
}

function handleUsernameBlur(): void {
  form.username = form.username.trim()
  validateField('username')
}

function handleNicknameBlur(): void {
  form.nickname = form.nickname.trim()
  validateField('nickname')
}

function handlePasswordInput(): void {
  errors.password = ''
  if (mode.value === 'register' && form.confirmPassword) validateField('confirmPassword')
}

function switchMode(next: Mode): void {
  if (loading.value || mode.value === next) return
  mode.value = next
  form.password = ''
  form.confirmPassword = ''
  showPassword.value = false
  showConfirmPassword.value = false
  clearErrors()
}

async function handleSubmit(): Promise<void> {
  if (loading.value) return

  form.username = form.username.trim()
  if (mode.value === 'register') form.nickname = form.nickname.trim()

  const fields: FieldName[] =
    mode.value === 'login'
      ? ['username', 'password']
      : ['username', 'password', 'confirmPassword', 'nickname', 'gender']

  const valid = fields.map((field) => validateField(field)).every(Boolean)
  if (!valid) return

  loading.value = true
  try {
    if (mode.value === 'login') {
      await auth.login(form.username, form.password)
    } else {
      await auth.register({
        username: form.username,
        password: form.password,
        confirmPassword: form.confirmPassword,
        nickname: form.nickname,
        gender: form.gender,
      })
    }
  } catch {
    // 失败提示由 ../api 全局拦截器统一处理，这里不重复提示。
    return
  } finally {
    loading.value = false
  }

  emit('success')
}
</script>

<template>
  <div class="auth-form" :class="{ 'is-register': mode === 'register' }">
    <div class="auth-tabs" role="tablist" aria-label="登录与注册">
      <button
        class="auth-tab"
        :class="{ 'is-active': mode === 'login' }"
        type="button"
        role="tab"
        :aria-selected="mode === 'login'"
        aria-controls="auth-panel"
        :disabled="loading"
        @click="switchMode('login')"
      >
        密码登录
      </button>
      <span class="tab-divider" aria-hidden="true"></span>
      <button
        class="auth-tab"
        :class="{ 'is-active': mode === 'register' }"
        type="button"
        role="tab"
        :aria-selected="mode === 'register'"
        aria-controls="auth-panel"
        :disabled="loading"
        @click="switchMode('register')"
      >
        注册账号
      </button>
    </div>

    <form id="auth-panel" class="auth-body" role="tabpanel" novalidate @submit.prevent="handleSubmit">
      <div class="auth-field">
        <label class="field-label" for="auth-username">用户名</label>
        <div class="input-shell" :class="{ 'has-error': !!errors.username }">
          <UserRound class="input-icon" :size="16" :stroke-width="1.8" aria-hidden="true" />
          <input
            id="auth-username"
            v-model="form.username"
            class="auth-input"
            type="text"
            name="username"
            autocomplete="username"
            autocapitalize="off"
            spellcheck="false"
            maxlength="32"
            placeholder="4-32 位字母、数字或下划线"
            aria-required="true"
            :aria-invalid="!!errors.username"
            :aria-describedby="errors.username ? 'auth-username-error' : undefined"
            :disabled="loading"
            @input="clearError('username')"
            @blur="handleUsernameBlur"
          />
        </div>
        <p v-if="errors.username" id="auth-username-error" class="field-error" role="alert">
          {{ errors.username }}
        </p>
      </div>

      <div class="auth-field">
        <label class="field-label" for="auth-password">密码</label>
        <div class="input-shell has-suffix" :class="{ 'has-error': !!errors.password }">
          <LockKeyhole class="input-icon" :size="16" :stroke-width="1.8" aria-hidden="true" />
          <input
            id="auth-password"
            v-model="form.password"
            class="auth-input"
            :type="showPassword ? 'text' : 'password'"
            name="password"
            :autocomplete="mode === 'login' ? 'current-password' : 'new-password'"
            maxlength="32"
            placeholder="请输入 6-32 位密码"
            aria-required="true"
            :aria-invalid="!!errors.password"
            :aria-describedby="errors.password ? 'auth-password-error' : undefined"
            :disabled="loading"
            @input="handlePasswordInput"
            @blur="validateField('password')"
          />
          <button
            class="eye-btn"
            type="button"
            :aria-label="showPassword ? '隐藏密码' : '显示密码'"
            :aria-pressed="showPassword"
            :disabled="loading"
            @click="showPassword = !showPassword"
          >
            <EyeOff v-if="showPassword" :size="17" :stroke-width="1.8" aria-hidden="true" />
            <Eye v-else :size="17" :stroke-width="1.8" aria-hidden="true" />
          </button>
        </div>
        <p v-if="errors.password" id="auth-password-error" class="field-error" role="alert">
          {{ errors.password }}
        </p>
      </div>

      <template v-if="mode === 'register'">
        <div class="auth-field">
          <label class="field-label" for="auth-confirm-password">确认密码</label>
          <div class="input-shell has-suffix" :class="{ 'has-error': !!errors.confirmPassword }">
            <LockKeyhole class="input-icon" :size="16" :stroke-width="1.8" aria-hidden="true" />
            <input
              id="auth-confirm-password"
              v-model="form.confirmPassword"
              class="auth-input"
              :type="showConfirmPassword ? 'text' : 'password'"
              name="confirmPassword"
              autocomplete="new-password"
              maxlength="32"
              placeholder="请再次输入密码"
              aria-required="true"
              :aria-invalid="!!errors.confirmPassword"
              :aria-describedby="errors.confirmPassword ? 'auth-confirm-password-error' : undefined"
              :disabled="loading"
              @input="clearError('confirmPassword')"
              @blur="validateField('confirmPassword')"
            />
            <button
              class="eye-btn"
              type="button"
              :aria-label="showConfirmPassword ? '隐藏确认密码' : '显示确认密码'"
              :aria-pressed="showConfirmPassword"
              :disabled="loading"
              @click="showConfirmPassword = !showConfirmPassword"
            >
              <EyeOff v-if="showConfirmPassword" :size="17" :stroke-width="1.8" aria-hidden="true" />
              <Eye v-else :size="17" :stroke-width="1.8" aria-hidden="true" />
            </button>
          </div>
          <p v-if="errors.confirmPassword" id="auth-confirm-password-error" class="field-error" role="alert">
            {{ errors.confirmPassword }}
          </p>
        </div>

        <div class="auth-field">
          <label class="field-label" for="auth-nickname">昵称</label>
          <div class="input-shell" :class="{ 'has-error': !!errors.nickname }">
            <Smile class="input-icon" :size="16" :stroke-width="1.8" aria-hidden="true" />
            <input
              id="auth-nickname"
              v-model="form.nickname"
              class="auth-input"
              type="text"
              name="nickname"
              autocomplete="nickname"
              maxlength="32"
              placeholder="请输入昵称（最多 32 位）"
              aria-required="true"
              :aria-invalid="!!errors.nickname"
              :aria-describedby="errors.nickname ? 'auth-nickname-error' : undefined"
              :disabled="loading"
              @input="clearError('nickname')"
              @blur="handleNicknameBlur"
            />
          </div>
          <p v-if="errors.nickname" id="auth-nickname-error" class="field-error" role="alert">
            {{ errors.nickname }}
          </p>
        </div>

        <div class="auth-field">
          <span id="auth-gender-label" class="field-label">性别</span>
          <div
            class="gender-options"
            :class="{ 'is-disabled': loading }"
            role="radiogroup"
            aria-labelledby="auth-gender-label"
            :aria-invalid="!!errors.gender"
            :aria-describedby="errors.gender ? 'auth-gender-error' : undefined"
          >
            <label
              v-for="option in genderOptions"
              :key="option.value"
              class="gender-option"
              :class="{ 'is-active': form.gender === option.value }"
            >
              <input
                v-model.number="form.gender"
                class="gender-input"
                type="radio"
                name="gender"
                :value="option.value"
                :disabled="loading"
                @change="clearError('gender')"
              />
              <span class="gender-text">{{ option.label }}</span>
            </label>
          </div>
          <p v-if="errors.gender" id="auth-gender-error" class="field-error" role="alert">
            {{ errors.gender }}
          </p>
        </div>
      </template>

      <button class="submit-btn" type="submit" :disabled="loading" :aria-busy="loading">
        <span v-if="loading" class="spinner" aria-hidden="true"></span>
        <span>{{ submitLabel }}</span>
      </button>
    </form>
  </div>
</template>

<style scoped lang="scss">
.auth-form {
  --auth-text: #18191c;
  --auth-text-secondary: #61666d;
  --auth-border: #e3e5e7;
  --auth-border-hover: #c9ccd0;
  --auth-blue: var(--blue, #00aeec);
  --auth-pink: var(--pink, #fb7299);
  --auth-muted: var(--muted, #9499a0);

  box-sizing: border-box;
  width: 350px;
  max-width: 100%;
  min-width: 0;
  margin: 0 auto;
  padding: 8px 4px 4px;
  background: #fff;
  color: var(--auth-text);
  font-size: 14px;
  line-height: 1.5;
  -webkit-font-smoothing: antialiased;

  *,
  *::before,
  *::after {
    box-sizing: border-box;
  }
}

.auth-tabs {
  display: flex;
  align-items: center;
  gap: 14px;
  height: 44px;
  border-bottom: 1px solid #f1f2f3;
}

.auth-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  height: 100%;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--auth-text-secondary);
  font: inherit;
  font-size: 16px;
  font-weight: 500;
  line-height: 1;
  white-space: nowrap;
  cursor: pointer;
  transition: color 0.2s ease;

  &::after {
    content: '';
    position: absolute;
    bottom: -1px;
    left: 50%;
    width: 24px;
    height: 3px;
    border-radius: 3px 3px 0 0;
    background: linear-gradient(90deg, var(--auth-blue), var(--auth-pink));
    transform: translateX(-50%) scaleX(0);
    transform-origin: center;
    transition: transform 0.2s ease;
  }

  &:hover:not(:disabled):not(.is-active) {
    color: var(--auth-text);
  }

  &.is-active {
    color: var(--auth-blue);
    font-weight: 600;

    &::after {
      transform: translateX(-50%) scaleX(1);
    }
  }

  &:focus-visible {
    outline: 2px solid var(--auth-blue);
    outline-offset: 2px;
    border-radius: 4px;
  }

  &:disabled {
    cursor: not-allowed;
    opacity: 0.72;
  }
}

.auth-form.is-register .auth-tab.is-active {
  color: var(--auth-pink);
}

.tab-divider {
  flex: none;
  width: 1px;
  height: 14px;
  background: var(--auth-border);
}

.auth-body {
  padding-top: 16px;
}

.auth-field + .auth-field {
  margin-top: 12px;
}

.field-label {
  display: block;
  margin-bottom: 6px;
  color: var(--auth-text-secondary);
  font-size: 12px;
  font-weight: 500;
  line-height: 1.4;
}

.input-shell {
  position: relative;
  display: flex;
  align-items: center;
  height: 40px;
  overflow: hidden;
  border: 1px solid var(--auth-border);
  border-radius: 10px;
  background: #fff;
  transition:
    border-color 0.2s ease,
    box-shadow 0.2s ease;

  &:hover {
    border-color: var(--auth-border-hover);
  }

  &:focus-within {
    border-color: var(--auth-blue);
    box-shadow: 0 0 0 3px rgba(0, 174, 236, 0.1);
  }

  &.has-error {
    border-color: var(--auth-pink);

    &:focus-within {
      box-shadow: 0 0 0 3px rgba(251, 114, 153, 0.14);
    }

    .input-icon {
      color: var(--auth-pink);
    }
  }
}

.input-icon {
  flex: none;
  margin-left: 12px;
  color: var(--auth-muted);
  transition: color 0.2s ease;
}

.input-shell:focus-within .input-icon {
  color: var(--auth-blue);
}

.auth-input {
  flex: 1;
  min-width: 0;
  height: 100%;
  padding: 0 12px 0 9px;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--auth-text);
  font: inherit;
  font-size: 14px;
  line-height: 1.4;
  caret-color: var(--auth-blue);

  &::placeholder {
    color: var(--auth-muted);
    opacity: 0.78;
  }

  &:disabled {
    cursor: not-allowed;
    opacity: 0.7;
  }
}

.has-suffix .auth-input {
  padding-right: 0;
}

.eye-btn {
  flex: none;
  display: grid;
  place-items: center;
  width: 36px;
  height: 100%;
  padding: 0;
  border: 0;
  border-radius: 0 9px 9px 0;
  background: transparent;
  color: var(--auth-muted);
  cursor: pointer;
  transition:
    color 0.2s ease,
    background-color 0.2s ease;

  &:hover:not(:disabled) {
    color: var(--auth-blue);
    background: rgba(0, 174, 236, 0.06);
  }

  &:focus-visible {
    outline: none;
    box-shadow: inset 0 0 0 2px rgba(0, 174, 236, 0.65);
  }

  &:disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }
}

.field-error {
  margin: 5px 2px 0;
  color: var(--auth-pink);
  font-size: 12px;
  font-weight: 500;
  line-height: 1.35;
}

.gender-options {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;

  &.is-disabled {
    opacity: 0.65;
    pointer-events: none;
  }
}

.gender-option {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 36px;
  border: 1px solid var(--auth-border);
  border-radius: 9px;
  background: #fff;
  color: var(--auth-text-secondary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  user-select: none;
  transition:
    border-color 0.2s ease,
    color 0.2s ease,
    background-color 0.2s ease;

  &:hover {
    border-color: var(--auth-border-hover);
    color: var(--auth-text);
  }

  &.is-active {
    border-color: var(--auth-blue);
    background: rgba(0, 174, 236, 0.07);
    color: var(--auth-blue);
    font-weight: 600;
  }
}

.gender-input {
  position: absolute;
  width: 1px;
  height: 1px;
  margin: 0;
  opacity: 0;
  pointer-events: none;
}

.gender-text {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  border-radius: 8px;
  transition: box-shadow 0.2s ease;
}

.gender-input:focus-visible + .gender-text {
  box-shadow: inset 0 0 0 2px var(--auth-blue);
}

.submit-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  width: 100%;
  height: 42px;
  margin-top: 18px;
  padding: 0 16px;
  border: 0;
  border-radius: 10px;
  background: linear-gradient(120deg, #00a1d6 0%, var(--auth-blue) 55%, #36c3ef 100%);
  color: #fff;
  font: inherit;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 1px;
  cursor: pointer;
  box-shadow: 0 6px 14px rgba(0, 174, 236, 0.18);
  transition:
    transform 0.2s ease,
    box-shadow 0.2s ease,
    filter 0.2s ease;

  &:hover:not(:disabled) {
    filter: brightness(1.03);
    transform: translateY(-1px);
    box-shadow: 0 9px 18px rgba(0, 174, 236, 0.24);
  }

  &:active:not(:disabled) {
    transform: translateY(0);
    filter: brightness(0.98);
  }

  &:focus-visible {
    outline: 2px solid var(--auth-blue);
    outline-offset: 2px;
  }

  &:disabled {
    cursor: not-allowed;
    opacity: 0.65;
    box-shadow: none;
    transform: none;
    filter: none;
  }
}

.auth-form.is-register .submit-btn {
  background: linear-gradient(120deg, #00a1d6 0%, var(--auth-blue) 42%, var(--auth-pink) 100%);
  box-shadow: 0 6px 14px rgba(251, 114, 153, 0.18);

  &:hover:not(:disabled) {
    box-shadow: 0 9px 18px rgba(251, 114, 153, 0.24);
  }
}

.spinner {
  width: 15px;
  height: 15px;
  border: 2px solid rgba(255, 255, 255, 0.45);
  border-top-color: #fff;
  border-radius: 50%;
  animation: auth-spin 0.7s linear infinite;
}

@keyframes auth-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 360px) {
  .auth-form {
    padding: 6px 0 2px;
  }

  .auth-body {
    padding-top: 14px;
  }

  .auth-tab {
    font-size: 15px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .auth-form *,
  .auth-form *::before,
  .auth-form *::after {
    transition-duration: 0.01ms !important;
    animation-duration: 0.01ms !important;
    animation-iteration-count: 1 !important;
  }
}
</style>
