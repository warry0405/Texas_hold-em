<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError } from '../api/client'
import { reloadMe, session } from '../stores/session'
import type { DeckSummary, RoomListItem } from '../formal/types'

const router = useRouter()
const rooms = ref<RoomListItem[]>([])
const total = ref(0)
const decks = ref<DeckSummary[]>([])
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const notice = ref('')
const joinCode = ref('')
const createForm = reactive({
  name: '我的牌桌',
  mode: 'HUMAN_VS_HUMAN',
  visibility: 'PUBLIC',
  deckTemplateId: '',
})

const phaseLabels: Record<string, string> = {
  WAITING_PLAYERS: '等待对手',
  WAITING_READY: '等待准备',
  MATCH_RESULT: '等待再来一场',
}

async function refresh() {
  loading.value = true
  error.value = ''
  try {
    const [page, deckPage] = await Promise.all([
      api.get<{ items: RoomListItem[]; total: number }>('/rooms?page=1&pageSize=20'),
      api.get<{ items: DeckSummary[]; total: number }>('/deck-templates?page=1&pageSize=50'),
      reloadMe(),
    ])
    rooms.value = page.items
    total.value = page.total
    decks.value = deckPage.items
    if (!createForm.deckTemplateId && decks.value.length) {
      createForm.deckTemplateId = decks.value[0].deckTemplateId
    }
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加载大厅失败'
  } finally {
    loading.value = false
  }
}

onMounted(refresh)

async function createRoom() {
  busy.value = true
  error.value = ''
  try {
    const joined = await api.post<{ roomId: string }>('/rooms', {
      name: createForm.name.trim() || '我的牌桌',
      mode: createForm.mode,
      visibility: createForm.visibility,
      deckTemplateId: createForm.deckTemplateId,
      tableCapacity: 2,
    })
    router.push(`/rooms/${joined.roomId}`)
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '创建房间失败'
  } finally {
    busy.value = false
  }
}

async function joinByCode() {
  const code = joinCode.value.trim()
  if (!/^[0-9]{6}$/.test(code)) {
    error.value = '房间号应为 6 位数字'
    return
  }
  busy.value = true
  error.value = ''
  try {
    const joined = await api.post<{ roomId: string }>('/rooms/join', { roomCode: code })
    router.push(`/rooms/${joined.roomId}`)
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '加入房间失败'
  } finally {
    busy.value = false
  }
}

async function quickMatch() {
  busy.value = true
  error.value = ''
  try {
    const joined = await api.post<{ roomId: string }>('/matchmaking', { tableCapacity: 2 })
    router.push(`/rooms/${joined.roomId}`)
  } catch (failure) {
    error.value = failure instanceof ApiError ? failure.message : '快速匹配失败'
  } finally {
    busy.value = false
  }
}

async function joinRoom(room: RoomListItem) {
  joinCode.value = room.roomCode
  await joinByCode()
}

function modeLabel(mode: string) {
  return mode === 'HUMAN_VS_BOT' ? '人机' : '真人'
}
</script>

<template>
  <div class="f-panel">
    <div class="f-table-meta">
      <div>
        <h2>大厅</h2>
        <p class="f-muted">
          当前账号：{{ session.me?.nickname }} ·
          真人场积分 {{ session.me?.statsByMode[0]?.points ?? 0 }} · 人机场积分
          {{ session.me?.statsByMode[1]?.points ?? 0 }}
        </p>
      </div>
      <div class="f-row">
        <router-link v-if="session.me?.currentRoomId" class="f-gold" :to="`/rooms/${session.me.currentRoomId}`">
          返回当前房间
        </router-link>
        <button class="f-primary" type="button" :disabled="busy" @click="quickMatch">快速匹配</button>
        <button class="f-ghost" type="button" style="color: var(--f-green); border-color: var(--f-line)" @click="refresh">
          刷新
        </button>
      </div>
    </div>
    <p v-if="notice" class="f-notice">{{ notice }}</p>
    <p v-if="error" class="f-error">{{ error }}</p>
    <p v-if="loading" class="f-muted">正在加载…</p>

    <div class="f-row" style="margin-top: 18px">
      <div class="f-field" style="max-width: 240px">
        <span>房间号加入</span>
        <input v-model="joinCode" maxlength="6" placeholder="6 位数字" @keyup.enter="joinByCode" />
      </div>
      <button class="f-gold" type="button" :disabled="busy" @click="joinByCode">加入房间</button>
    </div>
  </div>

  <div class="f-panel">
    <h2>公开房间</h2>
    <table v-if="rooms.length" class="f-table-list">
      <thead>
        <tr><th>房间</th><th>房间号</th><th>模式</th><th>人数</th><th>状态</th><th /></tr>
      </thead>
      <tbody>
        <tr v-for="room in rooms" :key="room.roomId">
          <td>{{ room.name }}</td>
          <td class="f-room-code">{{ room.roomCode }}</td>
          <td>{{ modeLabel(room.mode) }}</td>
          <td>{{ room.seatsTaken }} / {{ room.tableCapacity }}</td>
          <td>{{ phaseLabels[room.phase] ?? room.phase }}</td>
          <td><button class="f-gold" type="button" :disabled="busy" @click="joinRoom(room)">加入</button></td>
        </tr>
      </tbody>
    </table>
    <p v-else class="f-muted">暂时没有公开等待中的房间，可以自己开一桌，或直接点“快速匹配”。</p>
  </div>

  <div class="f-panel">
    <h2>开一桌</h2>
    <div class="f-row">
      <label class="f-field">
        <span>房间名</span>
        <input v-model="createForm.name" maxlength="30" />
      </label>
      <label class="f-field" style="max-width: 180px">
        <span>模式</span>
        <select v-model="createForm.mode">
          <option value="HUMAN_VS_HUMAN">真人对战</option>
          <option value="HUMAN_VS_BOT">人机练习</option>
        </select>
      </label>
      <label class="f-field" style="max-width: 180px">
        <span>可见性</span>
        <select v-model="createForm.visibility">
          <option value="PUBLIC">公开</option>
          <option value="PRIVATE">私密</option>
        </select>
      </label>
      <label class="f-field">
        <span>牌组模板</span>
        <select v-model="createForm.deckTemplateId">
          <option v-for="deck in decks" :key="deck.deckTemplateId" :value="deck.deckTemplateId">
            {{ deck.name }}{{ deck.isSystem ? '（系统）' : '' }}
          </option>
        </select>
      </label>
      <button class="f-primary" type="button" :disabled="busy || !createForm.deckTemplateId" @click="createRoom">
        创建房间
      </button>
    </div>
    <p class="f-muted" style="margin-top: 12px">
      人机练习会自动补一位“基础电脑”并准备；真人房把 6 位房间号发给朋友即可。
    </p>
  </div>
</template>
