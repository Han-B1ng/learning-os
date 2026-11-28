---
id: DOMAIN-WORKFLOW
status: CONFIRMED
scope: domain
read_when: ["workflow-config","templates","custom-fields"]
requires: ["DOMAIN-TASK"]
decisions: ["DEC-010","DEC-011","DEC-024","DEC-025","DEC-030"]
---

# 工作流、模板与字段

## 状态语义

Backlog 表示尚未决定执行的事项，Todo 表示已准备执行。其余稳定语义为 In Progress、Review、Done、Canceled。显示名称、颜色可配置，统计读取稳定语义。Done 表示本次学习完成。用户可自主改变任务状态。

**CONFIRMED** 状态表以固定 category（backlog、todo、in_progress、review、done、canceled）为稳定语义，用户只改显示名称和颜色。V0.3 只提供 Workspace 一套默认状态，板块级覆盖、继承及自定义工作流后置。

## 配置机制

- **继承**。Workspace 提供默认配置，下级板块可动态继承上级有效配置。就近继承是 **PROPOSED** 的实现规则，具体粒度与合并方式待确认。
- **覆盖**。板块可针对学习方式覆盖工作流、任务模板和自定义字段。字段类型与迁移策略另行细化。
- **模板**。创建时复制预填值，生成任务后独立管理。模板更新不改写历史任务。理论学习、实验、项目等为模板候选，Text、Select、Date 等为字段类型候选。

配置变更及跨板块移动可能需要迁移状态。**PROPOSED** 先展示受影响任务及语义映射，再由用户确认。**TO_VERIFY** 默认名称与排序、删除状态后的映射、字段变更、跨板块移动及 Inbox 归属的迁移细节。

复习采用独立学习活动，保留原任务状态。详细分期见[操作、学习记录与审计](AUDIT.md)。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
