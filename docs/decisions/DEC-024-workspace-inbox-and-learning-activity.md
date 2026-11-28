---
id: DEC-024
title: "多空间、Inbox 与学习活动"
status: CONFIRMED
date: 2026-11-28
scope: "领域规则"
depends_on: []
amends: ["DEC-009","DEC-010","DEC-011","DEC-012","DEC-013"]
---

# DEC-024 · 多空间、Inbox 与学习活动

## Context

早期记录确立知识树、可配置工作流、任务唯一归属与个人空间。Domain 讨论进一步确认多个人空间、未归属 Inbox、复习与配置行为。

## Decision

个人可拥有多个独立 Workspace，默认一个，可新增切换；空间内自定义嵌套无固定层数。Inbox 默认 Backlog，无主要板块，不参与图谱统计；归属后遵循唯一主要板块规则。父子任务同板块，子任务完成不自动结清父任务。配置采用动态继承、局部覆盖与模板创建时复制。复习采用独立活动保留原完成状态。

## Constraints

禁止跨空间引用、统计、关系与聚合。已归属的 Backlog/Todo 计入有效主任务总数，尺寸按有效任务数非线性变化，颜色可配置且语义固定。原统计去重、归档完成保留和默认状态色继续有效。产品覆盖适于学习管理的 Linear 能力，明确功能与优先级需评审。

## Rationale

快速捕获与归类分离，保持图谱统计、工作流和学习活动可解释。

## Verification

验证多空间隔离、状态迁移、父子约束、未归属转入统计、独立复习与图谱聚合。根承载规则与未完成归档统计仍待确认。

## References

- 修订范围与原记录见[决策索引](./INDEX.md)。
- 局部修订 [DEC-009](./DEC-009-knowledge-tree.md)。
- 局部修订 [DEC-010](./DEC-010-task-workflow.md)。
- 局部修订 [DEC-011](./DEC-011-module-configuration.md)。
- 局部修订 [DEC-012](./DEC-012-graph-statistics.md)。
- 局部修订 [DEC-013](./DEC-013-workspace-model.md)。
- [domain/WORKSPACE.md](../domain/WORKSPACE.md)
- [domain/KNOWLEDGE_TREE.md](../domain/KNOWLEDGE_TREE.md)
- [domain/TASK.md](../domain/TASK.md)
- [domain/WORKFLOW.md](../domain/WORKFLOW.md)
- [domain/GRAPH.md](../domain/GRAPH.md)
- [domain/AUDIT.md](../domain/AUDIT.md)
- [Notion 确认记录](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
