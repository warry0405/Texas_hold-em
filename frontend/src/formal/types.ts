export interface ModeStats {
  mode: 'HUMAN_VS_HUMAN' | 'HUMAN_VS_BOT'
  played: number
  wins: number
  losses: number
  points: number
}

export interface Me {
  userId: string
  nickname: string
  avatarId: string
  username: string
  statsByMode: ModeStats[]
  currentRoomId: string | null
}

export interface Seat {
  seat: number
  participantType: 'HUMAN' | 'BOT'
  userId: string | null
  nickname: string
  avatarId: string
  connected: boolean
  ready: boolean
  inHand: boolean
  participantStatus: 'WAITING' | 'ACTIVE' | 'ELIMINATED' | 'SURRENDERED'
  stack: number
  streetBet: number
  totalContribution: number
  folded: boolean
  allIn: boolean
  holeCards: string[] | null
}

export interface LegalActions {
  types: string[]
  callCost: number
  minBetTo: number | null
  minRaiseTo: number | null
  maxRaiseTo: number | null
}

export interface ActionView {
  seq: number
  seat: number
  street: string
  actionType: string
  raiseTo: number | null
  chipsPaid: number
  source: string
  createdAt: string
  turnId: string
}

export interface HandResult {
  handId: string
  handNo: number
  endReason: string
  board: string[]
  revealedHoles: { seat: number; cards: string[] }[]
  pots: {
    potIndex: number
    capContribution: number
    amount: number
    eligibleSeats: number[]
    winnerSeats: number[]
    awards: { seat: number; amount: number }[]
  }[]
  seatResults: {
    seat: number
    startStack: number
    grossContribution: number
    returned: number
    awarded: number
    netChange: number
    endStack: number
    handCategory: number | null
    bestFive: string[] | null
  }[]
}

export interface MatchResult {
  matchId: string
  status: 'COMPLETED' | 'FORFEITED' | 'ABORTED'
  endReason: string
  winnerSeats: number[]
  standings: {
    seat: number
    finishRank: number | null
    pointsDelta: number
    currentStack: number
    cashOutStack: number
  }[]
}

export interface Snapshot {
  roomId: string
  roomCode: string
  name: string
  mode: 'HUMAN_VS_HUMAN' | 'HUMAN_VS_BOT'
  tableCapacity: number
  startMinPlayers: number
  hostSeat: number | null
  canStartMatch: boolean
  phase: string
  stateVersion: number
  serverTime: string
  matchId: string | null
  handId: string | null
  handNo: number | null
  matchInitialTotal: number
  cashOutTotal: number
  selfSeat: number
  seats: (Seat | null)[]
  street: string | null
  buttonSeat: number | null
  smallBlindSeat: number | null
  bigBlindSeat: number | null
  actorSeat: number | null
  turnId: string | null
  actionDeadlineAt: string | null
  nextHandAt: string | null
  reconnectDeadlineAt: string | null
  board: string[]
  potTotal: number
  currentBet: number
  lastFullRaiseSize: number
  legalActions: LegalActions
  surrenderSeats: number[]
  leaveAfterHandSeats: number[]
  botThinkingSeats: number[]
  result: HandResult | null
  matchResult: MatchResult | null
  actions: ActionView[]
  actionLogStartSeq: number
  actionLogTruncated: boolean
  pendingPersistence: unknown
}

export interface RoomListItem {
  roomId: string
  roomCode: string
  name: string
  mode: 'HUMAN_VS_HUMAN' | 'HUMAN_VS_BOT'
  tableCapacity: number
  seatsTaken: number
  phase: string
}

export interface DeckSummary {
  deckTemplateId: string
  name: string
  description: string
  version: number
  isSystem: boolean
  cardCount: number
}

export interface DeckDetail extends DeckSummary {
  cardOrder: string[]
}

export interface MatchSummary {
  matchId: string
  mode: string
  tableCapacity: number
  status: string
  selfSeat: number
  opponents: { seat: number; participantType: string; userId: string | null; nickname: string; avatarId: string }[]
  winnerSeats: number[]
  pointsDelta: number
  startedAt: string
  endedAt: string | null
  endReason: string | null
}

export interface MatchDetail {
  summary: MatchSummary
  participants: { seat: number; participantType: string; userId: string | null; nickname: string; avatarId: string }[]
  hands: { handId: string; handNo: number; status: string; endReason: string | null; startedAt: string; endedAt: string | null }[]
}
