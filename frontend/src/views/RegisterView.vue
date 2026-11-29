<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError } from '../api/client'
import { register, session } from '../stores/session'

const avatars = ['avatar-01', 'avatar-02', 'avatar-03', 'avatar-04', 'avatar-05', 'avatar-06', 'avatar-07', 'avatar-08']
const username = ref('')
const nickname = ref('')
const password = ref('')
const confirm = ref('')
const avatarId = ref('avatar-01')
const error = ref('')
const router = useRouter()

async function submit() {
  error.value = ''
  if (password.value !== confirm.value) {
    error.value = '两次输入的密码不一致'
    return
  }
  try {
    await register({
      username: username.value.trim(),
      password: password.value,
      nickname: nickname.value.trim(),
      avatarId: avatarId.value,
    })
    router.push('/lobby')
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '注册失败，请稍后重试'
  }
}
</script>

<template>
  <div class="f-auth">
    <section class="f-auth-card">
      <h1>注册</h1>
      <p class="f-subtitle">创建账号后即可在大厅开房或快速匹配</p>
      <form @submit.prevent="submit">
        <label class="f-field">
          <span>用户名</span>
          <input v-model="username" autocomplete="username" placeholder="4—24 位字母、数字或下划线" />
        </label>
        <label class="f-field">
          <span>昵称</span>
          <input v-model="nickname" maxlength="16" placeholder="1—16 个字符，牌桌上显示" />
        </label>
        <label class="f-field">
          <span>头像</span>
          <select v-model="avatarId">
            <option v-for="avatar in avatars" :key="avatar" :value="avatar">{{ avatar }}</option>
          </select>
        </label>
        <label class="f-field">
          <span>密码</span>
          <input v-model="password" type="password" autocomplete="new-password" placeholder="8—64 个字符" />
        </label>
        <label class="f-field">
          <span>确认密码</span>
          <input v-model="confirm" type="password" autocomplete="new-password" />
        </label>
        <p v-if="error" class="f-error">{{ error }}</p>
        <button class="f-primary" type="submit" :disabled="session.busy">注册并登录</button>
      </form>
      <div class="f-auth-links">
        <span>已有账号？</span>
        <router-link to="/login">返回登录</router-link>
      </div>
    </section>
  </div>
</template>
