---
id: DEC-008
title: "Docker Compose 与 Nginx"
status: CONFIRMED
date: 2026-11-28
scope: "部署"
depends_on: []
---

# DEC-008 · Docker Compose 与 Nginx

## Context

独立版本需要确定服务编排与对外入口。

## Decision

采用 Docker Compose + Nginx。Nginx 托管前端静态资源并反向代理 Java API。

## Constraints

生产数据库由 Supabase 托管。

## Rationale

通过 Compose 编排服务，由 Nginx 统一承载静态资源和 API 入口。

## Verification

确定服务器、域名及 TLS 配置，并验证静态资源访问和 API 转发。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-001 独立部署策略](./DEC-001-deployment-strategy.md)
- [DEC-003 Supabase PostgreSQL](./DEC-003-database.md)
