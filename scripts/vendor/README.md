# OpenAPI官方结构Schema

文件openapi-3.1-2025-09-15.schema.json原样获取自 [OpenAPI Initiative](https://spec.openapis.org/oas/3.1/schema/2025-09-15)，获取日期2026-10-17，SHA-256由标准校验报告记录。规范/Schema来源为OpenAPI Initiative；项目不声称原创。

该官方Schema用于OpenAPI 3.1文档结构，刻意不校验Schema Object内部。scripts/validate_standard_contracts.py因此另用Draft 2020-12检查共享/WS/HTTP Schema与正反例。它不等于运行openapi-spec-validator，也不证明实现的权限、事务和游戏语义正确。

更新时保留来源日期，核对官方内容、摘要与回归；不静默从网络加载未知版本。离线校验不需要网络或产品依赖。
