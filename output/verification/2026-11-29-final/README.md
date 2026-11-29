# 2026-11-29 交付前完整验证

本轮是交付前的完整检查：干净构建、全部测试、前端契约/类型/测试/构建、启动脚本与健康检查。

## 结果

| 检查 | 命令 | 结果 |
| --- | --- | --- |
| 后端干净构建 + 测试 | `cd backend; mvn -B clean verify` | **39/39 通过，BUILD SUCCESS**，见 `backend-verify.txt` |
| 前端契约生成比对 | `npm run contracts:check` | `Generated contracts match source schemas.` |
| 前端类型检查 | `npm run typecheck` | 通过 |
| 前端单元测试 | `npm run test:unit` | 20/20 通过 |
| 前端构建 | `npm run build` | 成功（约 134KB JS / 36KB CSS） |
| 启动脚本 | `scripts\start-formal.ps1 -SkipBuild -NoBrowser` | 成功启动 MySQL 检查、后端 formal、Vite，健康检查 `UP` |
| 停止脚本 | `scripts\stop-formal.ps1` | 成功停止两个进程 |

前端检查输出：`frontend-verify.txt`。

## 可交付内容索引

- 代码：`backend/`（Java 17 / Spring Boot / MyBatis / Flyway）、`frontend/`（Vue 3 / TypeScript / Vue Router / Vite）
- 数据库：项目本地 MySQL 实例（`.mysql/`，库 `holdem_course`），Flyway 迁移 `V1`（基线）、`V2`（系统牌组模板 101）
- 文档：[README](../../README.md)、[正式版运行与局域网联机](../../docs/16-正式版运行与局域网联机.md)、[电脑策略实验](../../docs/17-电脑策略实验.md)、[课程设计报告](../../docs/18-课程设计报告.md)
- 报告成品：[课程设计报告.docx](../report/课程设计报告.docx)（占位封面，需替换学校模板）
- 运行脚本：`scripts/start-local-db.ps1`、`scripts/start-formal.ps1`、`scripts/stop-formal.ps1`、`scripts/run-bot-experiment.ps1`
- 截图：`output/verification/2026-11-29-frontend/`（登录、注册、大厅、等待、对局结算、历史、牌组、资料、规则、双人联机）
- 实验数据与图表：`output/experiment/`、`output/verification/2026-11-29-experiment/`

## 功能覆盖（按课程要求）

注册/登录/退出、个人资料与两类积分、房间创建/房间号加入/快速匹配、准备与开始、双人完整对局与电脑对手、认输/超时/断线重连、历史与单手详情、规则页、牌组模板管理、MySQL 持久化、局域网双机联机配置，均已实现并有测试或运行证据。

## 已知边界

- 只开放 2 人桌；6/8/9 人桌未实现（引擎与协议需扩展）。
- F13 的保存事务账本（`persistence_operation`）与 `PERSISTENCE_PENDING` 流程未实现，当前是开局/结算同步写库 + 启动中止遗留对局。
- `bot_decision` 表未写入，单手详情的 `botDecisions` 为空；电脑决策的样本/耗时已在实验程序中统计。
- 双人浏览器验收是同一台电脑上的两个独立会话；未在两台物理电脑上重复，局域网步骤与注意事项见 docs/16。
- 未做正式性能压测（并发房间、p95 延迟）。
- 报告封面为占位，提交前需替换学校模板并填写个人信息。
