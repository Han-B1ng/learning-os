---
id: ARCHITECTURE-OVERVIEW
status: CONFIRMED
scope: architecture
read_when: ["system-boundaries","architecture-review"]
requires: ["PRODUCT-REQUIREMENTS","DATABASE-OVERVIEW"]
decisions: ["DEC-001","DEC-002","DEC-008","DEC-017","DEC-018","DEC-025","DEC-026","DEC-027"]
---

# 系统架构

## 系统边界

首版 Vue Web 通过 REST 调用 Java。未来桌面和其他客户端复用同一业务入口、身份及数据。普通 AI 通过薄 MCP 适配器调用相同 Java Service。独立部署优先，Sites 后续适配。产品核心可独立于外部模型和笔记服务运行。

Spring Boot 模块化单体负责授权、权威业务规则、最终验证、事务和持久化。PostgreSQL 是唯一业务事实源。Graph 提供派生查询与统计，G6 负责客户端呈现。客户端优先处理布局与安全的局部计算；权威统计、空间权限与写入校验由服务端执行。

正式认证方案见[数据库逻辑模型](../database/OVERVIEW.md)，远程最小授权边界从验证阶段适用。Monorepo 管理源码，前后端独立构建，通过一套部署入口交付。

## 当前边界与验证

当前采用单体、单数据库和独立 Web。**TO_VERIFY** V0.1 验证 Java/Supabase、普通日常 AI 接入及 G6 原型。模块精确边界、部署环境和接口契约分垂直切片确定。

## 资料与关联

- [模块边界](MODULES.md)
- [统一 API](../integration/API.md)
- [部署](DEPLOYMENT.md)
