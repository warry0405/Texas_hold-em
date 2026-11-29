<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import CardFace from '../components/CardFace.vue'
import HandResultPanel from '../components/HandResultPanel.vue'
import { shortcutTarget, type HandReview } from '../game/presentation'
import { api, ApiError } from '../api/client'
import type { MatchResult as ContractMatchResult, LegalActions as ContractLegalActions } from '../contracts/generated/contracts'
import type { Seat, Snapshot } from '../formal/types'

const route = useRoute()
const router = useRouter()
const roomId = String(route.params.roomId)
const room = ref<Snapshot | null>(null)
const connection = ref('CONNECTING')
const error = ref('')
const notice = ref('')
const amount = ref(20)
const now = ref(Date.now())
const showLog = ref(false)
let socket: WebSocket | null = null
let reconnectTimer: number | undefined
let clockTimer: number | undefined
let attempts = 0

const phaseLabels: Record<string, string> = {
  WAITING_PLAYERS: '等待对手入座',
  WAITING_READY: '等待准备',
  IN_HAND: '牌局进行中',
  HAND_RESULT: '本手结算',
  MATCH_RESULT: '本场结束',
  WAITING_RECONNECT: '等待玩家重连',
  PERSISTENCE_PENDING: '保存中',
}
const streetLabels: Record<string, string> = {
  PREFLOP: '翻牌前',
  FLOP: '翻牌',
  TURN: '转牌',
  RIVER: '河牌',
  SHOWDOWN: '摊牌',
}
const actionLabels: Record<string, string> = {
  FOLD: '弃牌',
  CHECK: '过牌',
  CALL: '跟注',
  BET: '下注',
  RAISE: '加注',
  ALL_IN: '全下',
}

const self = computed<Seat | null>(
  () => room.value?.seats.find((seat) => seat && seat.seat === room.value?.selfSeat) ?? null,
)
const orderedSeats = computed<Seat[]>(() => {
  const seats = (room.value?.seats.filter(Boolean) as Seat[]) ?? []
  return [...seats].sort((a, b) => (a.seat === room.value?.selfSeat ? 1 : 0) - (b.seat === room.value?.selfSeat ? 1 : 0))
})
const participants = computed(() =>
  ((room.value?.seats.filter(Boolean) as Seat[]) ?? []).map((seat) => ({
    seat: seat.seat,
    nickname: seat.nickname,
  })),
)
const review = computed<HandReview | null>(() => {
  if (!room.value?.result || !room.value.matchId) return null
  return {
    roomId: room.value.roomId,
    matchId: room.value.matchId,
    selfSeat: room.value.selfSeat,
    participants: participants.value,
    result: room.value.result as unknown as HandReview['result'],
  }
})
const matchResult = computed<ContractMatchResult | null>(
  () => (room.value?.matchResult ?? null) as unknown as ContractMatchResult | null,
)
const deadline = computed(() => {
  const target =
    room.value?.phase === 'HAND_RESULT'
      ? room.value?.nextHandAt
      : (room.value?.actionDeadlineAt ?? room.value?.reconnectDeadlineAt)
  return target ? Math.max(0, Math.ceil((Date.parse(target) - now.value) / 1000)) : null
})
const myTurn = computed(
  () =>
    !!room.value &&
    room.value.phase === 'IN_HAND' &&
    room.value.actorSeat === room.value.selfSeat &&
    connection.value === 'LIVE',
)
const raiseType = computed(() => room.value?.legalActions.types.find((type) => type === 'BET' || type === 'RAISE') ?? null)
const minRaise = computed(() =>
  raiseType.value === 'BET' ? room.value?.legalActions.minBetTo : room.value?.legalActions.minRaiseTo,
)
const maxRaise = computed(() => room.value?.legalActions.maxRaiseTo ?? 0)
const meInHand = computed(() => !!room.value && room.value.phase === 'IN_HAND')
const canReady = computed(() => ['WAITING_PLAYERS', 'WAITING_READY', 'MATCH_RESULT'].includes(room.value?.phase ?? ''))
const boardCards = computed(() => {
  const board = room.value?.board ?? []
  return [...board, ...Array.from({ length: Math.max(0, 5 - board.length) }, () => null)]
})

