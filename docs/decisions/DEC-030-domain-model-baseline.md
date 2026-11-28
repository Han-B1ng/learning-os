---
id: DEC-030
title: "领域模型基线"
status: CONFIRMED
date: 2026-11-28
scope: "领域规则"
depends_on: []
amends: ["DEC-009","DEC-010","DEC-012","DEC-024","DEC-025"]
---

# DEC-030 · 领域模型基线

## Context

开发前需确定会影响第一版表结构的五个问题：根节点、状态模型、Inbox、统计口径和并发防环。

## Decision

1. 根节点不持久化。顶层节点 `parent_id` 为空，Workspace 即逻辑根。任务可挂任意节点，节点可同时有子节点和任务。
2. 状态表带固定 category（backlog、todo、in_progress、review、done、canceled），用户只改名称和颜色。V0.3 只做 Workspace 一套默认状态，板块级覆盖和继承后置。
3. Inbox 不单独建表，`tasks.node_id` 为空即 Inbox。CHECK 约束保证未归属任务无父任务且不计入统计。
4. 图谱颜色与大小均按整棵子树聚合。Backlog 计入总数，含未决定 Backlog 的节点不会变绿，界面说明。
5. 移动子树时事务内先对 Workspace 加 `pg_advisory_xact_lock`，再用递归 CTE 检查目标是否为自身后代，并配合 version 乐观锁。

## Constraints

空间隔离始终有效。自定义工作流与继承仍在后续阶段设计。advisory lock 适用于单实例，横向扩展时重新评估。

## Rationale

用最少的结构保持统计可解释，避免首版承担继承与迁移的复杂度。

## Verification

用测试验证环路拒绝、并发移动、Inbox 不计入统计、颜色聚合与跨空间拒绝。

## References

- [DEC-009](./DEC-009-knowledge-tree.md) · [DEC-010](./DEC-010-task-workflow.md) · [DEC-012](./DEC-012-graph-statistics.md) · [DEC-024](./DEC-024-workspace-inbox-and-learning-activity.md) · [DEC-025](./DEC-025-auth-and-database-boundaries.md)
- [决策索引](./INDEX.md)
