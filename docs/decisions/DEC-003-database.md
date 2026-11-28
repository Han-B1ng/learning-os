---
id: DEC-003
title: "Supabase PostgreSQL"
status: CONFIRMED
date: 2026-11-28
scope: "数据库"
depends_on: []
---

# DEC-003 · Supabase PostgreSQL

## Context

项目需要托管数据库，并保留标准 PostgreSQL 的迁移能力。

## Decision

采用 Supabase PostgreSQL，优先免费托管。

## Constraints

保留标准 PostgreSQL 迁移能力。禁止普通 AI 使用数据库管理员凭据绕过业务层。

## Rationale

利用托管能力并保留 PostgreSQL 迁移路径。

## Verification

验证 JDBC 连接、权限、备份、免费额度及恢复能力。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-005 Flyway 数据库迁移](./DEC-005-database-migration.md)
- [DEC-017 普通对话与 MCP 接入](./DEC-017-ai-integration.md)
