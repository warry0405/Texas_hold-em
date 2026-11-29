# 2026-11-29 接手检查记录

对象：同学交付的 `人工智能课程设计.rar` 解出的工程（当前工作区 `E:\Texas_hold'em`）。
目的：确认"已经完成的部分"是否真实可运行，并核对与课程题目三（计算机博弈在线平台）的距离。
本轮只做检查，没有修改业务代码。

## 1. 环境

- JDK 17.0.15（`D:\jdk\jdk-17.0.15+6`）、Maven 3.9.9、Node 24.18.1 / npm 11.16.0
- 工程不是 Git 仓库（无 `.git`），交付包里含 `node_modules`、`backend/target`、`.cache`（压缩包 149MB）
- 本机 8080 被另一工程 `E:\RAG-agent\backend\target\aiknowledge-0.1.0.jar` 占用，因此端到端检查临时起在 8081，未改动 8080 的进程

## 2. 后端

命令：`cd backend; mvn -B test`

结果：7 个测试类、32 个测试全部通过（surefire-reports）：

| 测试类 | 数量 |
| --- | --- |
| GameEngineTest | 12 |
| DemoRoomServiceTest | 7 |
| BasicMcPolicyTest | 4 |
| DemoHttpTest | 3 |
| DemoViewTest | 3 |
| HandEvaluatorTest | 2 |
| SeatRingTest | 1 |

其中 `GameEngineTest.thousandRandomLegalHandsKeepChipsAndCardsValid` 用固定种子跑了 1000 手随机合法动作，逐手校验筹码守恒（`sum(stack)+potTotal=2000`）与牌不重复。

## 3. 前端

命令：`npm run typecheck` / `npm run test:unit` / `npm run build`

结果：类型检查通过；4 个测试文件共 20 个测试通过；`vite build` 成功（dist/index.html + 312KB JS）。

## 4. 端到端（真实 HTTP + WebSocket）

用 `live-check.py`（本目录）在 8081 起真实服务，模拟试玩者：建会话 → 建人机房 → WS 连接 → 准备 → 开始 → 连续 3 手（每次快照断言筹码守恒）→ 读取 HTTP 快照。
控制台输出见 `live-check.txt`，本次为：3 手全部 SHOWDOWN 结算（其中一手底池 320，电脑赢），最终 HTTP 快照 `HAND_RESULT`，版本 30；观察到 12 次电脑思考中快照。

复现方式：

```powershell
java -jar backend\target\holdem-0.1.0.jar --server.port=8081
python output\verification\2026-11-29-review\live-check.py
```

## 5. 结论边界

- 试玩版（`/api/demo/v1`、`/ws/demo`）在双人 2 座、内存房间范围内真实可跑，规则与筹码守恒有测试与实跑证据。
- 正式 0.4 规格（`/api/v1`、`/ws/game`、MySQL、F01—F13、9 页面、6/8/9 人桌）**没有实现**；契约文件里的 `implementationStatus` 仍是 `PLANNED`。
- 本轮未跑浏览器页面（8080 被占用），UI 证据沿用 `output/verification/2026-10-18-*` 的截图；只是历史证据，不是本轮复验。
