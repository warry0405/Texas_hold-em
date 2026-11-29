# SDD ledger — plan: docs/superpowers/plans/2026-10-18-local-demo.md

Ruling: 用户要求“先帮我跑一版看看”视为明确启动实现，连续执行本地试玩阶段；正式产品0.4仍未完成，demo独立命名空间见15。
Ruling: 当前目录不是Git仓库、没有现有业务代码；原地新增backend/frontend并保留文档，不创建无源可用的Git worktree，不伪造提交。Git初始化不阻塞实际试玩。
Ruling: 工作区内缓存依赖，避免改动用户全局Maven/npm配置；不启动/修改已有MySQL。

| 任务/依赖 | 产物与消费 | 预检 |
| --- | --- | --- |
| Task1 | Engine.State/LegalActions/Result/Observation供Task2 | 仅规则核心，无Spring依赖 |
| Task2 | 15规定的HTTP/WS和共享快照供Task3 | 通过demo命名空间隔离正式尚未实现功能 |
| Task3 | 只改frontend，通过契约消费Task2 | 与Task1文件互不覆盖 |
| Task4 | 消费全部结果，浏览器+真实双会话测试 | 无发布/合并/数据库副作用 |

Task1—4闭环：正常Java17 clean verify 32/0/0；前端11/0及契约、类型/build成功；文档17/0+225fixtures issues=[]；live47HTTP/59WS成功；最终浏览器真实SHOWDOWN、筹码2000、离房回入口。

Review：独立复审发现未知离房终态、ALL_IN淘汰投影；修复并红绿测试。另修正join已删除房间竞态与离席cashOutTotal守恒；已针对性测试并全量重建。复审未发现新严重问题。

Runtime：scripts/start-demo.ps1 -SkipBuild -NoBrowser实跑成功，processes.json存准确PID/可执行路径/启动时刻，不伪造Git记录。启动健康请求受本机代理影响后改为仅本地直连，未更改全局代理。
