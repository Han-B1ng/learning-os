---
id: DEC-018
title: "仓库与应用架构"
status: CONFIRMED
date: 2026-11-28
scope: "工程架构"
depends_on: []
---

# DEC-018 · 仓库与应用架构

## Context

项目需要统一工程结构，并区分两类 AI 访问。

## Decision

采用 Monorepo、Java 模块化单体、前后端独立构建、API-first 和 AI-friendly 架构。

## Constraints

开发者 AI 的工程访问与普通用户 AI 的业务访问分离。普通用户不承担复杂 MCP 配置、数据库配置或工作流维护成本。

## Rationale

统一仓库管理，同时保留前后端独立构建和明确的业务访问边界。

## Verification

验证独立构建、API 契约和两类 AI 的访问边界。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-017 普通对话与 MCP 接入](./DEC-017-ai-integration.md)
