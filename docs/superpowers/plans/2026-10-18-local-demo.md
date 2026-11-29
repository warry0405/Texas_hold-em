# 本地双人试玩版 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement task-by-task. Steps use checkbox syntax.

**Goal:** 在本机实际运行Java17裁决、Vue交互的双人人机/真人试玩，交付可点击地址与真实验证证据。
**Architecture:** 纯Java规则核心+受限电脑策略；Spring Boot本地会话/房间/WS协调；Vue使用同版机器契约生成类型与校验，不自行结算。独立demo命名空间，无数据库/正式账户。
**Tech Stack:** JDK17/release17、Spring Boot3.5.16、Vue3+TS、Vite7、JUnit、Vue测试及浏览器验证；精确npm版本在package-lock固定。
**Spec:** [15-本地试玩版范围与接口](../../15-本地试玩版范围与接口.md)，并读取02/08/09/13及contracts。

## Global Constraints

JDK固定17；只启用容量2；不出现固定player1/player2核心结构；服务端唯一裁决；电脑不得接触完整牌序/对手底牌；私有状态不得返回或记录。正式0.4契约不冒充已全量实现。用户本轮要求实际运行，按计划在当前会话连续实现/验证。

## Review Focus

1. 短盲/不足跟注全下，退回未匹配筹码且总额守恒（Task1）。
2. 小盲跟齐后大盲仍可行动，CHECK不能跳过待跟款（Task1）。
3. 重复/过期动作不扣款，未知房间不泄露版本/底牌（Task2）。
4. 排队/晚到电脑结果与超时只能推进一次（Task2）。
5. 重载恢复、双标签替换与离房终态不清新绑定（Task3/4）。

## 文件与接口

- backend/pom.xml、.mvn/settings.xml：Java17 Spring Boot构建，依赖缓存位于工作区.cache/m2。
- backend/src/main/java/com/course/holdem/game/engine/{GameEngine,HandEvaluator,SeatRing}.java：规则；GameEngine提供不可变State、LegalActions、Result、BotObservation。
- backend/src/main/java/com/course/holdem/bot/BasicMcPolicy.java：只接受BotObservation，返回Decision。
- backend/src/main/java/com/course/holdem/demo/：DemoController、DemoRoomService、DemoWebSocketHandler、配置/投影/输入校验。
- frontend/：Vue应用、生成类型、HTTP/WS、牌桌与动作组件、纯视图测试；不改backend文件。
- scripts/start-demo.ps1、scripts/verify-demo.py；docs/contracts/demo.schema.json；output/verification/2026-10-18-demo/。

### Task1：纯Java规则与电脑

- [x] 先写JUnit：九类牌力/A2345/公牌最强；小盲CALL仍给大盲机会；非法动作原状态不变；短盲与超额退款；平局；1000手随机轨迹守恒；受限observation决定电脑动作。
- [x] 运行红测试，创建引擎/SeatRing/牌力模块与BASIC_MC策略；实现不依赖Spring/数据库。
- [x] 运行聚焦与全量测试，保存红/绿结果；只暴露不可变公开接口供Task2消费。

### Task2：本地会话、房间与WS

- [x] 按15先建机器demo请求Schema与服务测试，验证未实现/错误路径失败。
- [x] 实现HttpSession身份、本地Origin、两模式入座、按接收者脱敏、READY/START/GAME/SURRENDER/LEAVE及回执。
- [x] 实现服务端30s计时、5s下一手、电脑计算池/独立截止；同房间串行，实际WS回调不得发过期动作。
- [x] Maven verify；实际HTTP/WS按共享Schema验响应，不连接MySQL。

### Task3：Vue试玩页面

- [x] 从机器契约生成TS/消息校验；先写动作输入/快照合并/替换连接的行为测试并看到红。
- [x] 实现名字入口、真人/电脑建房、按码加入、清晰范围标记；设计自己的深绿色牌桌/筹码/卡牌/日志/动作区。
- [x] 前端不扣款/算赢家，读取legalActions和result；处理加载/错误/WS恢复/4001/离房。
- [x] 类型检查、测试、build实际执行；5173代理到8080。

### Task4：集成、复审与实际启动

- [x] 全套文档校验、Java verify、前端类型/测试/build及真实双会话HTTP/WS回归。
- [x] 启动本机后台服务（隐藏窗口）；打开浏览器试玩、截图并修复交互问题。
- [x] 独立代码复审，修复实质问题并重跑相关全套检查。
- [x] 更新README/范围/启动命令/证据记录；只声明有实际证据的能力，向用户交付运行地址。

## 执行结果

2026-10-18：Task1—4完成LOCAL_DEMO范围。Java32项、前端11项通过；真实协议47个HTTP/59条WS通过共享Schema；最终浏览器完成7次本人动作的SHOWDOWN手牌并离房返回入口。独立复审修复见验证目录。未实现正式账户/MySQL/多人/历史，也无性能达标声明。
