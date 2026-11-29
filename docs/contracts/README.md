# 接口机器契约

版本：0.4（评审稿），WS protocolVersion=1.0。这里定义的是拟实现接口，不是已上线服务。

| 文件 | 用途 |
| --- | --- |
| [models.schema.json](models.schema.json) | 唯一共享字段、必填性、枚举与数据类型 |
| [字段字典](字段字典.md) | 共享模型的可阅读展开 |
| [openapi.json](openapi.json) | 23个HTTP操作、operationId、参数、请求、成功/失败、权限与示例 |
| [websocket.schema.json](websocket.schema.json) | 8种客户端命令、8种服务端事件；oneOf分支禁止混用字段 |
| [traceability.json](traceability.json) | 需求、页面、前后端方法、模型、示例和计划测试ID |
| [examples.json](examples.json) | 正反例及跨字段语义样例；其中语义例验证跨字段约束 |
| [frontend-map.json](frontend-map.json) | 9路由+全局模块、F01—F13、两端模块、接口引用与UI验收计划；生成14覆盖表 |

## 约束层次

结构通过共享Schema定义；跨字段条件（seats长度等于容量、已公开牌的可见性、筹码守恒、只启用已验收容量等）由服务端和语义测试共同保证。容量枚举2/6/8/9不等于当前已经支持全部容量；V1 capabilities示例只返回[2]。

正式产品HTTP请求先获得Session/CSRF，所有修改带X-CSRF-TOKEN。私有读取需要已认证Session；公开读取见OpenAPI security空数组。WebSocket使用同源Session和Origin校验。

LOCAL_DEMO 为单独阶段，见 [15](../15-本地试玩版范围与接口.md)、[demo.openapi.json](demo.openapi.json) 和 [demo.schema.json](demo.schema.json)：本地匿名HttpSession、修改/WS精确本地Origin校验；不复用正式账户接口。快照与WS结构复用0.4共享契约，TS与运行时Schema由 `frontend/scripts/generate-contracts.mjs` 生成。真实运行校验用 `scripts/verify-demo.py`（文档Python环境需jsonschema与websockets），结果保存在本轮验证目录。

## 校验

运行项目根目录的 `scripts/validate_docs.py`（Python3标准库即可）。它检查本项目采用的Schema关键字、引用、正反例、OpenAPI必要结构、追踪与跨字段约束；它不取代完整OpenAPI官方规范校验器，也不证明服务端或前端已经实现。

校验器回归：`python -m unittest discover -s scripts -p "test_*.py" -v`。文档Python环境具备jsonschema>=4.18时加跑 `python scripts/validate_standard_contracts.py`，使用本地保存的OpenAPI官方结构Schema与Draft 2020-12检查模型、HTTP Schema与正反例，并验证null标签反例确实被拒绝。官方结构Schema不校验Schema Object内部，因此脚本另验这些Schema；它不是openapi-spec-validator，也不证明业务权限/事务正确。官方源与边界见 [校验Schema来源](../../scripts/vendor/README.md)。实施CI还必须执行实际接口和业务测试。

修改共享模型、traceability或frontend-map后，先运行 `python scripts/generate_contract_docs.py` 自动生成字段字典、接口矩阵与14页面覆盖表，再运行校验脚本。校验会比较实际文档与生成结果，防止出现源模型改了但文档未改的情况。Markdown协议、示例与测试仍须同步，前后端都使用同一版本。所有示例为合成数据，不是实测结果。

