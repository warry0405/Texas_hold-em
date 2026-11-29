# 2026-11-29 正式版 M4 实施记录

本轮补齐牌组模板（F07）：系统标准模板、个人模板增删改查、52 张校验，并让创建房间真正校验并使用选定模板。

## 完成内容

### 数据

- 迁移 `V2__deck_system_template.sql`：写入系统模板 `101`「标准52张」，卡牌顺序为完整 52 张标准牌，`owner_user_id` 为空表示只读系统模板。
- 使用既有 `deck_template` 表：软删除、版本号、所有者、卡牌顺序 JSON。

### 接口

| 方法/路径 | 行为 |
| --- | --- |
| `GET /api/v1/deck-templates` | 系统模板在前 + 本人模板，分页 |
| `POST /api/v1/deck-templates` | 新建个人模板，201，返回 id 与 version=1 |
| `GET /api/v1/deck-templates/{id}` | 模板详情含 `cardOrder`；他人模板不可见 |
| `PATCH /api/v1/deck-templates/{id}` | 改名/说明/顺序，必须带 `expectedVersion`，冲突返回 VERSION_CONFLICT |
| `DELETE /api/v1/deck-templates/{id}` | 软删除个人模板；系统模板返回 403 FORBIDDEN |

校验：名称 1—30 字符、说明 ≤200、`cardOrder` 必须正好 52 张、覆盖完整的 10×4 牌面且无重复；每用户最多 20 个有效个人模板（超出 TEMPLATE_LIMIT）。

### 房间集成

- 创建房间时会校验 `deckTemplateId` 存在且对当前用户可见，否则 404。
- 房间保存所选模板的初始顺序；比赛开场时写入 `game_match.deck_snapshot_json`（模板顺序只作为快照，实际发牌仍由服务端安全洗牌）。
- 旧测试清理逻辑改为只删除个人模板，保留系统模板。

## 验证

- `mvn test`：**39/39 通过，BUILD SUCCESS**（新增 `DeckHttpTest` 2 例），输出见 `backend-test.txt`。
- `DeckHttpTest` 覆盖：系统模板只读（列表/详情/改系统模板 403）、创建→列表 2 条→改名版本 2→旧版本 409→读取→删除→恢复 1 条且详情 404；非法牌组（51 张、重复、非法牌面）返回 DECK_INVALID；未登录访问返回 UNAUTHENTICATED。
- 原有房间/对局/历史测试全部继续通过，建房仍使用模板 101。

## 边界

- 模板顺序目前不改变洗牌结果，只作为房间/比赛的快照记录；"模板初始排列不等于实际发牌顺序"按设计保持。
- 前端尚未接入牌组页面。
