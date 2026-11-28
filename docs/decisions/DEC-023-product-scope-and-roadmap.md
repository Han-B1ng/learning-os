---
id: DEC-023
title: "自由规划与版本范围"
status: CONFIRMED
date: 2026-11-28
scope: "产品与路线"
depends_on: []
amends: ["DEC-022"]
---

# DEC-023 · 自由规划与版本范围

## Context

DEC-022 记录了最初的学习闭环与 AI 版本路线。后续 Product 讨论先移除了计划/审计的首版强制地位，随后确认仍需保留自主规划与活动追溯的领域设计。

## Decision

V0.5 调整为生态互通，目标为 MCP、普通 AI 与 Notion 关联。可选开始/截止时间、基础操作历史保留为首版基础。Cycle、Milestone、Timeline、复习活动与主动学习审计后续分阶段。首版优先 Graph、Board、List、Dashboard。V0.1 保留 Java/Supabase、G6 及普通 AI 验证，普通 AI 优先。

## Constraints

不把强制每日计划、学习约束、自动提醒或主动学习审计作为 V1.0 放行条件。保留垂直切片、持续集成、人工验收及既有学习数据迁移须明确批准。正式认证时点遵循 DEC-025。

## Rationale

可视化与低摩擦支持用户自主学习。功能按真实用途和验证证据分期。

## Verification

验证核心任务与可视化在没有强制规划或外部连接时可独立使用，逐平台核对普通 AI 接入。

## References

- 修订范围与原记录见[决策索引](./INDEX.md)。
- 局部修订 [DEC-022](./DEC-022-development-strategy.md)。
- [product/REQUIREMENTS.md](../product/REQUIREMENTS.md)
- [product/ROADMAP.md](../product/ROADMAP.md)
- [domain/PLANNING.md](../domain/PLANNING.md)
- [domain/AUDIT.md](../domain/AUDIT.md)
- [Notion 确认记录](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
