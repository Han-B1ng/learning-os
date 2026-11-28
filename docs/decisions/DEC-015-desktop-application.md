---
id: DEC-015
title: "桌面应用路线"
status: CONFIRMED
date: 2026-11-28
scope: "客户端"
depends_on: []
---

# DEC-015 · 桌面应用路线

## Context

产品路线包含可安装应用，并关注 macOS 原生体验。

## Decision

Web 优先，后期开发可安装的独立应用。优先评估 Tauri。

## Constraints

Web 与应用共享业务 API、身份及数据。客户端框架尚未确定。

## Rationale

共享业务入口使客户端能够沿用同一套身份及业务数据。

## Verification

评估 Tauri 和 macOS 体验，再确定具体客户端框架。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-014 Web 前端技术栈](./DEC-014-frontend-stack.md)
