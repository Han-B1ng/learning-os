---
id: DOMAIN-KNOWLEDGE-TREE
status: CONFIRMED
scope: domain
read_when: ["knowledge-tree","node-relations"]
requires: ["DOMAIN-WORKSPACE"]
decisions: ["DEC-009","DEC-024","DEC-025","DEC-030","DEC-031"]
---

# 学习知识树

## 组织规则

Root 下的方向、板块和子板块统一为 Knowledge Node，由用户任意嵌套，业务上不设固定深度。节点只有一个父级，禁止循环归属。移动子树保留稳定 ID。综合实践、课程作业、实验和项目使用普通板块组织。

内部引用限定当前空间，可在来源与目标侧发现。任务仍只有一份数据；引用只增加可发现的关系，不更改主要归属或统计。学习树与知识图谱共享相同的层级和引用事实。

## 编辑与未决问题

- **CONFIRMED** 节点支持星标收藏（`is_favorite`）、可选图谱固定坐标（`pinned_x`/`pinned_y`）及反向链接（Backlinks）汇总。**PROPOSED** 配置覆盖等扩展属性。创建、重命名、移动、排序、归档、恢复、确认删除与引用是操作方向。
- **CONFIRMED** 根节点不持久化：顶层节点 `parent_id` 为空，Workspace 即逻辑根。任务可挂在任意节点，节点可同时拥有子节点和任务。Inbox 自成空间级入口，不使用根存放杂项。
- **TO_VERIFY** 移动和删除子树对任务、工作流和引用的影响，包含失败回滚及并发环路校验。

## 资料与关联

- [任务归属](TASK.md)
- [数据库约束](../database/CONSTRAINTS.md)
