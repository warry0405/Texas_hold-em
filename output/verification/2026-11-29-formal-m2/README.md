# 2026-11-29 正式版 M2 实施记录

本轮在正式命名空间上补齐大厅、房间、准备/开始与 `/ws/game` 实时对局，并接回现有引擎与电脑策略。
对局仍只在内存中运行，落库与历史是下一阶段。

## 完成内容

### HTTP（`/api/v1`）

| 方法/路径 | 行为 |
| --- | --- |
| `GET /rooms` | 公开等待中真人房列表，分页与容量过滤，按创建时间稳定排序 |
| `POST /rooms` | 创建房间（真人/人机、公开/私密），人机房自动补电脑并准备；返回 RoomJoinedData |
| `POST /rooms/join` | 6 位房间号加入，满房/已开始/人机房/已有房间分别拒绝 |
| `GET /rooms/{roomId}` | 仅房内成员可读的本人脱敏快照 |
| `POST /matchmaking` | 快速匹配：优先加入最早的公开等待房，否则新建公开房 |
| `DELETE /matchmaking` | 未开场时释放座位；已开场返回 MATCH_STARTED |

### WebSocket `/ws/game`

- 握手要求已登录 Session 且 Origin 在 `holdem.allowed-origins` 精确白名单内；
- 命令：`READY_MATCH`、`START_MATCH`、`GAME_ACTION`、`MATCH_SURRENDER`、`LEAVE_ROOM`、`SNAPSHOT_REQUEST`、`PING`；
- 事件：`CONNECTION_READY`、`COMMAND_ACK`、`ROOM_SNAPSHOT`、`ROOM_LEFT`、`ROOM_CLOSED`、`SESSION_EXPIRED`、`PONG`、`ERROR`；
- 房间串行处理；`expectedVersion` 防旧命令；同一 `requestId` 10 分钟内只执行一次；新连接替换旧连接（关闭码 4001）；
- 30 秒回合超时（能过则过、否则弃牌）、结算后 5 秒自动下一手、缺席时 60 秒重连窗口、空闲 10 分钟关房；
- 人机房电脑 500ms 最早行动、1500ms 总截止、300 样本/1000ms 预算，过期结果丢弃。

## 验证

- 后端 `mvn test`：**36/36 通过**，`BUILD SUCCESS`（原 demo 32 + 账号 2 + 房间 2），输出见 `backend-test.txt`。
- `RoomFlowTest` 覆盖真实双人链路：注册/登录 → 创建公开房 → 第二人按房间号加入 → 双方 WS 连接 → 双方准备 → 房主开始 → 连续两手（每次快照断言 `sum(stack)+potTotal=2000`）→ 离房收到 `ROOM_LEFT`。
- 同测试还覆盖：已占房不能再建、未登录 WS 握手被拒、人机房自动补电脑且电脑已准备。
- 另外用真实服务手动跑通人机房一整手：电脑在回合内行动 4 次，最终 HAND_RESULT 正常返回。

## 边界

- 比赛、手牌与动作**尚未写入 MySQL**；`game_match` 等表已建好但没有写入，历史/战绩接口仍是下一阶段。
- `deckTemplateId` 目前只做格式校验，尚未校验模板存在性（牌组模块未实现）。
- 只开放 2 人桌；6/8/9 人桌未启用。
- 前端仍是演示单页，尚未接入正式 `/api/v1` 与 `/ws/game`。
