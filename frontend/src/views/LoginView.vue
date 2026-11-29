<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import { login, session } from '../stores/session'

const username = ref('')
const password = ref('')
const error = ref('')
const router = useRouter()
const route = useRoute()

async function submit() {
  error.value = ''
  try {
    await login(username.value.trim(), password.value)
    router.push((route.query.redirect as string) || '/lobby')
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '登录失败，请稍后重试'
  }
}
</script>

<template>
  <div class="f-auth">
    <section class="f-auth-card">
      <h1>RIVER</h1>
      <p class="f-subtitle">河岸牌局 · 登录后入座</p>
      <form @submit.prevent="submit">
        <label class="f-field">
          <span>用户名</span>
          <input v-model="username" autocomplete="username" placeholder="4—24 位字母、数字或下划线" />
        </label>
        <label class="f-field">
          <span>密码</span>
          <input v-model="password" type="password" autocomplete="current-password" placeholder="至少 8 位" />
        </label>
        <p v-if="error" class="f-error">{{ error }}</p>
        <button class="f-primary" type="submit" :disabled="session.busy">登录</button>
      </form>
      <div class="f-auth-links">
        <span>还没有账号？</span>
        <router-link to="/register">注册一个</router-link>
      </div>
    </section>
  </div>
</template>
