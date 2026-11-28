---
id: DEC-005
title: "Flyway 数据库迁移"
status: CONFIRMED
date: 2026-11-28
scope: "数据库迁移"
depends_on: []
---

# DEC-005 · Flyway 数据库迁移

## Context

业务数据库结构需要版本化管理。

## Decision

采用 Flyway 管理业务数据库迁移。

## Constraints

共享环境已应用的迁移不得直接改写。新增迁移须经审查与测试，禁止修改 Supabase 平台管理的 schema。

## Rationale

通过版本化迁移管理业务数据库变更。

## Verification

测试新增迁移能否按顺序应用，并核对其 schema 作用范围。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-003 Supabase PostgreSQL](./DEC-003-database.md)
