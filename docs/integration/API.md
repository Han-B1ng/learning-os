---
id: INTEGRATION-API
status: CONFIRMED
scope: integration
read_when: ["api-contract","web-and-ai-adapters"]
requires: ["ARCHITECTURE-BACKEND"]
decisions: ["DEC-017","DEC-018","DEC-026","DEC-027"]
---

# 统一业务 API

## 契约与共享边界

采用 REST + OpenAPI。Web、桌面等客户端使用 REST。MCP 作为平级适配入口复用 Java Service，无需在同一应用内经 HTTP 调用 REST，也不要求工具和 REST 接口逐一对应。所有入口使用相同的空间权限、事务、业务校验、并发、幂等和追溯，普通 AI 不访问业务数据库。

认可方向包括 JSON、/api/v1、标准 HTTP 状态码、结构化错误、版本校验、Idempotency Key、简单分页及按需游标。SSE 发送变化通知，资源查询和写入经业务 API。归档、恢复等动作在接口中明确表达。任何路径都按资源实际 Workspace 归属鉴权。

## 候选与验证

**PROPOSED** 示例路径为 `/api/v1/workspaces/{id}/tree` 和 `PATCH /api/v1/tasks/{id}`。Springdoc、TypeScript 类型生成及契约校验待研究。**TO_VERIFY** 错误体、分页、冲突、幂等有效期、生成流程、事件协议与客户端映射。暂不采用 GraphQL 或 gRPC。

## 资料与关联

- [前端通知与缓存](../architecture/FRONTEND.md)
- [AI 授权](AUTHORIZATION.md)
