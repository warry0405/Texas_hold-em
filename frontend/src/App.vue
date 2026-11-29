<script setup lang="ts">
import { useRouter } from 'vue-router'
import { logout, session } from './stores/session'

const router = useRouter()

async function onLogout() {
  await logout()
  router.push('/login')
}
</script>

<template>
  <div class="f-shell">
    <header v-if="session.me" class="f-header">
      <router-link class="f-brand" to="/lobby"><strong>RIVER</strong><small>河岸牌局</small></router-link>
      <nav class="f-nav">
        <router-link to="/lobby">大厅</router-link>
        <router-link to="/decks">牌组</router-link>
        <router-link to="/history">历史</router-link>
        <router-link to="/rules">规则</router-link>
      </nav>
      <div class="f-user">
        <router-link class="f-user-chip" to="/me">
          <span class="f-avatar" :class="'f-' + (session.me.avatarId || 'avatar-01')">{{
            session.me.nickname.slice(0, 1)
          }}</span>
          <span>{{ session.me.nickname }}</span>
        </router-link>
        <button class="f-ghost" type="button" @click="onLogout">退出</button>
      </div>
    </header>
    <main class="f-main">
      <router-view />
    </main>
  </div>
</template>
