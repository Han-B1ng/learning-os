---
id: ARCHITECTURE-BACKEND
status: CONFIRMED
scope: architecture
read_when: ["backend-slice","service-contract"]
requires: ["ARCHITECTURE-MODULES","DATABASE-CONSTRAINTS"]
decisions: ["DEC-002","DEC-004","DEC-018","DEC-025","DEC-026","DEC-027"]
---

# Java 后端架构

## 分层职责

- Controller 解析请求并完成入口校验。REST 与 MCP 共享 Service。
- Service 执行身份和空间校验、业务规则、最终字段校验、并发、幂等和事务。聚合语义、工作流继承、循环检测与操作历史统一维护。
- Mapper 使用通用 CRUD 或显式 SQL。数据库保护关系及持久化完整性。

首期将 Entity、DTO、VO 分离。复杂领域按需增加 Domain Model，可先评估知识树移动或工作流继承。简单用例保持直接表达。客户端可预计算，权威规则仍在服务端。AI 操作遵守和 Web 相同的业务服务与数据范围。

## 细化点

**PROPOSED** 模块内 controller/service/mapper/entity/dto/vo/converter/api。公共错误、响应、上下文、ID 与校验可集中，common 避免承载具体业务。转换方案可手动或评估 MapStruct。

**TO_VERIFY** 对象转换、统一错误、事务边界、Auth 与业务身份映射、跨入口配置与授权一致性。

## 资料与关联

- [统一 API](../integration/API.md)
- [AI 授权](../integration/AUTHORIZATION.md)
