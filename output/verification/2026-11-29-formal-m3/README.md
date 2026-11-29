# 2026-11-29 正式版 M3 实施记录

本轮把正式对局写入 MySQL，并开放历史与战绩查询；同时补齐规则、健康与能力声明接口。

## 完成内容

### 对局持久化

- 开场：写入 `game_match`（ACTIVE）与 `match_player`（座位、人/电脑、昵称与头像快照、初始 1000）。
- 每手开始：写入 `game_hand`（ACTIVE、手号、庄家位、开手筹码快照），并把数据库手牌 ID 作为快照里的 `handId`。
- 每手结算：更新 `game_hand`（COMPLETED、结束原因、公共牌、公开底牌、完整结果 JSON），并逐条写入 `hand_action`（序号、座位、轮次、动作、累计目标、投入、来源、时间、回合 ID）。
- 比赛结束：更新 `game_match`（COMPLETED/BUST、FORFEITED/SURRENDER 或 DISCONNECT、ABORTED）、`match_player`（结束筹码、`finish_rank`、淘汰时间）。
- 房间因闲置/全员离开关闭时，未结束的比赛标记 ABORTED/ALL_LEFT；服务重启时启动钩子把遗留 ACTIVE 比赛与手牌标记 ABORTED/SERVER_RESTART，不伪造续局。

### 查询接口

| 方法/路径 | 返回 |
| --- | --- |
| `GET /api/v1/history/matches` | 本人参与的对局分页（模式/容量可选过滤） |
| `GET /api/v1/history/matches/{matchId}` | 对局详情：摘要、全部参与者、每手摘要 |
| `GET /api/v1/history/hands/{handId}` | 单手详情：摘要、结果 JSON、动作时间线、电脑决策（当前为空） |
| `GET /api/v1/rules` | 规则章节 |
| `GET /api/v1/capabilities` | 当前真正启用的容量、模式、命令与电脑算法 |
| `GET /api/v1/health` | UP + 版本 |

只有对局参与者能读取自己的对局与手牌；非参与者返回 404，不泄露存在性。

### 战绩

`GET /api/v1/me` 的 `statsByMode` 现在由 `match_player` 聚合：只统计 COMPLETED/FORFEITED，胜场 +3 分，ABORTED 不计。

## 验证

- `mvn test`：**37/37 通过**，`BUILD SUCCESS`（原 36 + 新增历史断言与认输统计用例），输出见 `backend-test.txt`。
- `RoomFlowTest` 三例：
  1. 双人建房/加入/准备/开始/连打两手/离房，并验证历史列表、对局详情（2 名参与者、至少 1 手）、单手详情（结果与动作非空）；
  2. 未登录 WS 被拒、人机房自动补电脑并准备；
  3. 人机房开局后认输：历史显示 FORFEITED/SURRENDER，`/me` 人机场 played=1、losses=1、points=0。
- 真实服务启动后直接请求 `/health`、`/capabilities`、`/rules` 均 200 且内容正确。

## 边界

- 牌组模板（`deck_template`）仍只有表，没有接口与实际使用；`deckTemplateId` 只做格式校验。
- 电脑决策（`bot_decision`）尚未落库，单手详情的 `botDecisions` 固定为空数组。
- 尚未实现保存事务账本（`persistence_operation`）与 `PERSISTENCE_PENDING` 流程；当前采用"开局/结算时同步写入"。
- 前端仍是演示页面，未接入正式接口。
