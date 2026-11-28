---
id: ARCHITECTURE-DEPLOYMENT
status: CONFIRMED
scope: architecture
read_when: ["deployment-design","environment-isolation"]
requires: ["ARCHITECTURE-OVERVIEW"]
decisions: ["DEC-001","DEC-008","DEC-025","DEC-026"]
---

# 独立部署架构

## 服务和流量边界

Docker Compose 编排应用。Nginx 提供 Vue 静态资产、HTTPS、API 反代与 SSE 转发。Java 后端访问外部 Supabase PostgreSQL。Sites 后续验证适配能力。初期部署不提前建设 Redis、Kafka 等配套系统。

## 逻辑环境

| 环境 | 职责 |
| --- | --- |
| Development | 受控本地开发，可用固定测试身份。 |
| Test | 隔离测试库、约束与迁移检查。 |
| Staging | 集成验收与具备最小授权的远程 AI 验证。 |
| Production | 正式使用、受控迁移、保留恢复能力。 |

环境逻辑隔离，物理资源按需配置。生产数据不用于破坏性测试，公网验证使用 HTTPS、认证或最小连接授权及独立测试资源。固定测试身份只在受控环境可用。

**TO_VERIFY** 域名、机器与预算、TLS、反代与 SSE 缓冲/超时、数据库连接池、密钥、监控、备份及迁移执行位置。

## 资料与关联

- [安全规范](../engineering/SECURITY.md)
- [迁移规范](../database/MIGRATIONS.md)
