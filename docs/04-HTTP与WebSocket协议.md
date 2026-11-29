# HTTP 与 WebSocket 协议

版本：0.4，评审稿。本文解释协议语义，精确结构见 [HTTP OpenAPI](contracts/openapi.json)、[WS Schema](contracts/websocket.schema.json)、[共享字段字典](contracts/字段字典.md)。逐项实现映射见 [接口追踪矩阵](07-接口追踪矩阵.md)。所有入口均未实现。

## 1. 通用约定

- HTTP 前缀 `/api/v1`，JSON UTF-8；WebSocket 路径 `/ws/game`。
- 数据库 ID 为十进制字符串；roomId、turnId、requestId 为 UUID 字符串；房间号为 6 位字符串。
- actionType、mode、status 等枚举使用本文的大写形式；卡牌编码见需求文档。
- 时间均为 UTC ISO 8601，包含毫秒与 Z；日期显示由前端转为 Asia/Shanghai。
- HTTP 成功 code=OK；业务失败用明确 code，HTTP 同时使用 400/401/403/404/409/429/503。
- 不返回数据库异常栈、密码哈希或 Session ID；traceId 仅用于排查日志。
- 普通 HTTP 请求不接受 playerId、winner、stack 等服务端裁决字段。

```json
{
  "code": "OK",
  "message": "成功",
  "data": {},
  "traceId": "示例追踪标识"
}
```

分页 data 为 `{items:[], page:1, pageSize:20, total:0}`。请求默认 page=1、pageSize=20，上限 100。

## 2. 登录与会话

先 GET `/auth/csrf`，返回 `{headerName:"X-CSRF-TOKEN",token:"..."}` 并建立匿名 Session。后续 POST/PATCH/DELETE 带该 header；浏览器同源携带 Cookie。注册后仍需登录。

登录请求使用 JSON DTO，经 Spring Security 认证流程建立 Session；登录成功后重新 GET csrf，再建立 WebSocket。退出成功清理用户态、关闭对局连接，并重新取得匿名 token。

WebSocket 握手校验 Session 和 Origin，不把长期密钥或 Session ID 放入 URL。会话退出/过期时连接失效，用户重新登录后可在仍有效的房间恢复座位。

Session的30min按HTTP访问计时，WS帧本身不续期；已登录AppShell每60s共用一次H05续期。会话失效通知E05后关闭4003；网络通知丢失时HTTP401/握手拒绝同样停止重连。完整流程见12第4节。

## 3. HTTP 接口表

以下路径均相对于 `/api/v1`。

| 方法与路径 | 输入 | 输出 data / 行为 |
| --- | --- | --- |
| GET /auth/csrf | 无，匿名可用 | headerName、token |
| POST /auth/register | username,password,nickname,avatarId | userId；HTTP 201 |
| POST /auth/login | username,password | userId,nickname,avatarId |
| POST /auth/logout | 空对象 | 空对象；使当前会话失效 |
| GET /me | 无 | userId,username,nickname,avatarId,statsByMode,currentRoomId |
| PATCH /me | nickname,avatarId | 更新后的基本资料，不能传积分 |
| GET /rooms | page,pageSize,tableCapacity可选 | RoomPage；roomId,roomCode,name,mode,seatsTaken,tableCapacity,phase |
| POST /rooms | name,mode,visibility,deckTemplateId,tableCapacity | RoomJoinedData：roomId,roomCode,mode,tableCapacity,phase；HTTP 201 |
| POST /rooms/join | roomCode | RoomJoinedData |
| GET /rooms/{roomId} | 本房参与者 | 本人 RoomSnapshot；非参与者不返回私有状态 |
| POST /matchmaking | tableCapacity | 加入相同容量最早有空位公开真人房，或创建标准模板公开房；返回 RoomJoinedData |
| DELETE /matchmaking | 空对象、必填UUID头X-Request-ID | 仅取消QUICK_MATCH未开场占座；无匹配/手动占座200无副作用；匹配已开场409；实际释放另发E08 |
| GET /deck-templates | page,pageSize | 系统默认模板和本人有效模板摘要 |
| POST /deck-templates | name,description,cardOrder | deckTemplateId,version；HTTP 201 |
| GET /deck-templates/{id} | 本人或系统模板 | 模板详情，cardOrder 为标准 52 张完整排列 |
| PATCH /deck-templates/{id} | name,description,cardOrder,expectedVersion | 新 version；版本冲突 409 |
| DELETE /deck-templates/{id} | expectedVersion 查询参数 | 软删除，不影响已创建房间快照；系统模板 403 |
| GET /history/matches | page,pageSize,mode和tableCapacity可选 | MatchPage：本人比赛摘要，opponents数组、winnerSeats数组、积分、时间 |
| GET /history/matches/{id} | 参与者 | 比赛详情与每手摘要；电脑统计可见，无隐藏底牌 |
| GET /history/hands/{id} | 参与者 | 公共动作、board、revealedHoles、结果；中止手明确缺失时间线 |
| GET /rules | 匿名可用 | ruleVersion、规则章节与牌型示例 |
| GET /health | 匿名可用 | 只返回 UP/DOWN 与应用版本，不暴露配置 |
| GET /capabilities | 匿名可用 | protocolVersion、实际已启用容量/模式/命令、startMinPlayers、规则版本与电脑算法 |

