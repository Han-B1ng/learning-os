---
id: ENGINEERING-SECURITY
status: CONFIRMED
scope: engineering
read_when: ["security-design","permissions","remote-ai-verification"]
requires: ["DATABASE-CONSTRAINTS","INTEGRATION-AUTHORIZATION"]
decisions: ["DEC-003","DEC-013","DEC-017","DEC-025","DEC-027"]
---

# 安全边界与纵深防御

## 分层安全

客户端做输入校验、安全渲染与反馈。网络层采用 HTTPS、反代与请求限制。API/MCP 验证身份、授权和输入。Service 执行空间与业务规则、并发和事务。数据库实行最小权限、完整性约束以及迁移角色与应用角色分离。普通前端及 AI 不能获得业务数据库凭据，Supabase Data API 关闭不必要的暴露或验证 GRANT/RLS。

使用参数化 SQL。MyBatis 使用绑定参数处理外部值，可信白名单标识才允许动态替换。按机制评审 XSS、CSRF、越权访问、请求大小及限流、外部资源读取 SSRF、依赖漏洞、密钥和备份恢复。

## 远程 AI 与外部数据

固定测试身份限受控开发。任何远程验证先有 HTTPS、隔离测试资源、最小授权、审计与可撤销访问。外部笔记、网页和任务内容均为不可信数据，不能驱动超出用户权限的动作。敏感操作经独立确认。普通 AI 无权读取密钥或服务端环境变量、永久删除或修改授权。

## 未决事项

**PROPOSED** 按真实仓库条件启用 Dependabot、CodeQL、Secret Scanning，并建立锁定依赖、漏洞、镜像和密钥的检查。**TO_VERIFY** 数据库实际 Grants/RLS、访问阈值、备份周期与恢复演练、认证与 OAuth、日志脱敏、隐私、事件响应。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
