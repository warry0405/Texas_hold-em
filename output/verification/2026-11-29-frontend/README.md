# 2026-11-29 正式前端验收记录

本轮把浏览器界面从本地试玩页重建为正式版单页应用（Vue Router），接 `/api/v1` 与 `/ws/game`，
并完成单人对电脑、双浏览器双人联机的真实走查。

## 实现

- 路由：`/login`、`/register`、`/lobby`、`/rooms/:roomId`、`/me`、`/history`、`/rules`、`/decks`。
- 会话：启动时 `GET /me` 判断登录；写请求自动获取并携带 `X-CSRF-TOKEN`，遇到 `CSRF_INVALID` 自动换 token 重试一次。
- 大厅：公开房列表、6 位房间号加入、快速匹配、创建房间（可选系统/个人牌组模板）。
- 牌桌：通过 `/ws/game` 接收快照；准备/开始、弃牌/过牌/跟注/下注/加注/全下、加注滑块与“最低/½池/1池”快捷额度、30 秒倒计时、上一手回看、认输与离房；连接被替换（4001）与会话过期（4003）分别提示。
- 资料：昵称/头像修改、真人与人机战绩。
- 历史：对局列表、对局详情、单手结果与动作时间线。
- 规则与牌组：读取规则章节；系统模板只读，个人模板可新建/编辑/软删除，卡牌顺序以 52 张文本编辑。

## 验证

### 静态检查

- `npm run typecheck`：通过。
- `npm run test:unit`：既有 20 个测试全部通过。
- `npm run build`：成功（约 134KB JS / 36KB CSS）。

### 浏览器走查（Playwright + 本机 Chrome，无头）

脚本：`frontend/ui-check.mjs`（单人 + 人机）、`frontend/ui-two.mjs`（两个独立浏览器上下文）。

单人流程（截图 01—11）：注册并自动登录 → 大厅 → 创建人机房 → 准备 → 开始 → 连续过牌/跟注到结算 →
历史列表/对局详情/单手详情 → 牌组页 → 资料页 → 规则页。

双人流程（截图 12—13）：两个独立浏览器上下文分别注册“联机甲/联机乙”，甲建私密房（房间号 762247），
乙按房间号加入，双方准备、房主开始，双方各自点击过牌/跟注完成一手；两边看到的公共牌、筹码与结果一致，
控制台无错误。说明同一后端、同一房间下的双人实时对局在浏览器层可用。

| 文件 | 内容 |
| --- | --- |
| `01-login.png`、`02-register.png` | 登录/注册 |
| `03-lobby.png` | 大厅（空列表、建房表单） |
| `04-table-waiting.png` | 人机房等待准备 |
| `05-table-playing.png` | 人机对局结算与回看 |
| `06-history.png`、`07-history-detail.png`、`08-history-hand.png` | 历史列表、对局、单手动作 |
| `09-decks.png` | 牌组模板 |
| `10-profile.png` | 资料与战绩 |
| `11-rules.png` | 规则 |
| `12-two-player-a.png`、`13-two-player-b.png` | 两个浏览器上下文同桌对局 |

## 运行方式

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-local-db.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\start-formal.ps1
# 浏览器打开 http://127.0.0.1:5173
powershell -ExecutionPolicy Bypass -File .\scripts\stop-formal.ps1
```

启动脚本已实测：先探测/启动 MySQL，构建后端，启动 formal 后端与 Vite，`/api/v1/health` 返回 UP 后提示地址；
`stop-formal.ps1` 依据 `output/formal-runtime/processes.json` 停止两个进程。

## 边界

- 双人验收是同一台电脑上的两个独立浏览器上下文（各自 Cookie/会话），未在两台物理电脑上重复；局域网步骤见 docs/16，需在主机配置 `HOLDEM_ALLOWED_ORIGINS` 并在防火墙放行 5173/8080。
- 牌桌结算时底池已派发，界面显示底池 0，具体分配看下方“本手结算”面板。
- 历史中可能出现 `ACTIVE` 手（正在进行的对局），只展示摘要，不泄露未公开底牌。
- 牌组顺序编辑是文本方式（52 张空格分隔），未做拖拽排序。
- 旧的 demo 前端组件仍保留在源码中供既有单测使用，但浏览器入口已是正式版。
