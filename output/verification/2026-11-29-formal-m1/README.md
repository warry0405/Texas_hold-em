# 2026-11-29 正式版 M0/M1 实施记录

本轮把工程从"只有 LOCAL_DEMO"推进到"正式命名空间 + MySQL + 账号体系"：
M0 基础设施（数据库、正式 profile、局域网入口）与 M1 账号/资料。

## 完成内容

- 本地 MySQL 实例：数据目录 `.mysql/data`，监听 `127.0.0.1:3306`，库 `holdem_course`（测试库 `holdem_course_test`），应用账号 `holdem`，不触碰本机原有 MySQL 数据目录。
- Flyway 基线迁移 `V1__baseline.sql`：`app_user`、`deck_template`、`game_match`、`match_player`、`game_hand`、`hand_action`、`bot_decision`、`persistence_operation`。MySQL 9.2 上 Flyway 提示版本未验证但迁移执行成功。
- 新 profile `formal`：只装配正式组件；`demo` profile 保持原样并排除数据源自动配置。
- 正式 API（`/api/v1`）：
  - `GET /auth/csrf`、`POST /auth/register`（201）、`POST /auth/login`、`POST /auth/logout`
  - `GET /me`、`PATCH /me`
- 统一信封 `code/message/data/traceId`；`X-Trace-Id` 响应头；CSRF 校验（写请求必须带 `X-CSRF-TOKEN`）；BCrypt(10) 哈希；登录失败限速 10 次/5 分钟；登录后更换 Session ID 并轮换 CSRF token。
- 局域网入口：`server.address` 改为 `${HOLDEM_BIND_ADDRESS:0.0.0.0}`；Origin 白名单改为 `holdem.allowed-origins`（可用 `HOLDEM_ALLOWED_ORIGINS` 覆盖）；Vite 开发服务器改为监听 `0.0.0.0`。

## 验证

- 后端 `mvn -B test`：**34 个测试全部通过**（原有 demo 32 个 + 新增 `AuthHttpTest` 2 个）。
- 正式 profile 真实启动：Flyway 应用 V1，Tomcat 监听 `0.0.0.0:8080`；数据库表清单已核对。
- 端到端 HTTP 验证脚本 `auth-check.txt`：注册 201、重复用户名 409、缺 CSRF 403、错误密码 401、登录 200、`/me` 返回两模式统计、改名 200、登出 200、登出后 `/me` 401。中文昵称与错误消息按 UTF-8 正常返回。

## 边界

- 前端仍是演示单页，尚未接正式 API；`/api/v1` 目前只有账号与资料。
- 房间、匹配、对局落库、历史、牌组模板、正式 `/ws/game` 尚未实现。
- 演示 profile 的 32 个既有测试未改动且仍通过。
