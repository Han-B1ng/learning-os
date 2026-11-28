---
id: DEC-021
title: "质量验证与人工验收"
status: CONFIRMED
date: 2026-11-28
scope: "质量保障"
depends_on: []
---

# DEC-021 · 质量验证与人工验收

## Context

项目需要同时验证功能实现与产品逻辑的合理性。

## Decision

机器验证功能实现，人工判断逻辑合理性。采用单元、集成及端到端测试，重点覆盖业务规则、数据一致性、权限隔离和 AI 接入流程。

## Constraints

隔离开发、测试、预发布及生产环境。AI 可辅助测试和评审，产品验收由人工负责。禁止伪造测试证据，不盲目追求 100% 覆盖率。

## Rationale

自动测试提供可复核的功能证据，人工对产品规则和使用体验作出判断。

## Verification

验证环境隔离、核心流程覆盖、测试证据与人工验收流程。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-017 普通对话与 MCP 接入](./DEC-017-ai-integration.md)
- [DEC-019 AI 协作与交接](./DEC-019-ai-collaboration.md)
