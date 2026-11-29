# RIVER / 河岸牌局前端

本地试玩界面，Vue 3 + TypeScript，Vite代理 `/api` 和 `/ws` 到 `127.0.0.1:8080`。只开放双人人机、双人真人私密房；没有正式账户、数据库或持久战绩。配套后端与整体启动步骤见项目根README。

```powershell
npm.cmd ci --offline=false --cache ../.cache/npm --registry https://registry.npmjs.org
npm.cmd run contracts:check
npm.cmd run typecheck
npm.cmd run test:unit
npm.cmd run build
npm.cmd run dev
```

开发地址为 `http://127.0.0.1:5173`。`dev`严格使用5173，不自动换端口；后端不可用时页面显示可重试错误，不伪造房间状态。

类型与运行时Schema由 `npm.cmd run contracts:generate` 从 `docs/contracts/{models,websocket,demo}.schema.json`生成，禁止手改生成物。生成器拒绝重复定义，合并本地引用；TS只放宽数组长度表达以免产生联合元组的不可用数组方法，原始条件、额外字段、数字边界、数组长度仍由Ajv2020与ajv-formats校验。`contracts:check`在独立临时目录重新生成并比对。

`src/stores/roomStore.ts`统一处理本人快照与入房代次；`src/ws`只有一条连接，4001停止自动重连；离房只由对应入房代次的ROOM_LEFT确认。筹码、底牌、行动权与结果来自服务端，前端不实现发牌、赢家计算或扣款。会话Cookie仅由浏览器发送，不保存在localStorage。

`verification.txt`保存实际执行的初始红测试、修复后的绿测试、契约比对与构建输出。浏览器双模式集成证据由主任务统一记录。
