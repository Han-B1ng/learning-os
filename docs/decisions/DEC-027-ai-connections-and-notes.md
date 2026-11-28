---
id: DEC-027
title: "独立 AI 连接与首个外部笔记适配器"
status: CONFIRMED
date: 2026-11-28
scope: "生态集成"
depends_on: []
amends: ["DEC-017","DEC-018"]
---

# DEC-027 · 独立 AI 连接与首个外部笔记适配器

## Context

初始决策要求普通 AI 低门槛接入以及统一权限。后续 Integration 明确了独立连接、上下文控制和笔记服务适配顺序。

## Decision

REST + OpenAPI 和 MCP 复用 Java Service。MCP 采用精简工具集、按需读取、渐进发现；连接独立授权、撤销、限定空间与操作。按风险划分读取、常规写入、需确认操作和默认禁止的高风险能力。Notion 为首个笔记适配器，先链接，再验证授权读取和主动归档。

## Constraints

普通用户无需配置 IDE、MCP JSON、数据库凭据或维护工作流。普通 AI 不直接访问数据库、永久删除或修改授权。渐进发现与真实读写取决于平台实测。核心业务可独立运行，其他笔记服务按实际能力后续研究，不做首版全量同步。

## Rationale

降低普通用户的配置、上下文和权限管理成本，同时保留更换外部服务的灵活性。

## Verification

逐平台测试实际授权、回执、同步、撤权及隔离。验证 Notion 权限与 External Resource 模型。Spring AI MCP、OAuth、工具列表和协议细节仍须评估。

## References

- 修订范围与原记录见[决策索引](./INDEX.md)。
- 局部修订 [DEC-017](./DEC-017-ai-integration.md)。
- 局部修订 [DEC-018](./DEC-018-repository-architecture.md)。
- [integration/API.md](../integration/API.md)
- [integration/MCP.md](../integration/MCP.md)
- [integration/AI_CONNECTIONS.md](../integration/AI_CONNECTIONS.md)
- [integration/AUTHORIZATION.md](../integration/AUTHORIZATION.md)
- [integration/NOTION.md](../integration/NOTION.md)
- [Notion 确认记录](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
