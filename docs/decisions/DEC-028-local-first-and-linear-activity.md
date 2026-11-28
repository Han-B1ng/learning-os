---
id: DEC-028
title: "本地优先与 Linear 增量记录"
status: CONFIRMED
date: 2026-11-28
scope: "工程协作"
depends_on: []
amends: ["DEC-019","DEC-020","DEC-021"]
---

# DEC-028 · 本地优先与 Linear 增量记录

## Context

早期工程决策已确认任务分支、PR、风险评审与人工验收。随后确认文档本地优先、真实 Linear Activity 记录及设计研究反馈。

## Decision

在本地完成专题文档、验证并按适当粒度提交。完整板块验收后按用户明确授权上传、开 PR 或合并。相关 Issue 的 Activity 按起步、方案、成果、阻塞、评审和交付追加独立评论。按实际需求深度使用 Linear，将真实体验反馈至设计研究。

## Constraints

保护既有 PR、分支和用户改动，不擅自推送或进行生产操作。正式流程保留 main 稳定、任务分支与风险适配审查。未经用户或授权者验收不标 Done。专题成熟后再整理全局入口。

## Rationale

先在本地反复核对设计，减少远端碎片和管理噪声，并用项目本身检验协作设计。

## Verification

用实际文档任务复查 Activity、证据、授权、风险与验收边界。团队工作流、CI、分支保护和更多 Linear 功能按需要单独验证。

## References

- 修订范围与原记录见[决策索引](./INDEX.md)。
- 局部修订 [DEC-019](./DEC-019-ai-collaboration.md)。
- 局部修订 [DEC-020](./DEC-020-git-workflow.md)。
- 局部修订 [DEC-021](./DEC-021-quality-assurance.md)。
- [engineering/COLLABORATION.md](../engineering/COLLABORATION.md)
- [engineering/GIT.md](../engineering/GIT.md)
- [engineering/ACCEPTANCE.md](../engineering/ACCEPTANCE.md)
- [design/REFERENCES.md](../design/REFERENCES.md)
- [Notion 确认记录](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
