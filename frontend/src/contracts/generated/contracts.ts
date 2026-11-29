/* Generated from docs/contracts schemas. Do not edit. Runtime Schema retains conditional constraints and array bounds. */

/**
 * 数据库ID：十进制字符串
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DbId".
 */
export type DbId = string
/**
 * UUID字符串
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Uuid".
 */
export type Uuid = string
/**
 * UTC时间，ISO8601，毫秒和Z
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Timestamp".
 */
export type Timestamp = string
/**
 * 真实座位索引；小于房间tableCapacity；不等于视觉位置
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Seat".
 */
export type Seat = number
/**
 * 整数筹码，首版及9座阶段总额最多9000
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Chips".
 */
export type Chips = number
/**
 * 安全整数版本号，单调递增
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Version".
 */
export type Version = number
/**
 * 点数+花色，如As、Td
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Card".
 */
export type Card = string
/**
 * 完整52张牌排列
 *
 * @minItems 52
 * @maxItems 52
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "CardOrder".
 */
export type CardOrder = Card[]
/**
 * 内置头像编号
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "AvatarId".
 */
export type AvatarId =
  'avatar-01' | 'avatar-02' | 'avatar-03' | 'avatar-04' | 'avatar-05' | 'avatar-06' | 'avatar-07' | 'avatar-08'
/**
 * 协议支持的容量值；实际启用容量由capabilities决定
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "TableCapacity".
 */
export type TableCapacity = 2 | 6 | 8 | 9
/**
 * 真人联机或人机模式
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Mode".
 */
export type Mode = 'HUMAN_VS_HUMAN' | 'HUMAN_VS_BOT'
/**
 * 房间阶段
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Phase".
 */
export type Phase =
  | 'WAITING_PLAYERS'
  | 'WAITING_READY'
  | 'IN_HAND'
  | 'HAND_RESULT'
  | 'WAITING_RECONNECT'
  | 'MATCH_RESULT'
  | 'PERSISTENCE_PENDING'
/**
 * 比赛持久化状态
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MatchStatus".
 */
export type MatchStatus = 'ACTIVE' | 'COMPLETED' | 'FORFEITED' | 'ABORTED'
/**
 * 手牌持久化状态
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "HandStatus".
 */
export type HandStatus = 'ACTIVE' | 'COMPLETED' | 'ABORTED'
/**
 * 游戏动作
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ActionType".
 */
export type ActionType = 'FOLD' | 'CHECK' | 'CALL' | 'BET' | 'RAISE' | 'ALL_IN'
/**
 * 动作来源
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Source".
 */
export type Source = 'HUMAN' | 'BOT' | 'TIMEOUT' | 'SURRENDER_AUTO'
/**
 * 手牌阶段
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Street".
 */
export type Street = 'PREFLOP' | 'FLOP' | 'TURN' | 'RIVER' | 'SHOWDOWN'
/**
 * 房间可见性
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Visibility".
 */
export type Visibility = 'PUBLIC' | 'PRIVATE'
/**
 * 结束原因；具体允许值受手/场状态限制
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "EndReason".
 */
export type EndReason = 'SHOWDOWN' | 'FOLD' | 'BUST' | 'SURRENDER' | 'DISCONNECT' | 'ALL_LEFT' | 'SERVER_RESTART'
/**
 * 稳定业务错误码，message只用于展示
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ErrorCode".
 */
export type ErrorCode =
  | 'VALIDATION_ERROR'
  | 'UNAUTHENTICATED'
  | 'CSRF_INVALID'
  | 'FORBIDDEN'
  | 'USERNAME_EXISTS'
  | 'INVALID_CREDENTIALS'
  | 'ROOM_NOT_FOUND'
  | 'ROOM_FULL'
  | 'ALREADY_IN_ROOM'
  | 'MATCH_STARTED'
  | 'NOT_HOST'
  | 'NOT_READY'
  | 'CAPACITY_NOT_ENABLED'
  | 'NOT_YOUR_TURN'
  | 'TURN_EXPIRED'
  | 'STALE_VERSION'
  | 'HAND_MISMATCH'
  | 'ILLEGAL_ACTION'
  | 'INVALID_RAISE'
  | 'REQUEST_ID_CONFLICT'
  | 'DECK_INVALID'
  | 'VERSION_CONFLICT'
  | 'RESOURCE_NOT_FOUND'
  | 'TEMPLATE_LIMIT'
  | 'MATCH_END_PENDING'
  | 'PERSISTENCE_UNAVAILABLE'
  | 'RATE_LIMITED'
  | 'MESSAGE_TOO_LARGE'
  | 'INVALID_MESSAGE'
  | 'INTERNAL_ERROR'
  | 'PERSISTENCE_OPERATION_MISMATCH'
/**
 * 参与者身份快照
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ParticipantSummary".
 */