POST rooms 的 mode 取 HUMAN_VS_HUMAN/HUMAN_VS_BOT；visibility 取 PUBLIC/PRIVATE。人机房固定 PRIVATE。真人公开房可被快速匹配加入；PRIVATE 通过房间号加入。tableCapacity必填，协议枚举为2/6/8/9，首版只启用2，其他已定义容量返回409 CAPACITY_NOT_ENABLED；3等未定义值返回400 VALIDATION_ERROR。盲注/筹码固定，不接收客户端覆盖。

同一用户已有房间时拒绝创建/加入/匹配；GET me 可找回 currentRoomId。创建与加入遇到超时不能盲目重试，先 GET me 检查是否已成功，避免产生多个房间。

## 4. WebSocket 命令

有状态命令使用以下外壳，身份由连接确定。

```json
{
  "protocolVersion": "1.0",
  "type": "GAME_ACTION",
  "requestId": "f0000000-0000-4000-8000-000000000001",
  "roomId": "a0000000-0000-4000-8000-000000000001",
  "expectedVersion": 12,
  "handId": "101",
  "turnId": "b0000000-0000-4000-8000-000000000001",
  "payload": {"actionType": "RAISE", "raiseTo": 60}
}
```

| type | 必填字段和 payload | 作用 |
| --- | --- | --- |
| READY_MATCH | roomId,expectedVersion；{ready:boolean} | 设置下一场准备；比赛进行中拒绝 |
| START_MATCH | roomId,expectedVersion；{} | 房主在人数和准备满足后开始；不满足返回 NOT_HOST/NOT_READY |
| GAME_ACTION | roomId,expectedVersion,handId,turnId；{actionType,raiseTo?} | 六种游戏动作；金额约定见规则文档 |
| MATCH_SURRENDER | roomId,expectedVersion；{matchId} | 申请本场认输，不是当前手的普通 FOLD |
| LEAVE_ROOM | roomId,expectedVersion；{} | 未开场/结束后直接离房；手中转为认输及延后离房 |
| PERSISTENCE_RETRY | roomId,expectedVersion；{operationId} | 当前成员重试同一保存操作，开场/开手不需要不存在的handId |
| SNAPSHOT_REQUEST | roomId；{} | 返回本人快照，无需 expectedVersion，不修改状态 |
| PING | requestId；{clientTime} | 心跳，无需 roomId 或 expectedVersion |

所有命令带 protocolVersion和requestId。前六类有状态命令检查 expectedVersion；GAME_ACTION 还必须匹配 handId、turnId。READY_MATCH 对同一 ready 值可以成功但不增加版本。SNAPSHOT_REQUEST/PING不修改状态；成功分别回复ROOM_SNAPSHOT/PONG，不发送ACK，失败走ERROR；无权限时不返回版本/快照。保存命令的ACCEPTED只表示受理，提交后的结果另发快照，详见 [保存恢复与离房流程](11-保存恢复与离房流程.md)。

