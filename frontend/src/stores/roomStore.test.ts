import { afterEach, describe, expect, it, vi } from 'vitest'
import type {
  DemoSession,
  HandResult,
  RoomSnapshot,
  ServerMessage,
} from '../contracts/generated/contracts'

const boundary = vi.hoisted(() => ({
  event: undefined as ((message: ServerMessage) => void) | undefined,
  getSession: vi.fn(),
  session: vi.fn(),
  snapshot: vi.fn(),
}))
vi.mock('../api/httpClient', () => ({
  ApiError: class extends Error {},
  demoApi: {
    capabilities: async () => ({ supportedTableCapacities: [2] }),
    getSession: boundary.getSession,
    session: boundary.session,
    snapshot: boundary.snapshot,
  },
}))
vi.mock('../ws/gameSocket', () => ({
  GameSocket: class {
    constructor(
      event: (message: ServerMessage) => void,
      private status: (status: string) => void,
    ) {
      boundary.event = event
    }
    connect() {
      this.status('LIVE')
    }
    stop() {}
    send() {
      return true
    }
  },
}))
import { useRoomStore } from './roomStore'

const roomA = 'a0000000-0000-4000-8000-000000000001'
const roomB = 'a0000000-0000-4000-8000-000000000002'
const identity = (currentRoomId: string | null): DemoSession => ({
  userId: '101',
  nickname: '旅人',
  currentRoomId,
})
function snapshot(roomId: string): RoomSnapshot {
  return {
    roomId,
    roomCode: '012345',
    name: '河岸牌桌',
    mode: 'HUMAN_VS_HUMAN',
    tableCapacity: 2,
    startMinPlayers: 2,
    hostSeat: 0,
    canStartMatch: false,
    phase: 'IN_HAND',
    stateVersion: 7,
    serverTime: '2026-10-18T02:00:00.000Z',
    matchId: '101',
    handId: '102',
    handNo: 1,
    matchInitialTotal: 2000,
    cashOutTotal: 0,
    selfSeat: 0,
    seats: [null, null],
    street: 'PREFLOP',
    buttonSeat: 0,
    smallBlindSeat: 0,
    bigBlindSeat: 1,
    actorSeat: 1,
    turnId: 'a0000000-0000-4000-8000-000000000003',
    actionDeadlineAt: null,
    nextHandAt: null,
    reconnectDeadlineAt: null,
    board: [],
    potTotal: 30,
    currentBet: 20,
    lastFullRaiseSize: 20,
    legalActions: { types: [], callCost: 0, minBetTo: null, minRaiseTo: null, maxRaiseTo: null },
    surrenderSeats: [],
    leaveAfterHandSeats: [0],
    botThinkingSeats: [],
    result: null,
    matchResult: null,
    actions: [],
    actionLogStartSeq: 1,
    actionLogTruncated: false,
    pendingPersistence: null,
  }
}
function oldLeave(roomId: string): ServerMessage {
  return {
    protocolVersion: '1.0',
    type: 'ROOM_LEFT',
    requestId: 'a0000000-0000-4000-8000-000000000004',
    roomId,
    stateVersion: 8,
    serverTime: '2026-10-18T02:00:00.000Z',
    data: { reason: 'SURRENDER_COMPLETE', releasedSeat: 0 },
  }
}
let store: ReturnType<typeof useRoomStore> | undefined
afterEach(() => {
  store?.dispose()
  store = undefined
  vi.resetAllMocks()
  vi.useRealTimers()
})

it('disables an actor action when the server deadline passes, without declaring a result', async () => {
  vi.useFakeTimers()
  vi.setSystemTime(new Date('2026-10-18T02:00:00.000Z'))
  boundary.getSession.mockResolvedValueOnce(identity(roomA))
  boundary.snapshot.mockResolvedValueOnce({
    ...snapshot(roomA),
    actorSeat: 0,
    actionDeadlineAt: '2026-10-18T02:00:01.000Z',
  })
  store = useRoomStore()
  await store.bootstrap()
  expect(store.canAct.value).toBe(true)
  await vi.advanceTimersByTimeAsync(1000)
  expect(store.canAct.value).toBe(false)
  expect(store.room.value?.phase).toBe('IN_HAND')
  expect(store.room.value?.result).toBeNull()
})

