---
id: DATABASE-CONSTRAINTS
status: CONFIRMED
scope: database
read_when: ["database-constraints","deletion","concurrent-write"]
requires: ["DATABASE-OVERVIEW","DOMAIN-GRAPH"]
decisions: ["DEC-012","DEC-024","DEC-025","DEC-027","DEC-030"]
---

# 数据完整性与资源生命周期

## 数据完整性

资源主键唯一，引用目标须存在，空间关系在 Service 验证并由数据库约束兜底。复合外键要求目标有对应唯一键。禁止重复关系和适用的父子循环。父子任务同板块，Inbox 未归属是主要板块规则的例外。使用事务维护批量变更一致性，校验有效日期范围。CHECK、FK、UNIQUE、触发器及锁定范围须在物理设计时逐项选择。

## 生命周期

Active、Archived、Trash 与永久删除独立于任务执行状态。归档保留学习成果，已归档的完成任务仍计入统计。Trash 与永久删除排除于常规展示和统计。回收站长期保留，由用户手动清理。永久删除需明确确认，事务处理引用，普通 AI 默认无此权限。

**PROPOSED** 删除板块时预览影响范围，默认整棵子树入回收站。恢复检查原父节点、工作流和引用，必要时重新选择有效归属。**TO_VERIFY** 归档未完成任务及子树的统计、恢复原状态、祖先仍在回收站、日志保留和级联范围。

## 并发与索引

优先乐观锁。**CONFIRMED** 移动知识树子树时，事务内先对该 Workspace 加 `pg_advisory_xact_lock`，再用递归 CTE 检查目标是否为自身后代，并配合 version 校验。复杂批量写必要时结合锁和事务，关键写入支持幂等。核心编辑操作需验证资源、空间与预期版本。更新零行须按实际权限与冲突语义处理，避免泄露不可访问资源。冲突后重新读取并明确处理，AI 不得盲目覆盖。

**PROPOSED** version BIGINT、操作时间 TIMESTAMPTZ、纯日期 DATE 等按实体职责采用。deleted_at 表示进入回收站的时刻。以 B-tree 为默认，围绕 workspace、父级、状态、日期和双向查询验证复合索引，JSONB 按需 GIN 或表达式索引。部分索引可用于排除回收站。**TO_VERIFY** 使用模拟或授权测试数据验证执行计划和并发，写入型 EXPLAIN ANALYZE 仅在受控环境执行。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