## 5. 服务端事件

| type | 核心字段 | 用途 |
| --- | --- | --- |
| CONNECTION_READY | data={userId,currentRoomId} | 连接成功，客户端据此请求快照 |
| COMMAND_ACK | data={status,code,message,acceptedVersion} | ACCEPTED/REJECTED，不能以动画代替确认 |
| ROOM_SNAPSHOT | data=RoomSnapshot | 当前用户完整脱敏状态；结算嵌在 data.result |
| ROOM_CLOSED | data={reason} | 关闭房间、释放前端绑定 |
| SESSION_EXPIRED | data={code,message} | 清理登录态并转登录页 |
| PONG | data={} | 对时与连接检测 |
| ERROR | data={code,message,traceId} | 消息无法解析、限流等协议错误 |
| ROOM_LEFT | data={reason,releasedSeat} | 定向释放终态，reason=VOLUNTARY/SURRENDER_COMPLETE/MATCHMAKING_CANCELLED；最后一种requestId来自H12头 |

每个服务端事件统一外壳：protocolVersion、type、requestId、roomId、stateVersion、serverTime、data，所有键必填，不适用的关联值为null；精确可空性按各事件Schema。ACK、PONG和ROOM_LEFT的requestId不能为空。ROOM_SNAPSHOT外层roomId/stateVersion必须与data一致。成功ACK的stateVersion和acceptedVersion都必须是真实版本。REJECTED的acceptedVersion恒为null；ROOM_NOT_FOUND/FORBIDDEN的stateVersion必须为null，roomId回显命令值且不附成员快照；本人旧回执内容冲突的REQUEST_ID_CONFLICT在失去成员身份时版本也可为null；其他拒绝带本人成员可读的真实版本，不能伪造0。

普通ACK外层stateVersion代表发送时当前版本，data.acceptedVersion代表原命令受理版本，两者可不同。终态离房重发保留原ACK与原ROOM_LEFT的历史版本，不查询已删除的房间。ACK不能直接当作牌局快照；收到旧ACK不得撤销已确认的离房终态。

常规成员动作成功先返回ACK再发送快照；直接离房为ACK+ROOM_LEFT，不给已离房者发送selfSeat快照；延后离房先ACK+快照，保存完成后再ROOM_LEFT。前端处理乱序/丢失：仍为成员可请求快照，已离房可用原requestId重发取得终态回执。ROOM_LEFT按原requestId关联本地入房代次，只清理原代次；同房重新加入也不受旧回执影响，缺上下文先GET /me核对。快照只接受较新版本，初次/重连可用同版本替换展示而不重复结算动画；已解除绑定的旧房快照不得把用户重新拉回。

## 6. RoomSnapshot 字段

| 字段 | 类型 / 语义 |
| --- | --- |
| roomId,roomCode,name,mode | 房间标识、展示信息 |
| tableCapacity,startMinPlayers,hostSeat,canStartMatch | 容量、开场最小人数、房主座位和当前用户开始权限；首版容量2 |
| phase | WAITING_PLAYERS、WAITING_READY、IN_HAND、HAND_RESULT、WAITING_RECONNECT、MATCH_RESULT、PERSISTENCE_PENDING |
| stateVersion,serverTime | 版本、服务端时间 |
| matchId,handId,handNo | 无比赛/手时为 null；handNo 为场内序号 |
| matchInitialTotal,cashOutTotal | 开场总筹码、已退出筹码总账；首版退出后不继续比赛，cashOutTotal=0 |
| selfSeat | 当前连接账户真实座位索引，0到tableCapacity-1 |
| seats | SeatView或null数组，长度等于tableCapacity，索引即真实seat |
| street | PREFLOP/FLOP/TURN/RIVER/SHOWDOWN，未进行时 null |
| buttonSeat,smallBlindSeat,bigBlindSeat,actorSeat,turnId | 位置和行动信息，无待行动时 actorSeat/turnId 为 null |
| actionDeadlineAt,nextHandAt,reconnectDeadlineAt | 相应阶段才有值，其余 null |
| board,potTotal,currentBet,lastFullRaiseSize | 已公开牌与下注信息 |
| actions,actionLogStartSeq,actionLogTruncated | 当前手最近200条ActionView；seq连续升序，空列表startSeq=1，截断时startSeq>1且标记true |
| pendingPersistence | 仅PERSISTENCE_PENDING非空；operationId/kind/目标ID/次数/是否正在保存/下次重试/错误，见共享模型 |
| legalActions | 仅本人当前可执行的动作与额度 |
| surrenderSeats,leaveAfterHandSeats | 申请者数组，无申请为[]；首版认输至多一项 |
| botThinkingSeats | 正在计算的电脑座位数组；双人至多一项 |
| result | 未结算为 null；结算保存成功后包含本手结果与可见牌 |
| matchResult | 本场胜负、结束原因与积分，未结束为 null |

