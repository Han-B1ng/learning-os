---
id: DEC-016
title: "图谱渲染引擎"
status: CONFIRMED
date: 2026-11-28
scope: "知识图谱"
depends_on: []
---

# DEC-016 · 图谱渲染引擎

## Context

首版图谱需要确定渲染引擎并验证使用场景。

## Decision

首版采用 AntV G6，Sigma.js 和 D3.js 保留为备选。

## Constraints

图谱渲染与业务模型分离。

## Rationale

先确定首版引擎，通过渲染与业务分离保留替换空间。

## Verification

用模拟数据验证不同节点规模下的性能、交互及 WebView 兼容性。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-009 知识树与图谱映射](./DEC-009-knowledge-tree.md)
- [DEC-012 图谱任务统计](./DEC-012-graph-statistics.md)
