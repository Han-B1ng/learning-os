---
id: ARCHITECTURE-EXTENSIBILITY
status: CONFIRMED
scope: architecture
read_when: ["architecture-evolution","future-clients"]
requires: ["ARCHITECTURE-MODULES","ARCHITECTURE-FRONTEND"]
decisions: ["DEC-015","DEC-018","DEC-026","DEC-027"]
---

# 架构演进边界

## 演进原则

模块解耦，持久业务事实保存在 PostgreSQL。客户端计算承担布局和交互，服务端执行业务校验、授权、幂等与并发控制。单实例可维持临时 SSE 连接，横向扩展需单独评估事件分发。接口和适配器分离，未来入口共享 Java Service。

当前以明确需求驱动扩展。暂缓 Redis、Kafka、Nacos、微服务、Kubernetes、分布式事务、分库分表、图数据库、离线数据同步与大型插件框架。

## FUTURE

Spring Modulith 和领域对象按复杂度引入。macOS 优先的桌面应用复用业务 API、身份与数据，Tauri 优先评估，Electron 和 SwiftUI/AppKit 为备选；Web 发布可独立推进。横向实例、多人协作、外部知识服务、预制工作区、图分析和高级规划审计分别按用户需要评审。

**TO_VERIFY** 横向事件分发、桌面框架、签名更新、平台范围、WebView 适配及是否需要离线能力。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
