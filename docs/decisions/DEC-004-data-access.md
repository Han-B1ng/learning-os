---
id: DEC-004
title: "MyBatis-Plus 数据访问"
status: CONFIRMED
date: 2026-11-28
scope: "后端数据访问"
depends_on: []
---

# DEC-004 · MyBatis-Plus 数据访问

## Context

数据访问需要覆盖普通 CRUD 与复杂查询。

## Decision

采用 MyBatis-Plus。普通 CRUD 使用通用能力。

## Constraints

复杂 JOIN、递归查询及聚合保留显式 SQL。

## Rationale

通用能力处理常规读写，显式 SQL 表达复杂查询。

## Verification

验证通用 CRUD 和复杂查询的正确性。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-003 Supabase PostgreSQL](./DEC-003-database.md)
