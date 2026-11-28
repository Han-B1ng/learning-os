---
id: DEC-026
title: "渐进模块化单体与 SSE 通知"
status: CONFIRMED
date: 2026-11-28
scope: "系统架构"
depends_on: []
amends: ["DEC-014","DEC-018"]
---

# DEC-026 · 渐进模块化单体与 SSE 通知

## Context

早期技术栈已确认 Vue 与 Java，尚未确定通知、缓存和模块演进细节。

## Decision

前端增加 TanStack Vue Query 管理服务端数据，Axios 管 HTTP，Pinia 管客户端状态。初期按需刷新，多入口同步阶段直接采用 SSE 变更通知。Java 起步单 Maven 模块，以 Package 隔离，必要时引入 Spring Modulith。首期 Entity/DTO/VO 分离，复杂领域再按需增加 Domain Model。

## Constraints

客户端优先做安全的局部计算和视觉处理，权威数据、统计语义、最终校验、授权与写入仍由后端保证。初期采用单体，暂缓分布式系统、独立消息基础设施及离线同步。SSE 负责通知，业务读取与写入复用统一契约。

## Rationale

用较少的工程设施建立可演进边界，避免在首期维护重复缓存和分布式状态。

## Verification

验证 SSE 空间隔离、提交后通知、断线刷新、Nginx 代理、模块依赖及缓存一致性。具体协议和版本待定。

## References

- 修订范围与原记录见[决策索引](./INDEX.md)。
- 局部修订 [DEC-014](./DEC-014-frontend-stack.md)。
- 局部修订 [DEC-018](./DEC-018-repository-architecture.md)。
- [architecture/TECH_STACK.md](../architecture/TECH_STACK.md)
- [architecture/MODULES.md](../architecture/MODULES.md)
- [architecture/FRONTEND.md](../architecture/FRONTEND.md)
- [architecture/EXTENSIBILITY.md](../architecture/EXTENSIBILITY.md)
- [Notion 确认记录](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
