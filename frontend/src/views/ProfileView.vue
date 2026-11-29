<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api, ApiError } from '../api/client'
import { reloadMe, session } from '../stores/session'

const avatars = ['avatar-01', 'avatar-02', 'avatar-03', 'avatar-04', 'avatar-05', 'avatar-06', 'avatar-07', 'avatar-08']
const nickname = ref(session.me?.nickname ?? '')
const avatarId = ref(session.me?.avatarId ?? 'avatar-01')
const error = ref('')
const notice = ref('')
const busy = ref(false)

onMounted(() => {
  nickname.value = session.me?.nickname ?? ''
  avatarId.value = session.me?.avatarId ?? 'avatar-01'
})

async function save() {
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    await api.patch('/me', { nickname: nickname.value.trim(), avatarId: avatarId.value })
    await reloadMe()
    notice.value = '资料已更新'
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '保存失败'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="f-panel">
    <h2>个人资料</h2>
    <p class="f-muted">账号：{{ session.me?.username }}（用户名不可修改，昵称和头像会显示在牌桌上）</p>
    <div class="f-row" style="margin-top: 18px">
      <label class="f-field">
        <span>昵称</span>
        <input v-model="nickname" maxlength="16" />
      </label>
      <label class="f-field" style="max-width: 200px">
        <span>头像</span>
        <select v-model="avatarId">
          <option v-for="avatar in avatars" :key="avatar" :value="avatar">{{ avatar }}</option>
        </select>
      </label>
      <button class="f-primary" type="button" :disabled="busy" @click="save">保存</button>
    </div>
    <p v-if="error" class="f-error">{{ error }}</p>
    <p v-if="notice" class="f-notice">{{ notice }}</p>
  </div>

  <div class="f-panel">
    <h2>战绩</h2>
    <div class="f-stats">
      <article v-for="stats in session.me?.statsByMode ?? []" :key="stats.mode" class="f-stat">
        <h4>{{ stats.mode === 'HUMAN_VS_HUMAN' ? '真人场' : '人机场' }}</h4>
        <dl>
          <div><dt>场次</dt><dd>{{ stats.played }}</dd></div>
          <div><dt>胜</dt><dd>{{ stats.wins }}</dd></div>
          <div><dt>负</dt><dd>{{ stats.losses }}</dd></div>
          <div><dt>积分</dt><dd>{{ stats.points }}</dd></div>
        </dl>
      </article>
    </div>
    <p class="f-muted" style="margin-top: 12px">积分规则：完成一场胜利 +3，失败 +0；中止或未开始的对局不计分。</p>
  </div>
</template>