it('keeps a confirmed hand review through the next hand, ignores old frames, and clears a new match', async () => {
  const result: HandResult = {
    handId: '102',
    handNo: 1,
    endReason: 'FOLD',
    board: [],
    revealedHoles: [],
    pots: [
      {
        potIndex: 0,
        capContribution: 10,
        amount: 20,
        eligibleSeats: [1],
        winnerSeats: [1],
        awards: [{ seat: 1, amount: 20 }],
      },
    ],
    seatResults: [
      {
        seat: 0,
        startStack: 1000,
        grossContribution: 10,
        returned: 0,
        awarded: 0,
        netChange: -10,
        endStack: 990,
        handCategory: null,
        bestFive: null,
      },
      {
        seat: 1,
        startStack: 1000,
        grossContribution: 20,
        returned: 10,
        awarded: 20,
        netChange: 10,
        endStack: 1010,
        handCategory: null,
        bestFive: null,
      },
    ],
  }
  const settled: RoomSnapshot = { ...snapshot(roomA), result, phase: 'HAND_RESULT' }
  boundary.getSession.mockResolvedValueOnce(identity(roomA))
  boundary.snapshot.mockResolvedValueOnce(settled)
  store = useRoomStore()
  await store.bootstrap()
  const emit = (value: RoomSnapshot) =>
    boundary.event?.({
      protocolVersion: '1.0',
      type: 'ROOM_SNAPSHOT',
      requestId: null,
      roomId: roomA,
      stateVersion: value.stateVersion,
      serverTime: value.serverTime,
      data: value,
    })
  emit({ ...snapshot(roomA), stateVersion: 8, handId: '103' })
  expect(store.lastReview.value?.result.handId).toBe('102')
  emit({ ...settled, result: { ...result, handId: '99' } })
  expect(store.lastReview.value?.result.handId).toBe('102')
  emit({ ...snapshot(roomA), stateVersion: 9, matchId: null, phase: 'WAITING_READY' })
  expect(store.lastReview.value).toBeNull()
})

describe('Unknown leave receipt after reload', () => {
  it('keeps the snapshot until HTTP confirms membership ended, then releases it', async () => {
    boundary.getSession.mockResolvedValueOnce(identity(roomA))
    boundary.snapshot.mockResolvedValueOnce(snapshot(roomA))
    store = useRoomStore()
    await store.bootstrap()
    let confirm: ((value: DemoSession) => void) | undefined
    boundary.getSession.mockImplementationOnce(
      () =>
        new Promise<DemoSession>((resolve) => {
          confirm = resolve
        }),
    )
    boundary.event?.(oldLeave(roomA))
    expect(store.room.value?.roomId).toBe(roomA)
    confirm?.(identity(null))
    await vi.waitFor(() => expect(store?.room.value).toBeNull())
    expect(store.session.value?.currentRoomId).toBeNull()
    expect(store.connection.value).toBe('OFFLINE')
  })
  it('preserves a newer room binding when an old receipt is replayed', async () => {
    boundary.getSession.mockResolvedValue(identity(roomB))
    boundary.snapshot.mockResolvedValue(snapshot(roomB))
    store = useRoomStore()
    await store.bootstrap()
    boundary.event?.(oldLeave(roomA))
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(store.room.value?.roomId).toBe(roomB)
    expect(store.session.value?.currentRoomId).toBe(roomB)
    expect(store.connection.value).toBe('LIVE')
  })
  it('does not apply a delayed membership check from a previous entry generation', async () => {
    boundary.getSession.mockResolvedValueOnce(identity(roomA))
    boundary.snapshot.mockResolvedValueOnce(snapshot(roomA)).mockResolvedValueOnce(snapshot(roomB))
    boundary.session.mockResolvedValueOnce(identity(roomB))
    store = useRoomStore()
    await store.bootstrap()
    let confirm: ((value: DemoSession) => void) | undefined
    boundary.getSession.mockImplementationOnce(
      () =>
        new Promise<DemoSession>((resolve) => {
          confirm = resolve
        }),
    )
    boundary.event?.(oldLeave(roomA))
    await store.open('旅人')
    confirm?.(identity(null))
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(store.room.value?.roomId).toBe(roomB)
    expect(store.session.value?.currentRoomId).toBe(roomB)
  })
})
