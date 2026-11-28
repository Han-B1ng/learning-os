---
id: DEC-009
title: "知识树与图谱映射"
status: CONFIRMED
date: 2026-11-28
scope: "学习领域"
depends_on: []
---

# DEC-009 · 知识树与图谱映射

## Context

知识图谱用于呈现个人学习结构及任务情况。

## Decision

图谱直接映射学习任务树。学习方向与板块支持自定义嵌套。

## Constraints

只维护一套知识结构。任务通过悬浮或板块详情查看，不作为独立图谱节点。内部关联采用引用链接。

## Rationale

任务树同时提供学习结构及图谱数据，避免重复维护。

## Verification

验证嵌套板块、任务展示以及内部引用。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-012 图谱任务统计](./DEC-012-graph-statistics.md)
