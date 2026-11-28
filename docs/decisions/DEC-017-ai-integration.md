---
id: DEC-017
title: "普通对话与 MCP 接入"
status: CONFIRMED
date: 2026-11-28
scope: "AI 接入"
depends_on: []
---

# DEC-017 · 普通对话与 MCP 接入

## Context

项目需要让用户从日常 AI 对话使用学习管理能力。

## Decision

必须建设 MCP。优先接入 ChatGPT 普通对话、Grok Bot、豆包小豆等日常入口，提供低门槛读取及受控写入。开发工具的 MCP 接入靠后。

## Constraints

各入口共享业务规则和权限边界，保障授权、撤权、审计及数据一致性。内置大模型、模型 API 和聊天系统属于远期 Idea，当前暂不实施。

## Rationale

优先验证日常对话中的使用路径，并集中执行业务及权限规则。

## Verification

实际验证各平台接入、授权、撤权、读取、受控写入、审计与一致性。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-013 个人 Workspace 与协作演进](./DEC-013-workspace-model.md)
- [DEC-018 仓库与应用架构](./DEC-018-repository-architecture.md)
- [DEC-022 垂直切片与版本路线](./DEC-022-development-strategy.md)
