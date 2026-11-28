---
id: DEC-022
title: "垂直切片与版本路线"
status: CONFIRMED
date: 2026-11-28
scope: "开发路线"
depends_on: []
---

# DEC-022 · 垂直切片与版本路线

## Context

产品通过分阶段交付推进，并按任务动态组织开发。

## Decision

采用垂直切片开发和持续集成，按 Linear Issue 动态分配任务。

- V0.0：设计与工程准备
- V0.1：技术可行性验证
- V0.2：核心工程基础
- V0.3：学习管理核心
- V0.4：产品可视化
- V0.5：学习闭环与 AI
- V0.9：真实使用与改进
- V1.0：正式可用版本

## Constraints

V0.1 优先验证普通 AI 对话接入能力。未经用户批准不得迁移现有学习数据。

## Rationale

优先验证影响后续路线的接入能力，再推进核心功能和真实使用。

## Verification

在 V0.1 实际验证普通 AI 对话接入能力。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-017 普通对话与 MCP 接入](./DEC-017-ai-integration.md)
- [DEC-021 质量验证与人工验收](./DEC-021-quality-assurance.md)
