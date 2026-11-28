---
id: DEC-029
title: "精简评审与测试流程"
status: CONFIRMED
date: 2026-11-28
scope: "工程协作"
depends_on: []
amends: ["DEC-019","DEC-020","DEC-021","DEC-028"]
---

# DEC-029 · 精简评审与测试流程

## Context

单人项目中，分层验收、六类 Linear Activity、逐板块本地验收和多级 PR 评审带来的流程成本超过收益。

## Decision

- 测试按风险分档，只强制覆盖高风险规则，端到端测试推迟评估。
- 验收分两档：日常任务以 CI 与自查为准，版本里程碑由用户人工验收。
- Linear Activity 只在开始和完成时记录，阻塞时补充。
- 本地完成后直接推送分支并创建 PR，不再按板块等待验收。纯文档可自行合并。
- 认证权限、数据库迁移、公共 API 与核心架构变更须用户确认后合并。

## Constraints

默认禁止 Force Push，生产部署仍须明确授权。不得伪造证据，不降低安全要求。

## Rationale

把审查精力集中在出错代价高的地方，减少对低风险变更的管理噪声。

## Verification

在 V0.1 验证阶段观察流程是否仍有遗漏或冗余，必要时再修订。

## References

- [DEC-019](./DEC-019-ai-collaboration.md) · [DEC-020](./DEC-020-git-workflow.md) · [DEC-021](./DEC-021-quality-assurance.md) · [DEC-028](./DEC-028-local-first-and-linear-activity.md)
- [决策索引](./INDEX.md)
