---
id: DEC-010
title: "自定义任务工作流"
status: CONFIRMED
date: 2026-11-28
scope: "学习任务"
depends_on: []
---

# DEC-010 · 自定义任务工作流

## Context

不同学习方式需要适用的任务状态。

## Decision

支持自定义任务状态，参考 Linear 中适用于学习管理的功能。

## Constraints

状态名称和颜色可配置，统计基于稳定语义类别。

## Rationale

允许按学习方式命名，同时维持一致的统计口径。

## Verification

细化功能范围与版本优先级，并验证状态配置与统计。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-012 图谱任务统计](./DEC-012-graph-statistics.md)