SeatView：`seat,participantType,userId,nickname,avatarId,connected,ready,inHand,participantStatus,stack,streetBet,totalContribution,folded,allIn,holeCards`。BOT userId=null、connected=true；真人 userId 可见，不接受客户端据此声明身份。participantStatus区分WAITING/ACTIVE/ELIMINATED/SURRENDERED，inHand区分是否参与当手，避免以后把已淘汰座位误当空位。

holeCards 可见策略：本人在手中有自己的两张牌；对手手中为 null；摊牌后双方公开；弃牌结束时不公开对手底牌，自己当手牌仍可暂时显示。历史不持久化未公开底牌，因此历史中的本人弃牌底牌也可能为 null。

legalActions：`types:ActionType[],callCost:number,minBetTo:number|null,minRaiseTo:number|null,maxRaiseTo:number|null`。不是本人回合时 types=[]，所有金额限制为 null，callCost=0。前端不靠猜测 currentBet 自行决定加注权。

手局示例：双方初始 1000，座 0 为小盲，刚扣 10/20。potTotal=30；座 0 stack=990、streetBet=10，座 1 stack=980、streetBet=20；actorSeat=0，callCost=10、minRaiseTo=40、maxRaiseTo=1000。

HandResult固定为handId、handNo、endReason、board、revealedHoles、pots、seatResults；每个PotResult含potIndex、capContribution、amount、eligibleSeats、winnerSeats、awards。MatchResult使用winnerSeats和standings，不使用单一winner/loser对象。筹码账本字段详见字段字典。首版历史中currentStack为最终保留额、cashOutStack=0，多人退出总账按扩展规则启用。

ActionView为seq、turnId、seat、street、actionType、raiseTo、chipsPaid、source、createdAt。每次被接受的真人、电脑、超时/认输自动动作只追加一条；source分别为HUMAN/BOT/TIMEOUT/SURRENDER_AUTO。手内seq从1递增、turnId唯一；盲注只反映在投入字段，不能编成CALL。换手/清场日志清空，结算与保存暂停保留当前手公开日志；截断只影响快照窗口，内存待保存缓冲和已提交历史保留完整动作。HTTP H10和WS E03使用同一个接收者投影；重连直接替换窗口，按handId+seq去重，不靠筹码差猜动作。超过窗口时页面显示“仅展示最近200条，本手较早记录请在保存后查看历史”。

## 7. 版本、重复请求与恢复

处理顺序：校验会话、消息结构和限流 -> 按本人userId+roomId+requestId查回执及内容冲突 -> 未命中再校验所属房间 -> 检查截止时间及阶段 -> 检查expectedVersion/handId/turnId或operationId -> 校验业务 -> 执行 -> ACK/快照或离房终态。详细生命周期见 [保存恢复与离房流程](11-保存恢复与离房流程.md)。