export type ParticipantSummary = {
  seat: Seat
  /**
   * 参与者类型
   */
  participantType: 'HUMAN' | 'BOT'
  userId: DbId | null
  /**
   * 昵称，去首尾空白、拒绝控制字符
   */
  nickname: string
  avatarId: AvatarId
}
/**
 * 按接收者脱敏的座位
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "SeatView".
 */
export type SeatView = {
  seat: Seat
  /**
   * 参与者类型
   */
  participantType: 'HUMAN' | 'BOT'
  userId: DbId | null
  /**
   * 昵称，去首尾空白、拒绝控制字符
   */
  nickname: string
  avatarId: AvatarId
  connected: boolean
  ready: boolean
  /**
   * 是否参与当前手
   */
  inHand: boolean
  /**
   * 参与者状态
   */
  participantStatus: 'WAITING' | 'ACTIVE' | 'ELIMINATED' | 'SURRENDERED'
  stack: Chips
  streetBet: Chips
  totalContribution: Chips
  folded: boolean
  allIn: boolean
  holeCards: Card[] | null
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "PersistenceKind".
 */
export type PersistenceKind = 'START_MATCH' | 'START_HAND' | 'SETTLE_HAND' | 'END_MATCH'
/**
 * 当前账户视角的比赛摘要
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MatchSummary".
 */
export type MatchSummary = {
  matchId: DbId
  mode: Mode
  tableCapacity: TableCapacity
  status: MatchStatus
  selfSeat: Seat
  /**
   * 其他开场参与者
   *
   * @minItems 1
   * @maxItems 8
   */
  opponents: ParticipantSummary[]
  /**
   * 赢家，中止/未结束为空
   *
   * @minItems 0
   * @maxItems 9
   */
  winnerSeats: Seat[]
  pointsDelta: 0 | 3
  startedAt: Timestamp
  endedAt: Timestamp | null
  /**
   * game_match.end_reason；ACTIVE为null，终态明确返回，禁止从最后一手原因推断
   */
  endReason: EndReason | null
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ClientMessage".
 */
export type ClientMessage =
  | READY_MATCHCommand
  | START_MATCHCommand
  | GAME_ACTIONCommand
  | MATCH_SURRENDERCommand
  | LEAVE_ROOMCommand
  | PERSISTENCE_RETRYCommand
  | SNAPSHOT_REQUESTCommand
  | PINGCommand
/**
 * 服务端事件 COMMAND_ACK
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "COMMAND_ACKEvent".
 */
export type COMMAND_ACKEvent = {
  protocolVersion: '1.0'
  type: 'COMMAND_ACK'
  requestId: Uuid
  roomId: Uuid
  stateVersion: Version | null
  serverTime: Timestamp
  /**
   * 命令确认
   */
  data: {
    status: 'ACCEPTED' | 'REJECTED'
    code:
      | 'OK'
      | 'VALIDATION_ERROR'
      | 'UNAUTHENTICATED'
      | 'CSRF_INVALID'
      | 'FORBIDDEN'
      | 'USERNAME_EXISTS'
      | 'INVALID_CREDENTIALS'
      | 'ROOM_NOT_FOUND'
      | 'ROOM_FULL'
      | 'ALREADY_IN_ROOM'
      | 'MATCH_STARTED'
      | 'NOT_HOST'
      | 'NOT_READY'
      | 'CAPACITY_NOT_ENABLED'
      | 'NOT_YOUR_TURN'
      | 'TURN_EXPIRED'
      | 'STALE_VERSION'
      | 'HAND_MISMATCH'
      | 'ILLEGAL_ACTION'
      | 'INVALID_RAISE'
      | 'REQUEST_ID_CONFLICT'
      | 'DECK_INVALID'
      | 'VERSION_CONFLICT'
      | 'RESOURCE_NOT_FOUND'
      | 'TEMPLATE_LIMIT'
      | 'MATCH_END_PENDING'
      | 'PERSISTENCE_UNAVAILABLE'
      | 'RATE_LIMITED'
      | 'MESSAGE_TOO_LARGE'
      | 'INVALID_MESSAGE'
      | 'INTERNAL_ERROR'
      | 'PERSISTENCE_OPERATION_MISMATCH'
    message: string
    acceptedVersion: Version | null
  }
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ServerMessage".
 */
export type ServerMessage =
  | CONNECTION_READYEvent
  | COMMAND_ACKEvent
  | ROOM_SNAPSHOTEvent
  | ROOM_CLOSEDEvent
  | SESSION_EXPIREDEvent
  | PONGEvent
  | ERROREvent
  | ROOM_LEFTEvent

export interface ContractBundle {}
/**
 * 严格空对象
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Empty".
 */
export interface Empty {}
/**
 * HTTP失败响应
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ErrorResponse".
 */
export interface ErrorResponse {
  code: ErrorCode
  /**
   * 中文提示
   */
  message: string
  data: null
  /**
   * 追踪标识
   */
  traceId: string
}
/**
 * CSRF令牌
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "CsrfData".
 */
export interface CsrfData {
  /**
   * 修改类请求的HTTP头名
   */
  headerName: 'X-CSRF-TOKEN'
  /**
   * 临时CSRF令牌
   */
  token: string
}
/**
 * 注册输入
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RegisterRequest".
 */
export interface RegisterRequest {
  /**
   * 用户名
   */
  username: string
  /**
   * 密码；另校验UTF8最多72字节
   */
  password: string
  /**
   * 昵称，去首尾空白、拒绝控制字符
   */
  nickname: string
  avatarId: AvatarId
}
/**
 * 登录输入
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "LoginRequest".
 */
export interface LoginRequest {
  /**
   * 用户名
   */
  username: string
  /**
   * 密码；另校验UTF8最多72字节
   */
  password: string
}
/**
 * 资料更新，不允许积分字段
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ProfileUpdateRequest".
 */
export interface ProfileUpdateRequest {
  /**
   * 昵称，去首尾空白、拒绝控制字符
   */
  nickname: string
  avatarId: AvatarId
}
/**
 * 新建用户标识
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "UserIdData".
 */
export interface UserIdData {
  userId: DbId
}
/**
 * 基本用户资料
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ProfileData".
 */
export interface ProfileData {
  userId: DbId
  /**
   * 昵称，去首尾空白、拒绝控制字符
   */
  nickname: string
  avatarId: AvatarId
}
/**
 * 单模式战绩
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ModeStats".
 */
export interface ModeStats {
  mode: Mode
  /**
   * 计入的完整/认输场数
   */
  played: number
  /**
   * 胜场
   */
  wins: number
  /**
   * 负场
   */
  losses: number
  /**
   * 该模式积分
   */
  points: number
}
/**
 * 当前账户与房间
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MeData".
 */
export interface MeData {
  userId: DbId
  /**
   * 昵称，去首尾空白、拒绝控制字符
   */
  nickname: string
  avatarId: AvatarId
  /**
   * 用户名
   */
  username: string
  /**
   * 两种模式各一项
   *
   * @minItems 2
   * @maxItems 2
   */
  statsByMode: ModeStats[]
  currentRoomId: Uuid | null
}
/**
 * 创建房间；首版仅开放容量2
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "CreateRoomRequest".
 */
export interface CreateRoomRequest {
  /**
   * 房间名
   */
  name: string
  mode: Mode
  visibility: Visibility
  deckTemplateId: DbId
  tableCapacity: TableCapacity
}
/**
 * 通过房间号加入
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "JoinRoomRequest".
 */
export interface JoinRoomRequest {
  /**
   * 6位房间号
   */
  roomCode: string
}
/**
 * 按容量匹配真人房
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MatchmakingRequest".
 */
export interface MatchmakingRequest {
  tableCapacity: TableCapacity
}
/**
 * 加入房间后的定位信息
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RoomJoinedData".
 */
export interface RoomJoinedData {
  roomId: Uuid
  /**
   * 6位房间号
   */
  roomCode: string
  mode: Mode
  tableCapacity: TableCapacity
  phase: Phase
}
/**
 * 大厅公开空位房
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RoomListItem".
 */
export interface RoomListItem {
  roomId: Uuid
  /**
   * 6位房间号
   */
  roomCode: string
  /**
   * 房间名
   */
  name: string
  mode: Mode
  tableCapacity: TableCapacity
  /**
   * 已占座数量
   */
  seatsTaken: number
  phase: Phase
}
/**
 * 创建个人完整牌组模板
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DeckCreateRequest".
 */
export interface DeckCreateRequest {
  /**
   * 模板名称
   */
  name: string
  /**
   * 模板说明
   */
  description: string
  cardOrder: CardOrder
}
/**
 * 按版本更新模板
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DeckUpdateRequest".
 */
export interface DeckUpdateRequest {
  /**
   * 模板名称
   */
  name: string
  /**
   * 模板说明
   */
  description: string
  cardOrder: CardOrder
  expectedVersion: Version
}
/**
 * 模板保存结果
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DeckSavedData".
 */
export interface DeckSavedData {
  deckTemplateId: DbId
  version: Version
}
/**
 * 模板摘要
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DeckSummary".
 */
export interface DeckSummary {
  deckTemplateId: DbId
  /**
   * 模板名称
   */
  name: string
  /**
   * 模板说明
   */
  description: string
  version: Version
  /**
   * 系统模板是否只读
   */
  isSystem: boolean
  cardCount: 52
}
/**
 * 完整模板
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DeckDetail".
 */
export interface DeckDetail {
  deckTemplateId: DbId
  /**
   * 模板名称
   */
  name: string
  /**
   * 模板说明
   */
  description: string
  version: Version
  /**
   * 系统模板是否只读
   */
  isSystem: boolean
  cardCount: 52
  cardOrder: CardOrder
}
/**
 * 仅当前用户合法动作
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "LegalActions".
 */
export interface LegalActions {
  /**
   * 可选动作
   *
   * @minItems 0
   * @maxItems 6
   */
  types: ActionType[]
  callCost: Chips
  minBetTo: Chips | null
  minRaiseTo: Chips | null
  maxRaiseTo: Chips | null
}
/**
 * 已公开底牌
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RevealedHole".
 */
export interface RevealedHole {
  seat: Seat
  /**
   * 两张公开底牌
   *
   * @minItems 2
   * @maxItems 2
   */
  cards: Card[]
}
/**
 * 某池的单座奖励
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "PotAward".
 */
export interface PotAward {
  seat: Seat
  amount: Chips
}
/**
 * 一个已结算池
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "PotResult".
 */
export interface PotResult {
  /**
   * 池顺序，从0开始
   */
  potIndex: number
  capContribution: Chips
  /**
   * 已结算池金额，必须大于0
   */
  amount: number
  /**
   * 有资格争夺该池的座位
   *
   * @minItems 1
   * @maxItems 9
   */
  eligibleSeats: Seat[]
  /**
   * 该池赢家，可能多人
   *
   * @minItems 1
   * @maxItems 9
   */
  winnerSeats: Seat[]
  /**
   * 各赢家奖励
   *
   * @minItems 1
   * @maxItems 9
   */
  awards: PotAward[]
}
/**
 * 单座本手筹码变化
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "SeatResult".
 */
export interface SeatResult {
  seat: Seat
  startStack: Chips
  grossContribution: Chips
  returned: Chips
  awarded: Chips
  /**
   * 净变化，可负
   */
  netChange: number
  endStack: Chips
  handCategory: number | null
  bestFive: Card[] | null
}
/**
 * 本手完整结算
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "HandResult".
 */
export interface HandResult {
  handId: DbId
  /**
   * 本场手序号
   */
  handNo: number
  endReason: EndReason
  /**
   * 已发公共牌
   *
   * @minItems 0
   * @maxItems 5
   */
  board: Card[]
  /**
   * 实际公开的底牌
   *
   * @minItems 0
   * @maxItems 9
   */
  revealedHoles: RevealedHole[]
  /**
   * 独立池结算
   *
   * @minItems 1
   * @maxItems 9
   */
  pots: PotResult[]
  /**
   * 开手参与者结果
   *
   * @minItems 2
   * @maxItems 9
   */
  seatResults: SeatResult[]
}
/**
 * 整场参与者结果
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Standing".
 */
export interface Standing {
  seat: Seat
  finishRank: number | null
  pointsDelta: 0 | 3
  currentStack: Chips
  cashOutStack: Chips
}
/**
 * 整场结果
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MatchResult".
 */
export interface MatchResult {
  matchId: DbId
  status: MatchStatus
  endReason: EndReason
  /**
   * 整场赢家，中止为空
   *
   * @minItems 0
   * @maxItems 9
   */
  winnerSeats: Seat[]
  /**
   * 全部开场参与者
   *
   * @minItems 2
   * @maxItems 9
   */
  standings: Standing[]
}
/**
 * 本人完整房间快照；包含已预留的多人集合结构
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RoomSnapshot".
 */
export interface RoomSnapshot {
  roomId: Uuid
  /**
   * 6位房间号
   */
  roomCode: string
  /**
   * 房间名
   */
  name: string
  mode: Mode
  tableCapacity: TableCapacity
  startMinPlayers: 2
  hostSeat: Seat | null
  canStartMatch: boolean
  phase: Phase
  stateVersion: Version
  serverTime: Timestamp
  matchId: DbId | null
  handId: DbId | null
  handNo: number | null
  matchInitialTotal: Chips
  cashOutTotal: Chips
  selfSeat: Seat
  /**
   * 长度等于tableCapacity；索引即seat，空位null
   *
   * @minItems 2
   * @maxItems 9
   */
  seats: (SeatView | null)[]
  street: Street | null
  buttonSeat: Seat | null
  smallBlindSeat: Seat | null
  bigBlindSeat: Seat | null
  actorSeat: Seat | null
  turnId: Uuid | null
  actionDeadlineAt: Timestamp | null
  nextHandAt: Timestamp | null
  reconnectDeadlineAt: Timestamp | null
  /**
   * 已公开公共牌
   *
   * @minItems 0
   * @maxItems 5
   */
  board: Card[]
  potTotal: Chips
  currentBet: Chips
  lastFullRaiseSize: Chips
  legalActions: LegalActions
  /**
   * 认输申请者；双人至多一项
   *
   * @minItems 0
   * @maxItems 9
   */
  surrenderSeats: Seat[]
  /**
   * 手后离开者
   *
   * @minItems 0
   * @maxItems 9
   */
  leaveAfterHandSeats: Seat[]
  /**
   * 正在计算的电脑座位
   *
   * @minItems 0
   * @maxItems 9
   */
  botThinkingSeats: Seat[]
  result: HandResult | null
  matchResult: MatchResult | null
  /**
   * 当前手最近200条公开动作，按seq升序；换手清空，结果阶段保留
   *
   * @maxItems 200
   */
  actions: ActionView[]
  /**
   * 所带首条seq；空列表为1
   */
  actionLogStartSeq: number
  /**
   * 起始seq大于1时为true；当前手较早记录未带入快照
   */
  actionLogTruncated: boolean
  pendingPersistence: PendingPersistence | null
}
/**
 * 当前手公开动作；seq从1递增，turnId关联来源决策，不记录盲注和私有牌
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ActionView".
 */
export interface ActionView {
  /**
   * 手内序号
   */
  seq: number
  seat: Seat
  street: Street
  actionType: ActionType
  raiseTo: Chips | null
  chipsPaid: Chips
  source: Source
  createdAt: Timestamp
  turnId: Uuid
}
/**
 * 一个房间至多一项保存操作；目标只引用已提交ID，不展示候选牌局或隐藏牌
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "PendingPersistence".
 */
export interface PendingPersistence {
  operationId: Uuid
  kind: PersistenceKind
  targetMatchId: DbId | null
  targetHandId: DbId | null
  attemptCount: number
  automaticRetriesRemaining: number
  nextRetryAt: Timestamp | null
  lastError: 'PERSISTENCE_UNAVAILABLE' | null
  /**
   * 写入或确认提交结果期间为true；此时禁止再发人工重试
   */
  inFlight: boolean
}
/**
 * 已保存电脑决策摘要
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "BotDecisionView".
 */
export interface BotDecisionView {
  turnId: Uuid
  seat: Seat
  /**
   * 算法版本
   */
  botProfile: string
  /**
   * 已完成样本数
   */
  sampleCount: number
  equityEstimate: number | null
  /**
   * 计算耗时毫秒
   */
  computeMs: number
  fallbackReason: ('INSUFFICIENT_SAMPLES' | 'TIME_BUDGET' | 'QUEUE_FULL' | 'DEADLINE_EXCEEDED') | null
  chosenAction: ActionType
}
/**
 * 历史手摘要
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "HandSummary".
 */
export interface HandSummary {
  handId: DbId
  /**
   * 手序号
   */
  handNo: number
  status: HandStatus
  endReason: EndReason | null
  startedAt: Timestamp
  endedAt: Timestamp | null
}
/**
 * 比赛详情
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MatchDetail".
 */
export interface MatchDetail {
  summary: MatchSummary
  /**
   * 开场参与者
   *
   * @minItems 2
   * @maxItems 9
   */
  participants: ParticipantSummary[]
  /**
   * 本场各手
   *
   * @minItems 0
   * @maxItems 100000
   */
  hands: HandSummary[]
}
/**
 * 手详情；未公开底牌不会额外返回
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "HandDetail".
 */
export interface HandDetail {
  summary: HandSummary
  result: HandResult | null
  /**
   * 已保存公开动作
   *
   * @minItems 0
   * @maxItems 100000
   */
  actions: ActionView[]
  /**
   * 本手电脑决策
   *
   * @minItems 0
   * @maxItems 100000
   */
  botDecisions: BotDecisionView[]
}
/**
 * 规则章节
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RuleSection".
 */
export interface RuleSection {
  /**
   * 章节ID
   */
  id: string
  /**
   * 标题
   */
  title: string
  /**
   * 文本正文
   */
  body: string
}
/**
 * 可展示规则
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RulesData".
 */
export interface RulesData {
  /**
   * 规则版本
   */
  ruleVersion: string
  /**
   * 规则章节
   *
   * @minItems 1
   * @maxItems 30
   */
  sections: RuleSection[]
}
/**
 * 实际启用能力，不能将规划容量当作已支持
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "Capabilities".
 */
export interface Capabilities {
  protocolVersion: '1.0'
  /**
   * 已启用容量，首版[2]
   *
   * @minItems 1
   * @maxItems 4
   */
  supportedTableCapacities: TableCapacity[]
  /**
   * 已启用模式
   *
   * @minItems 1
   * @maxItems 2
   */
  supportedModes: Mode[]
  startMinPlayers: 2
  /**
   * 已启用命令
   *
   * @minItems 1
   * @maxItems 8
   *
   * Items: 客户端命令
   */
  enabledCommands: (
    | 'READY_MATCH'
    | 'START_MATCH'
    | 'GAME_ACTION'
    | 'MATCH_SURRENDER'
    | 'LEAVE_ROOM'
    | 'PERSISTENCE_RETRY'
    | 'SNAPSHOT_REQUEST'
    | 'PING'
  )[]
  /**
   * 当前规则版本
   */
  ruleVersion: string
  /**
   * 电脑算法
   *
   * @minItems 1
   * @maxItems 10
   *
   * Items: 已启用电脑算法
   */
  botProfiles: string[]
}
/**
 * 不含敏感配置的健康摘要
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "HealthData".
 */
export interface HealthData {
  /**
   * 健康状态
   */
  status: 'UP' | 'DOWN'
  /**
   * 应用版本
   */
  version: string
}
/**
 * 分页RoomListItem
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RoomPage".
 */
export interface RoomPage {
  /**
   * 当前页条目
   *
   * @minItems 0
   * @maxItems 100
   */
  items: RoomListItem[]
  /**
   * 页码
   */
  page: number
  /**
   * 每页数
   */
  pageSize: number
  /**
   * 总条目数
   */
  total: number
}
/**
 * 分页DeckSummary
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DeckPage".
 */
export interface DeckPage {
  /**
   * 当前页条目
   *
   * @minItems 0
   * @maxItems 100
   */
  items: DeckSummary[]
  /**
   * 页码
   */
  page: number
  /**
   * 每页数
   */
  pageSize: number
  /**
   * 总条目数
   */
  total: number
}
/**
 * 分页MatchSummary
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MatchPage".
 */
export interface MatchPage {
  /**
   * 当前页条目
   *
   * @minItems 0
   * @maxItems 100
   */
  items: MatchSummary[]
  /**
   * 页码
   */
  page: number
  /**
   * 每页数
   */
  pageSize: number
  /**
   * 总条目数
   */
  total: number
}
/**
 * HTTP成功响应：getCsrf
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetCsrfResponse".
 */
export interface GetCsrfResponse {
  code: 'OK'
  message: string
  data: CsrfData
  traceId: string
}
/**
 * HTTP成功响应：register
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "RegisterResponse".
 */
export interface RegisterResponse {
  code: 'OK'
  message: string
  data: UserIdData
  traceId: string
}
/**
 * HTTP成功响应：login
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "LoginResponse".
 */
export interface LoginResponse {
  code: 'OK'
  message: string
  data: ProfileData
  traceId: string
}
/**
 * HTTP成功响应：logout
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "LogoutResponse".
 */
export interface LogoutResponse {
  code: 'OK'
  message: string
  data: Empty
  traceId: string
}
/**
 * HTTP成功响应：getMe
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetMeResponse".
 */
export interface GetMeResponse {
  code: 'OK'
  message: string
  data: MeData
  traceId: string
}
/**
 * HTTP成功响应：updateMe
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "UpdateMeResponse".
 */
export interface UpdateMeResponse {
  code: 'OK'
  message: string
  data: ProfileData
  traceId: string
}
/**
 * HTTP成功响应：listRooms
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ListRoomsResponse".
 */
export interface ListRoomsResponse {
  code: 'OK'
  message: string
  data: RoomPage
  traceId: string
}
/**
 * HTTP成功响应：createRoom
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "CreateRoomResponse".
 */
export interface CreateRoomResponse {
  code: 'OK'
  message: string
  data: RoomJoinedData
  traceId: string
}
/**
 * HTTP成功响应：joinRoom
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "JoinRoomResponse".
 */
export interface JoinRoomResponse {
  code: 'OK'
  message: string
  data: RoomJoinedData
  traceId: string
}
/**
 * HTTP成功响应：getRoomSnapshot
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetRoomSnapshotResponse".
 */
export interface GetRoomSnapshotResponse {
  code: 'OK'
  message: string
  data: RoomSnapshot
  traceId: string
}
/**
 * HTTP成功响应：startMatchmaking
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "StartMatchmakingResponse".
 */
export interface StartMatchmakingResponse {
  code: 'OK'
  message: string
  data: RoomJoinedData
  traceId: string
}
/**
 * HTTP成功响应：cancelMatchmaking
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "CancelMatchmakingResponse".
 */
export interface CancelMatchmakingResponse {
  code: 'OK'
  message: string
  data: Empty
  traceId: string
}
/**
 * HTTP成功响应：listDeckTemplates
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ListDeckTemplatesResponse".
 */
export interface ListDeckTemplatesResponse {
  code: 'OK'
  message: string
  data: DeckPage
  traceId: string
}
/**
 * HTTP成功响应：createDeckTemplate
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "CreateDeckTemplateResponse".
 */
export interface CreateDeckTemplateResponse {
  code: 'OK'
  message: string
  data: DeckSavedData
  traceId: string
}
/**
 * HTTP成功响应：getDeckTemplate
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetDeckTemplateResponse".
 */
export interface GetDeckTemplateResponse {
  code: 'OK'
  message: string
  data: DeckDetail
  traceId: string
}
/**
 * HTTP成功响应：updateDeckTemplate
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "UpdateDeckTemplateResponse".
 */
export interface UpdateDeckTemplateResponse {
  code: 'OK'
  message: string
  data: DeckSavedData
  traceId: string
}
/**
 * HTTP成功响应：deleteDeckTemplate
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DeleteDeckTemplateResponse".
 */
export interface DeleteDeckTemplateResponse {
  code: 'OK'
  message: string
  data: Empty
  traceId: string
}
/**
 * HTTP成功响应：listMatches
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ListMatchesResponse".
 */
export interface ListMatchesResponse {
  code: 'OK'
  message: string
  data: MatchPage
  traceId: string
}
/**
 * HTTP成功响应：getMatch
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetMatchResponse".
 */
export interface GetMatchResponse {
  code: 'OK'
  message: string
  data: MatchDetail
  traceId: string
}
/**
 * HTTP成功响应：getHand
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetHandResponse".
 */
export interface GetHandResponse {
  code: 'OK'
  message: string
  data: HandDetail
  traceId: string
}
/**
 * HTTP成功响应：getRules
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetRulesResponse".
 */
export interface GetRulesResponse {
  code: 'OK'
  message: string
  data: RulesData
  traceId: string
}
/**
 * HTTP成功响应：getHealth
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetHealthResponse".
 */
export interface GetHealthResponse {
  code: 'OK'
  message: string
  data: HealthData
  traceId: string
}
/**
 * HTTP成功响应：getCapabilities
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GetCapabilitiesResponse".
 */
export interface GetCapabilitiesResponse {
  code: 'OK'
  message: string
  data: Capabilities
  traceId: string
}
/**
 * 客户端命令 READY_MATCH
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "READY_MATCHCommand".
 */
export interface READY_MATCHCommand {
  protocolVersion: '1.0'
  type: 'READY_MATCH'
  requestId: Uuid
  roomId: Uuid
  expectedVersion: Version
  /**
   * 设置准备
   */
  payload: {
    ready: boolean
  }
}
/**
 * 客户端命令 START_MATCH
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "START_MATCHCommand".
 */
export interface START_MATCHCommand {
  protocolVersion: '1.0'
  type: 'START_MATCH'
  requestId: Uuid
  roomId: Uuid
  expectedVersion: Version
  /**
   * 由房主开始本场
   */
  payload: {}
}
/**
 * 客户端命令 GAME_ACTION
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "GAME_ACTIONCommand".
 */
export interface GAME_ACTIONCommand {
  protocolVersion: '1.0'
  type: 'GAME_ACTION'
  requestId: Uuid
  roomId: Uuid
  expectedVersion: Version
  handId: DbId
  turnId: Uuid
  payload:
    | {
        actionType: 'BET' | 'RAISE'
        raiseTo: Chips
      }
    | {
        actionType: 'FOLD' | 'CHECK' | 'CALL' | 'ALL_IN'
      }
}
/**
 * 客户端命令 MATCH_SURRENDER
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "MATCH_SURRENDERCommand".
 */
export interface MATCH_SURRENDERCommand {
  protocolVersion: '1.0'
  type: 'MATCH_SURRENDER'
  requestId: Uuid
  roomId: Uuid
  expectedVersion: Version
  /**
   * 整场认输申请
   */
  payload: {
    matchId: DbId
  }
}
/**
 * 客户端命令 LEAVE_ROOM
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "LEAVE_ROOMCommand".
 */
export interface LEAVE_ROOMCommand {
  protocolVersion: '1.0'
  type: 'LEAVE_ROOM'
  requestId: Uuid
  roomId: Uuid
  expectedVersion: Version
  /**
   * 离开房间
   */
  payload: {}
}
/**
 * 客户端命令 PERSISTENCE_RETRY
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "PERSISTENCE_RETRYCommand".
 */
export interface PERSISTENCE_RETRYCommand {
  protocolVersion: '1.0'
  type: 'PERSISTENCE_RETRY'
  requestId: Uuid
  roomId: Uuid
  expectedVersion: Version
  /**
   * 重试当前待保存操作，不需要不存在的handId
   */
  payload: {
    operationId: Uuid
  }
}
/**
 * 客户端命令 SNAPSHOT_REQUEST
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "SNAPSHOT_REQUESTCommand".
 */
export interface SNAPSHOT_REQUESTCommand {
  protocolVersion: '1.0'
  type: 'SNAPSHOT_REQUEST'
  requestId: Uuid
  roomId: Uuid
  /**
   * 请求本人快照
   */
  payload: {}
}
/**
 * 客户端命令 PING
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "PINGCommand".
 */
export interface PINGCommand {
  protocolVersion: '1.0'
  type: 'PING'
  requestId: Uuid
  /**
   * 心跳
   */
  payload: {
    clientTime: Timestamp
  }
}
/**
 * 服务端事件 CONNECTION_READY
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "CONNECTION_READYEvent".
 */
export interface CONNECTION_READYEvent {
  protocolVersion: '1.0'
  type: 'CONNECTION_READY'
  requestId: Uuid | null
  roomId: Uuid | null
  stateVersion: Version | null
  serverTime: Timestamp
  /**
   * 连接建立
   */
  data: {
    userId: DbId
    currentRoomId: Uuid | null
  }
}
/**
 * 服务端事件 ROOM_SNAPSHOT
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ROOM_SNAPSHOTEvent".
 */
export interface ROOM_SNAPSHOTEvent {
  protocolVersion: '1.0'
  type: 'ROOM_SNAPSHOT'
  requestId: Uuid | null
  roomId: Uuid
  stateVersion: Version
  serverTime: Timestamp
  data: RoomSnapshot
}
/**
 * 服务端事件 ROOM_CLOSED
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ROOM_CLOSEDEvent".
 */
export interface ROOM_CLOSEDEvent {
  protocolVersion: '1.0'
  type: 'ROOM_CLOSED'
  requestId: Uuid | null
  roomId: Uuid
  stateVersion: Version | null
  serverTime: Timestamp
  /**
   * 房间关闭
   */
  data: {
    reason: 'EMPTY' | 'IDLE' | 'SERVER_SHUTDOWN'
  }
}
/**
 * 服务端事件 SESSION_EXPIRED
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "SESSION_EXPIREDEvent".
 */
export interface SESSION_EXPIREDEvent {
  protocolVersion: '1.0'
  type: 'SESSION_EXPIRED'
  requestId: Uuid | null
  roomId: Uuid | null
  stateVersion: Version | null
  serverTime: Timestamp
  /**
   * 会话失效
   */
  data: {
    code: 'UNAUTHENTICATED'
    message: string
  }
}
/**
 * 服务端事件 PONG
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "PONGEvent".
 */
export interface PONGEvent {
  protocolVersion: '1.0'
  type: 'PONG'
  requestId: Uuid
  roomId: Uuid | null
  stateVersion: Version | null
  serverTime: Timestamp
  /**
   * 心跳回复
   */
  data: {}
}
/**
 * 服务端事件 ERROR
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ERROREvent".
 */
export interface ERROREvent {
  protocolVersion: '1.0'
  type: 'ERROR'
  requestId: Uuid | null
  roomId: Uuid | null
  stateVersion: Version | null
  serverTime: Timestamp
  /**
   * 协议级失败
   */
  data: {
    code: ErrorCode
    message: string
    traceId: string
  }
}
/**
 * 定向离房终态；可在房间删除后重放给原申请账户
 *
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "ROOM_LEFTEvent".
 */
export interface ROOM_LEFTEvent {
  protocolVersion: '1.0'
  type: 'ROOM_LEFT'
  requestId: Uuid
  roomId: Uuid
  stateVersion: Version
  serverTime: Timestamp
  /**
   * 只解除接收者自己的房间绑定
   */
  data: {
    reason: 'VOLUNTARY' | 'SURRENDER_COMPLETE' | 'MATCHMAKING_CANCELLED'
    releasedSeat: Seat
  }
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DemoSessionRequest".
 */
export interface DemoSessionRequest {
  nickname: string
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DemoCreateRoomRequest".
 */
export interface DemoCreateRoomRequest {
  name: string
  mode: Mode
  tableCapacity: 2
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DemoSession".
 */
export interface DemoSession {
  userId: DbId
  nickname: string
  currentRoomId: Uuid | null
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DemoCapabilities".
 */
export interface DemoCapabilities {
  scope: 'LOCAL_DEMO'
  /**
   * @minItems 1
   * @maxItems 1
   */
  supportedTableCapacities: 2[]
  /**
   * @minItems 2
   * @maxItems 2
   */
  supportedModes: Mode[]
  persistence: false
  accounts: false
  protocolVersion: '1.0'
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DemoSessionResponse".
 */
export interface DemoSessionResponse {
  code: 'OK'
  message: string
  data: DemoSession
  traceId: string
}
/**
 * This interface was referenced by `ContractBundle`'s JSON-Schema
 * via the `definition` "DemoCapabilitiesResponse".
 */
export interface DemoCapabilitiesResponse {
  code: 'OK'
  message: string
  data: DemoCapabilities
  traceId: string
}
