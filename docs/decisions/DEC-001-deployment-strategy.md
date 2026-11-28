---
id: DEC-001
title: "独立部署策略"
status: CONFIRMED
date: 2026-11-28
scope: "部署"
depends_on: []
---

# DEC-001 · 独立部署策略

## Context

项目需要确定独立版本与 ChatGPT Sites 的实施顺序。

## Decision

优先独立开发并部署可用网站，后续适配 ChatGPT Sites。

## Constraints

独立版本须能脱离 Sites 运行。各入口共享业务数据和核心规则，避免双轨维护。

## Rationale

独立工程保留部署自主性，并为 Sites 留出适配空间。

## Verification

验证独立运行与后续 Sites 接入是否能共享业务数据和规则。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-008 Docker Compose 与 Nginx](./DEC-008-deployment-stack.md)
