---
id: INTEGRATION-AI-CONNECTIONS
status: CONFIRMED
scope: integration
read_when: ["ai-platform-validation","connection-lifecycle"]
requires: ["INTEGRATION-MCP"]
decisions: ["DEC-017","DEC-018","DEC-025","DEC-027"]
---

# 日常 AI 连接

## 连接模型与体验

每个外部 AI 使用独立 Connection，连接可单独授权、撤销并限制空间、操作和工具范围。以日常对话连接服务的体验为目标，用户可以发现入口、连接账户、了解授权、读写并核对回执。配置 IDE、MCP JSON、数据库凭据或维护工作流都不应成为普通用户步骤。开发者工程访问与日常学习数据访问分离。

初期方向为限定空间与操作的可撤销 Access Token，OAuth 后续按平台推进。**PROPOSED** 记录 Connection ID、Provider、Workspace Scope、Permissions、Toolsets 和创建、使用、撤销时间。Token 不进入 URL、日志或对话。

## 平台实测

V0.1 优先普通 ChatGPT 对话、Grok Bot、豆包小豆。逐一记录套餐/地区/审核条件、连接、授权、普通语言查询、创建、修改、真实回执、网站同步、撤销及跨空间拒绝。自动化单独验证。失败记录限制及可用替代路径，例如只读或需确认的流程。开发工具入口靠后。V0.5 依据实测结果推进。

**TO_VERIFY** 远程 MCP、模型端工具发现、账号实际读写能力、Token 生命周期和存储、OAuth 与 Supabase Auth 的关系。**FUTURE** 插件发布、对话内 UI、内置模型与聊天系统另行评审。

## 资料与关联

- [HAN-202](https://linear.app/han-b1ng/issue/HAN-202)
- [ChatGPT 自定义 MCP](https://help.openai.com/en/articles/12584461-connecting-custom-mcp-servers-in-chatgpt)
- [Grok Connectors](https://docs.x.ai/grok/connectors)
- [豆包开放平台](https://open.doubao.com/document)
