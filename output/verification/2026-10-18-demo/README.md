# LOCAL_DEMO 运行验证

日期：2026-10-18。此次用户明确要求实际运行，业务工程首次建立；正式产品0.4仍未全部实现。

## 可复核证据

- `final-java-verify.txt`：JDK17、release17，正常 `mvn clean verify` 全量构建及测试；不是仅跳过主编译的聚焦结果。
- `frontend-final.txt`：契约生成比对、vue-tsc、Vitest及生产构建。
- `doc-validation.txt`、`doc-tests.txt`、`standard-contracts.txt`：文档/17个校验器回归/225契约正反例；新增demo OpenAPI6操作及Schema按标准校验。
- `live-contracts.txt`：真实8080服务，两独立会话真人全下摊牌、人机决策与结算、离房、筹码守恒；每条读取的HTTP响应和WS事件按共享Schema校验。
- `table-final.png`、`bot-result-final.png`、`lobby-final.png`：最终版本浏览器实际Vue牌桌、完整人机摊牌结算与离房返回入口；没有指定牌或前端结算。最终手牌实测7次本人UI动作，SHOWDOWN后总筹码2000。
- `engine-commands.txt`、`engine-green.txt`：规则与电脑红绿过程，含1000手随机合法轨迹；早期服务未齐时的纯Java聚焦不代替最终正常构建。
- `service-boundary-tests.txt`：可控时钟的30秒超时、5秒换手、60秒重连、终态重放与连接替换。
- `view-all-in-*`、`leave-cash-out-*`及 `frontend/verification.txt`：审查发现的全下状态、离席筹码、刷新后离房确认问题均有失败→修复→成功记录。

## 试玩操作

启动/停止命令见项目README与 `scripts/start-demo.ps1`、`scripts/stop-demo.ps1`。访问 http://127.0.0.1:5173 ，取昵称→与电脑切磋→准备→开始；真人模式用另一浏览器/隐私窗口加入6位房间号。只读牌局快照/服务器事件决定筹码与结果。

## 证据边界

实际启用双人真人/人机，内存房间、虚拟筹码、本机5173/8080。尚无正式账户、MySQL、模板/历史/匹配管理、服务重启恢复、6/8/9人桌或性能达标证据。原正式接口并未冒充已实现，试玩走独立 `/api/demo/v1` 和 `/ws/demo`。

日志不保存Cookie、Session ID、原始私有WS帧或完整牌序；截图只显示当时允许本人看到的牌。构建日志中的中文可能受Windows终端编码影响，断言结果和XML测试报告可交叉核对。

最终汇总：Java32项、前端11项全部成功；正常Java17 clean verify/前端build成功；文档17项回归与225正反例成功，校验issues为空；最终真实协议采样47个HTTP响应、59条WS事件全部有效。独立复审后的上述问题已复核修复。启动脚本实际成功并记录 `start-script.txt`，服务仅监听本机地址。

重启命令另用Windows自带PowerShell实测，`stop-script.txt`确认停止本任务进程，`start-windows-powershell.txt`确认重新启动；最终5173→8080健康请求200。修复了PowerShell7 JSON自动日期解析造成的进程启动时刻字符串比较误判，使用精确UTC ticks与可执行路径共同校验。
