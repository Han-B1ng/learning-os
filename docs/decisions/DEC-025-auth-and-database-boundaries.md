---
id: DEC-025
title: "正式认证与数据库边界"
status: CONFIRMED
date: 2026-11-28
scope: "认证与数据"
depends_on: []
amends: ["DEC-003","DEC-005","DEC-013","DEC-022"]
---

# DEC-025 · 正式认证与数据库边界

## Context

数据库议题确认数据形态与安全边界。早期版本将认证与 V0.2 工程基础并列，迁移 ADR 则使用了已应用这一较窄的共享判定。

## Decision

正式认证选用 Supabase Auth + Java 业务授权。正式登录、注册、JWT 实现后置，受控开发可用固定测试身份，远程 AI 验证从第一天具备最小授权。Java 生成 UUID v7，PostgreSQL 原生 uuid。知识树用邻接表和递归 CTE，引用独立；自定义字段用定义表与 JSONB 值。资源独立区分归档、回收站与永久删除，回收站长期保留。

## Constraints

空间隔离始终有效。采用乐观锁、必要事务及关键写入幂等。用户手动清理回收站，普通 AI 默认无永久删除权。已进入共享环境的迁移不可改写，平台 schema 由平台管理。具体字段、索引和物理约束按模块确定。

## Rationale

先建立一致的业务边界，保留受控开发速度和可迁移性。

## Verification

验证 UUID/JDBC 映射、递归与并发、数据恢复及权限、空库与历史迁移，正式认证和角色细节分阶段验证。

## References

- 修订范围与原记录见[决策索引](./INDEX.md)。
- 局部修订 [DEC-003](./DEC-003-database.md)。
- 局部修订 [DEC-005](./DEC-005-database-migration.md)。
- 局部修订 [DEC-013](./DEC-013-workspace-model.md)。
- 局部修订 [DEC-022](./DEC-022-development-strategy.md)。
- [database/OVERVIEW.md](../database/OVERVIEW.md)
- [database/CONSTRAINTS.md](../database/CONSTRAINTS.md)
- [database/MIGRATIONS.md](../database/MIGRATIONS.md)
- [engineering/SECURITY.md](../engineering/SECURITY.md)
- [Notion 确认记录](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