watch(
  () => room.value?.turnId,
  () => {
    amount.value = minRaise.value ?? 20
  },
)
watch(minRaise, (value) => {
  if (value && amount.value < value) amount.value = value
})

function uuid() {
  if (crypto.randomUUID) return crypto.randomUUID()
  const bytes = new Uint8Array(16)
  crypto.getRandomValues(bytes)
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = [...bytes].map((value) => value.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

function send(type: string, payload: Record<string, unknown> = {}, extra: Record<string, unknown> = {}) {
  if (!socket || socket.readyState !== WebSocket.OPEN || !room.value) return
  socket.send(
    JSON.stringify({
      protocolVersion: '1.0',
      type,
      requestId: uuid(),
      roomId: room.value.roomId,
      expectedVersion: room.value.stateVersion,
      ...extra,
      payload,
    }),
  )
}

function act(type: string) {
  error.value = ''
  send('GAME_ACTION', { actionType: type }, { handId: room.value?.handId, turnId: room.value?.turnId })
}

function raise() {
  error.value = ''
  if (!raiseType.value) return
  const target = Math.floor(amount.value)
  if (minRaise.value === null || minRaise.value === undefined || target < minRaise.value || target > maxRaise.value) {
    error.value = `额度需在 ${minRaise.value ?? 0}—${maxRaise.value} 之间`
    return
  }
  send(
    'GAME_ACTION',
    { actionType: raiseType.value, raiseTo: target },
    { handId: room.value?.handId, turnId: room.value?.turnId },
  )
}

function shortcut(fraction: number) {
  if (!room.value) return
  const target = shortcutTarget(
    room.value.legalActions as unknown as ContractLegalActions,
    self.value?.streetBet ?? 0,
    room.value.potTotal,
    fraction,
  )
  if (target !== null) amount.value = target
}

function ready(value: boolean) {
  send('READY_MATCH', { ready: value })
}

function startMatch() {
  send('START_MATCH', {})
}

function leave() {
  if (!window.confirm('离开牌桌会按认输规则处理当前手，确定吗？')) return
  send('LEAVE_ROOM', {})
}

function surrender() {
  if (!window.confirm('认输将结束整场比赛，确定吗？')) return
  send('MATCH_SURRENDER', { matchId: room.value?.matchId })
}

function seatTag(seat: Seat): string {
  if (room.value?.actorSeat === seat.seat && room.value.phase === 'IN_HAND') return '行动中'
  if (seat.participantType === 'BOT') return '电脑'
  if (seat.seat === room.value?.selfSeat) return '你'
  return seat.connected ? '在线' : '离线'
}

async function loadSnapshot() {
  try {
    room.value = await api.get<Snapshot>(`/rooms/${roomId}`)
  } catch (failure) {
    if (failure instanceof ApiError) {
      error.value = failure.message
      if (failure.status === 403 || failure.status === 404) router.replace('/lobby')
    }
  }
}

function scheduleReconnect() {
  if (reconnectTimer) window.clearTimeout(reconnectTimer)
  const delay = Math.min(8000, 600 * (attempts + 1))
  attempts += 1
  reconnectTimer = window.setTimeout(() => {
    if (connection.value === 'RECONNECTING') connect()
  }, delay)
}

function connect() {
  connection.value = 'CONNECTING'
  const protocol = location.protocol === 'https:' ? 'wss' : 'ws'
  socket = new WebSocket(`${protocol}://${location.host}/ws/game`)
  socket.onopen = () => {
    attempts = 0
    connection.value = 'LIVE'
  }
  socket.onmessage = (event) => {
    let message: { type: string; data?: any }
    try {
      message = JSON.parse(event.data)
    } catch {
      return
    }
    if (message.type === 'CONNECTION_READY') {
      connection.value = 'LIVE'
    } else if (message.type === 'ROOM_SNAPSHOT') {
      room.value = message.data as Snapshot
      connection.value = 'LIVE'
    } else if (message.type === 'COMMAND_ACK') {
      const data = message.data as { status: string; message: string }
      if (data.status === 'REJECTED') error.value = data.message
      else notice.value = '操作已确认'
    } else if (message.type === 'ROOM_LEFT') {
      router.push('/lobby')
    } else if (message.type === 'ROOM_CLOSED') {
      error.value = '房间已关闭'
      router.push('/lobby')
    } else if (message.type === 'SESSION_EXPIRED') {
      router.push('/login')
    } else if (message.type === 'ERROR') {
      error.value = (message.data as { message: string }).message
    }
  }
  socket.onclose = (event) => {
    if (event.code === 4001) {
      connection.value = 'REPLACED'
      return
    }
    if (event.code === 4003) {
      connection.value = 'SESSION_EXPIRED'
      router.push('/login')
      return
    }
    connection.value = 'RECONNECTING'
    scheduleReconnect()
  }
  socket.onerror = () => {
    if (connection.value === 'LIVE') connection.value = 'RECONNECTING'
  }
}

onMounted(async () => {
  clockTimer = window.setInterval(() => (now.value = Date.now()), 250)
  await loadSnapshot()
  connect()
})

onUnmounted(() => {
  if (clockTimer) window.clearInterval(clockTimer)
  if (reconnectTimer) window.clearTimeout(reconnectTimer)
  socket?.close(1000, 'page closed')
})
</script>

<template>
  <div v-if="!room" class="f-panel">
    <p class="f-muted">正在进入牌桌…</p>
    <p v-if="error" class="f-error">{{ error }}</p>
  </div>

  <template v-else>
    <div class="f-panel">
      <div class="f-table-meta">
        <div>
          <h2 style="margin-bottom: 4px">{{ room.name }} <small class="f-muted">#{{ room.roomCode }}</small></h2>
          <p class="f-muted">
            {{ room.mode === 'HUMAN_VS_BOT' ? '人机对战' : '真人对战' }} · {{ phaseLabels[room.phase] ?? room.phase }}
            <span v-if="deadline !== null" class="f-countdown"> · 剩余 {{ deadline }}s</span>
          </p>
        </div>
        <div class="f-row">
          <span class="f-badge" :class="connection === 'LIVE' ? 'f-live' : 'f-off'">
            {{ connection === 'LIVE' ? '实时连接' : connection === 'CONNECTING' ? '连接中' : connection === 'RECONNECTING' ? '重连中' : connection }}
          </span>
          <button v-if="room.phase === 'IN_HAND'" class="f-danger" type="button" @click="surrender">认输</button>
          <button class="f-ghost" type="button" style="color: var(--f-green); border-color: var(--f-line)" @click="leave">
            离开牌桌
          </button>
        </div>
      </div>

      <div class="f-board">
        <div class="f-seat-grid">
          <div
            v-for="seat in orderedSeats"
            :key="seat.seat"
            class="f-seat"
            :class="{ 'f-active': room.actorSeat === seat.seat && room.phase === 'IN_HAND', 'f-folded': seat.folded }"
          >
            <div class="f-seat-head">
              <span class="f-seat-name">{{ seat.nickname }}</span>
              <span class="f-tag" :class="{ 'f-dim': seat.participantType === 'BOT' }">{{ seatTag(seat) }}</span>
              <span v-if="room.buttonSeat === seat.seat" class="f-tag">D</span>
              <span v-if="room.smallBlindSeat === seat.seat" class="f-tag f-dim">SB</span>
              <span v-if="room.bigBlindSeat === seat.seat" class="f-tag f-dim">BB</span>
            </div>
            <span class="f-seat-stack">{{ seat.stack.toLocaleString() }}</span>
            <span v-if="seat.streetBet" class="f-muted">本轮 {{ seat.streetBet }}</span>
            <div class="f-cards">
              <template v-if="seat.holeCards">
                <CardFace v-for="card in seat.holeCards" :key="card" :card="card" small />
              </template>
              <template v-else-if="seat.inHand">
                <CardFace small /><CardFace small />
              </template>
            </div>
          </div>
        </div>

        <div class="f-center">
          <span class="f-street">{{ room.street ? streetLabels[room.street] ?? room.street : '等待开局' }}</span>
          <div class="f-board-cards">
            <CardFace v-for="(card, index) in boardCards" :key="index" :card="card" :ghost="card === null" />
          </div>
          <div class="f-pot">
            <span>底池</span><b>{{ room.potTotal.toLocaleString() }}</b>
            <span>当前需跟 {{ room.currentBet }}</span>
          </div>
        </div>
      </div>

      <p v-if="error" class="f-error">{{ error }}</p>
      <p v-else-if="notice" class="f-notice">{{ notice }}</p>

      <div class="f-action-bar">
        <template v-if="myTurn">
          <div class="f-action-buttons">
            <button class="f-ghost" type="button" style="color: var(--f-green); border-color: var(--f-line)" @click="act('FOLD')">弃牌</button>
            <button
              v-if="room.legalActions.types.includes('CHECK')"
              class="f-gold"
              type="button"
              @click="act('CHECK')"
            >
              过牌
            </button>
            <button v-else class="f-gold" type="button" :disabled="!room.legalActions.types.includes('CALL')" @click="act('CALL')">
              跟注 {{ room.legalActions.callCost }}
            </button>
            <button
              v-if="raiseType"
              class="f-primary"
              type="button"
              :disabled="amount < (minRaise ?? Infinity) || amount > maxRaise"
              @click="raise"
            >
              {{ actionLabels[raiseType] }} {{ Math.floor(amount) }}
            </button>
            <button
              v-if="room.legalActions.types.includes('ALL_IN')"
              class="f-danger"
              type="button"
              @click="act('ALL_IN')"
            >
              全下 {{ self?.stack ?? 0 }}
            </button>
          </div>
          <div v-if="raiseType" class="f-raise">
            <input
              v-model.number="amount"
              class="f-number"
              type="number"
              :min="minRaise ?? 0"
              :max="maxRaise"
              step="1"
            />
            <input v-model.number="amount" type="range" :min="minRaise ?? 0" :max="maxRaise" step="1" />
            <div class="f-shortcuts">
              <button type="button" @click="amount = minRaise ?? amount">最低</button>
              <button type="button" @click="shortcut(0.5)">½ 池</button>
              <button type="button" @click="shortcut(1)">1 池</button>
            </div>
          </div>
        </template>

        <template v-else-if="room.phase === 'IN_HAND'">
          <p class="f-muted">
            {{ room.botThinkingSeats.length ? '电脑正在思考…' : connection !== 'LIVE' ? '连接尚未恢复' : '等待对手行动' }}
          </p>
        </template>

        <template v-else-if="room.phase === 'HAND_RESULT'">
          <p class="f-muted">本手已结算，{{ deadline ?? 5 }} 秒后自动开始下一手。</p>
        </template>

        <template v-else-if="canReady">
          <div class="f-action-buttons">
            <button
              v-if="!self?.ready"
              class="f-primary"
              type="button"
              @click="ready(true)"
            >
              我准备好了
            </button>
            <button v-else class="f-ghost" type="button" style="color: var(--f-green); border-color: var(--f-line)" @click="ready(false)">
              取消准备
            </button>
            <button v-if="room.canStartMatch" class="f-gold" type="button" @click="startMatch">开始牌局</button>
          </div>
          <p class="f-muted">
            {{ self?.ready ? '已准备，等待对手与房主开始。' : '准备后由房主开始；人机房电脑会自动准备。' }}
          </p>
        </template>
      </div>
    </div>

    <HandResultPanel v-if="review" :review="review" :current="room.phase === 'HAND_RESULT'" :match-result="matchResult" />

    <div class="f-panel">
      <details :open="showLog" @toggle="showLog = !showLog">
        <summary class="f-muted">动作记录（{{ room.actions.length }}）</summary>
        <div class="f-log" style="margin-top: 12px">
          <div v-for="action in room.actions" :key="action.seq">
            <span>{{ action.seq }} · {{ action.street }} · 座位 {{ action.seat + 1 }}</span>
            <span>{{ actionLabels[action.actionType] ?? action.actionType }}<template v-if="action.raiseTo"> → {{ action.raiseTo }}</template></span>
          </div>
          <p v-if="!room.actions.length" class="f-muted">还没有动作。盲注由服务端自动处理，不伪装成玩家动作。</p>
        </div>
      </details>
    </div>
  </template>
</template>
