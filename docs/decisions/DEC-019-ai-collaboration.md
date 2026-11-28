---
id: DEC-019
title: "AI 协作与交接"
status: CONFIRMED
date: 2026-11-28
scope: "工程协作"
depends_on: []
---

# DEC-019 · AI 协作与交接

## Context

项目需要在用户主导下组织多 AI 协作。

## Decision

用户主导产品决策、任务调度和最终验收。Grok Bot 固定负责外围管理、协调及辅助，其他 AI 按任务动态分配。

## Constraints

统一工程规范，按需读取上下文，独立开发、自审，提交 PR 与测试证据并按标准交接。不得擅自改变已确认需求。

## Rationale

动态分工保留调度弹性，统一规范和证据便于交接及验收。

## Verification

通过实际任务检验上下文读取、自审、PR 和交接流程。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-020 GitHub Flow 与 PR 审查](./DEC-020-git-workflow.md)
- [DEC-021 质量验证与人工验收](./DEC-021-quality-assurance.md)
