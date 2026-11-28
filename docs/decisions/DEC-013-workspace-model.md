---
id: DEC-013
title: "个人 Workspace 与协作演进"
status: CONFIRMED
date: 2026-11-28
scope: "Workspace"
depends_on: []
---

# DEC-013 · 个人 Workspace 与协作演进

## Context

首阶段服务个人学习，后续扩展协作及教师、学生生态。

## Decision

先实现多用户独立个人学习空间，后期扩展协作空间与教师、学生生态。

## Constraints

保障 Workspace 数据隔离。教师身份不授予默认访问学生私人空间的权限。

## Rationale

先明确个人数据归属及隔离边界，为后续协作扩展留出空间。

## Verification

设计成员权限及认证模型，验证跨 Workspace 访问隔离。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-017 普通对话与 MCP 接入](./DEC-017-ai-integration.md)
