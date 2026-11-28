---
id: INTEGRATION-AUTHORIZATION
status: CONFIRMED
scope: integration
read_when: ["authorization","risk-controls","ai-audit"]
requires: ["INTEGRATION-AI-CONNECTIONS","DOMAIN-WORKSPACE","DOMAIN-AUDIT"]
decisions: ["DEC-013","DEC-017","DEC-025","DEC-027"]
---

# AI 业务授权与操作追溯

## 执行边界

授权按空间、操作和风险限定。连接暴露工具与实际调用均由服务端验证。只读连接无法写入。多个授权空间各自隔离，每次操作明确目标空间。MCP 的权限提示不替代服务端检查。授权范围不可由 AI 自行扩大，版本冲突应重新读取并明确处理。

| 操作 | 处理方向 |
| --- | --- |
| 授权内查询 | 允许低摩擦读取与有限详情。 |
| 普通创建、状态修改 | 确认授权后执行，记录结果。 |
| 批量修改、子树移动、归档 | 预览影响，按风险取得必要确认。 |
| 永久删除、修改授权 | 普通 AI 默认禁止。 |

**PROPOSED** Read、Create、Update、Organize、Manage 权限分组，组合和粒度待定。

## 审计与待验证

记录授权用户、Connection、入口、资源、空间、变更、时间和结果。远程可行性测试先有最小授权、隔离数据和必要的安全控制。完整权限界面和 OAuth 分阶段推进。

**TO_VERIFY** 风险阈值、确认凭据、撤权即时性、记录与事务的一致性、脱敏、保留与查看权限。

## 资料与关联

- [工程安全](../engineering/SECURITY.md)
- [操作历史](../domain/AUDIT.md)
