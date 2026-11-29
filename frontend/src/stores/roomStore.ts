import { computed, ref, shallowRef, watch } from 'vue'
import type {
  ActionType,
  ClientMessage,
  DemoCapabilities,
  DemoSession,
  Mode,
  RoomSnapshot,
  ServerMessage,
} from '../contracts/generated/contracts'
import { ApiError, demoApi } from '../api/httpClient'
import { acceptVersion, actionPayload, RoomContext } from '../game/state'
import { GameSocket } from '../ws/gameSocket'
import { captureReview, type HandReview } from '../game/presentation'

export function useRoomStore() {
  const session = ref<DemoSession | null>(null)
  const capabilities = ref<DemoCapabilities | null>(null)
  const room = ref<RoomSnapshot | null>(null)
  const lastReview = shallowRef<HandReview | null>(null)
  const connection = ref('OFFLINE')
  const error = ref('')
  const traceId = ref('')
  const notice = ref('')
  const busy = ref(false)
  const pending = ref<string | null>(null)
  const pendingSince = ref(0)
  const now = ref(Date.now())
  const context = new RoomContext()
  let activeRoom: string | null = null
  let activeGeneration = 0
  let timeOffset = 0
  const ticker = setInterval(() => {
    now.value = Date.now() + timeOffset
  }, 250)
  const socket = new GameSocket(
    onEvent,
    (status) => {
      connection.value = status
      if (status !== 'LIVE') pending.value = null
    },
    () => {
      error.value = '收到不符合契约的消息，已暂停连接。请重新连接核实状态。'
    },
  )
  const self = computed(
    () => room.value?.seats.find((seat) => seat?.seat === room.value?.selfSeat) ?? null,
  )
  const canAct = computed(
    () =>
      connection.value === 'LIVE' &&
      !pending.value &&
      room.value?.phase === 'IN_HAND' &&
      room.value.actorSeat === room.value.selfSeat &&
      (!room.value.actionDeadlineAt || now.value < Date.parse(room.value.actionDeadlineAt)),
  )
  const unresolved = computed(() => !!pending.value && now.value - pendingSince.value >= 5000)
  watch(
    () => room.value?.turnId,
    () => {
      pending.value = null
    },
  )

  function fail(cause: unknown) {
    error.value = cause instanceof Error ? cause.message : '操作未完成，请重试'
    traceId.value = cause instanceof ApiError ? cause.traceId : ''
  }
  function merge(snapshot: RoomSnapshot, generation: number) {
    if (
      activeRoom !== snapshot.roomId ||
      !context.matches(snapshot.roomId, generation) ||
      !acceptVersion(room.value?.stateVersion, snapshot.stateVersion)
    )
      return
    lastReview.value = captureReview(lastReview.value, snapshot)
    room.value = snapshot
    timeOffset = Date.parse(snapshot.serverTime) - Date.now()
    now.value = Date.now() + timeOffset
  }
  async function enter(roomId: string) {
    activeRoom = roomId
    activeGeneration = context.enter(roomId)
    const generation = activeGeneration
    room.value = null
    lastReview.value = null
    try {
      merge(await demoApi.snapshot(roomId), generation)
      socket.connect()
    } catch (cause) {
      fail(cause)
    }
  }
  function requestSnapshot() {
    if (activeRoom)
      socket.send({
        protocolVersion: '1.0',
        type: 'SNAPSHOT_REQUEST',
        requestId: crypto.randomUUID(),
        roomId: activeRoom,
        payload: {},
      })
  }
  function onEvent(message: ServerMessage) {
    if (message.type === 'CONNECTION_READY') {
      requestSnapshot()
      return
    }
    if (message.type === 'SESSION_EXPIRED') {
      socket.stop()
      connection.value = 'SESSION_EXPIRED'
      error.value = '试玩身份已过期，请重新载入页面建立会话。'
      return
    }
    if (message.type === 'ROOM_SNAPSHOT') {
      merge(message.data, activeGeneration)
      return
    }
    if (message.type === 'ROOM_LEFT') {
      if (context.finishLeave(message.roomId, message.requestId)) {
        room.value = null
        lastReview.value = null
        activeRoom = null
        pending.value = null
        if (session.value) session.value.currentRoomId = null
        socket.stop()
        connection.value = 'OFFLINE'
        notice.value = '已离开牌桌，可以开启一场新牌局。'
      } else {
        // A reload loses requestId-to-membership context. Verify the current binding;
        // an old receipt alone must never release a newer room membership.
        void reconcile()
      }
      return
    }
    if (message.type === 'ROOM_CLOSED' && message.roomId === activeRoom) {
      notice.value = '房间已关闭'
      void reconcile()
      return
    }
    if (message.type === 'COMMAND_ACK') {
      if (!context.acceptsRequest(message.requestId)) return
      if (pending.value === message.requestId) pending.value = null
      if (message.data.status === 'REJECTED') {
        error.value = `${message.data.message}（${message.data.code}）`
        requestSnapshot()
      }
      // ACK never creates/restores membership or modifies chips.
      return
    }
    if (message.type === 'ERROR') {
      error.value = message.data.message
      pending.value = null
    }
  }
  async function bootstrap() {
    busy.value = true
    error.value = ''
    try {
      capabilities.value = await demoApi.capabilities()
      try {
        session.value = await demoApi.getSession()
        if (session.value.currentRoomId) await enter(session.value.currentRoomId)
      } catch (cause) {
        if (!(cause instanceof ApiError && cause.status === 401)) throw cause
      }
    } catch (cause) {
      fail(cause)
    } finally {
      busy.value = false
    }
  }
  async function reconcile() {
    const generation = activeGeneration
    const expectedRoom = activeRoom
    try {
      const current = await demoApi.getSession()
      if (generation !== activeGeneration || expectedRoom !== activeRoom) return
      session.value = current
      if (session.value.currentRoomId) {
        if (session.value.currentRoomId !== activeRoom) await enter(session.value.currentRoomId)
        else merge(await demoApi.snapshot(session.value.currentRoomId), generation)
      } else {
        room.value = null
        lastReview.value = null
        activeRoom = null
        socket.stop()
        connection.value = 'OFFLINE'
      }
    } catch (cause) {
      fail(cause)
    }
  }
  async function open(nickname: string, mode?: Mode, roomCode?: string) {
    if (busy.value || !capabilities.value) return
    busy.value = true
    error.value = ''
    notice.value = ''
    traceId.value = ''
    try {
      session.value = await demoApi.session({ nickname: nickname.trim() })
      if (session.value.currentRoomId) {
        await enter(session.value.currentRoomId)
        return
      }
      const joined = roomCode
        ? await demoApi.join({ roomCode })
        : await demoApi.create({
            name: `${nickname.trim()}的河岸牌桌`,
            mode: mode ?? 'HUMAN_VS_BOT',
            tableCapacity: 2,
          })
      session.value.currentRoomId = joined.roomId
      await enter(joined.roomId)
    } catch (cause) {
      fail(cause)
      await reconcile().catch(() => {})
    } finally {
      busy.value = false
    }
  }
  function send(
    type: 'READY_MATCH' | 'START_MATCH' | 'LEAVE_ROOM' | 'MATCH_SURRENDER' | 'GAME_ACTION',
    action?: ActionType,
    amount?: number,
  ) {
    const current = room.value
    if (!current || pending.value || connection.value !== 'LIVE') return
    error.value = ''
    traceId.value = ''
    notice.value = ''
    const requestId = crypto.randomUUID()
    const base = {
      protocolVersion: '1.0' as const,
      requestId,
      roomId: current.roomId,
      expectedVersion: current.stateVersion,
    }
    let command: ClientMessage
    try {
      switch (type) {
        case 'READY_MATCH':
          command = { ...base, type, payload: { ready: !self.value?.ready } }
          break
        case 'START_MATCH':
          command = { ...base, type, payload: {} }
          break
        case 'LEAVE_ROOM':
          command = { ...base, type, payload: {} }
          break
        case 'MATCH_SURRENDER':
          if (!current.matchId) return
          command = { ...base, type, payload: { matchId: current.matchId } }
          break
        case 'GAME_ACTION':
          if (!action || !canAct.value || !current.handId || !current.turnId) return
          command = {
            ...base,
            type,
            handId: current.handId,
            turnId: current.turnId,
            payload: actionPayload(action, current.legalActions, amount),
          }
          break
      }
      context.request(requestId)
      if (socket.send(command)) {
        pending.value = requestId
        pendingSince.value = now.value
        if (type === 'LEAVE_ROOM') notice.value = '已请求离开，等待服务端确认释放座位。'
      } else error.value = '连接尚未就绪，请连接后重新选择操作。'
    } catch (cause) {
      fail(cause)
    }
  }
  const sessionRefresh = setInterval(() => {
    if (session.value && connection.value !== 'SESSION_EXPIRED') void reconcile()
  }, 60_000)
  function reconnect() {
    error.value = ''
    socket.connect()
  }
  function dispose() {
    socket.stop()
    clearInterval(ticker)
    clearInterval(sessionRefresh)
  }
  return {
    session,
    capabilities,
    room,
    lastReview,
    self,
    connection,
    error,
    traceId,
    notice,
    busy,
    pending,
    now,
    canAct,
    unresolved,
    bootstrap,
    open,
    send,
    reconnect,
    requestSnapshot,
    dispose,
  }
}