- 回执按userId+roomId+requestId存于房间外的账户级内存缓存，普通终态保留10min；未完成离房条目保留到完成后再计10min。本人同ID同内容重发只返回既有结果：仍为成员则原ACK+当前本人快照，离房完成则原ACK+ROOM_LEFT，不再查已删除房间或要求selfSeat。
- 同 ID 不同内容返回 REQUEST_ID_CONFLICT；缓存之外的旧游戏动作仍通过 handId/turnId/版本拒绝。
- 版本过旧返回 STALE_VERSION 并附发最新快照；前端不能自动把旧下注换成新版本重发，须让用户重新确认。
- 客户端没有收到 ACK，可用原 requestId 原内容重试；不得为同一次点击生成多个 requestId。
- 快照和历史 API 不能在多人模式间串房；断线后先重新握手，再请求本人所在房间。
- 重连间隔 1/2/4/8s 后固定 8s，加入少量随机抖动；页面常驻“重连中”，收到有效快照才启用操作。
- 30s 未恢复时提供“重新登录/返回大厅”入口；不将其当作服务端已判输。

4001连接被替换时旧页停止自动重连、保留登录/快照只读，用户主动接管才重连；4003/401会话失效则先重新登录。上述退避仅适用普通网络断开，避免双标签互相自动接管。

## 8. 错误码

| code | 场景与前端行为 |
| --- | --- |
| VALIDATION_ERROR | 格式/金额不合要求，定位输入项 |
| UNAUTHENTICATED / CSRF_INVALID | 重新登录或刷新 token，禁止盲目重发下注 |
| FORBIDDEN | 无资源权限，不展示其他用户数据 |
| ROOM_NOT_FOUND / ROOM_FULL | 刷新列表并提示 |
| ALREADY_IN_ROOM | 提供返回现有房间入口 |
| MATCH_STARTED | 不能取消匹配/修改准备，转对局页 |
| NOT_HOST / NOT_READY | 不是房主或准备条件不足；更新快照，提示对应条件 |
| CAPACITY_NOT_ENABLED | 已定义但尚未启用的容量；前端重新查询capabilities刷新可选项，错误data仍为null |
| NOT_YOUR_TURN / TURN_EXPIRED | 禁止本次操作，刷新快照 |
| STALE_VERSION / HAND_MISMATCH | 丢弃旧意图，刷新快照 |
| ILLEGAL_ACTION / INVALID_RAISE | 显示服务端解释与当前合法额度 |
| REQUEST_ID_CONFLICT | 记录客户端协议错误，不重复发送 |
| DECK_INVALID / VERSION_CONFLICT | 提示模板不完整或编辑冲突 |
| MATCH_END_PENDING | 已有认输申请，保持当前手展示 |
| PERSISTENCE_UNAVAILABLE | 停止对局输入，显示保存暂停与重试入口 |
| PERSISTENCE_OPERATION_MISMATCH | 待保存操作已变更或不存在，刷新快照；不能替换operationId自动重试 |
| RATE_LIMITED / MESSAGE_TOO_LARGE | 提示操作过快/消息超限，不改变对局 |
| USERNAME_EXISTS / INVALID_CREDENTIALS | 用户名重复或登录凭证错误，定位注册/登录表单 |
| RESOURCE_NOT_FOUND / TEMPLATE_LIMIT | 资源不存在或模板达到20个上限，刷新列表并提示 |
| INVALID_MESSAGE / INTERNAL_ERROR | 非法消息或内部失败，保留traceId，不暴露堆栈 |

所有面向玩家的 message 为中文，前端控制流程使用 code，不解析 message 文本。

## 9. 契约执行规则

HTTP完整成功/失败状态码和错误枚举以每个OpenAPI操作为准，不把本节错误总表理解成所有接口都返回全部错误。WS业务拒绝走COMMAND_ACK，不能解析的外壳/超限帧走ERROR。HTTP有状态操作与相应WS命令不提供第二条重复业务入口。

H12只取消快速匹配的未开场分配，W05用于普通离房；它们复用座位释放服务，但资格/幂等入口不同，不能借H12在比赛中认输。H12的HTTP回执键、X-Request-ID重发与no-op处理见 [实现规格第7节](12-完整功能与前后端实现规格.md)。带Schema的body/路径/查询/头校验失败均有400 VALIDATION_ERROR；H03凭证格式正确但不匹配才401。认证/CSRF先于业务参数校验。

所有字段字典、示例、前后端计划方法与契约用例均可按Hxx/Wxx/Exx追踪。服务端接口测试用同一契约验证实际响应，前端使用同一类型；仅验证文档JSON不等于实现完成。
