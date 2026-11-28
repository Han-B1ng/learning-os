---
id: INTEGRATION-MCP
status: CONFIRMED
scope: integration
read_when: ["mcp-design","tool-discovery","ai-spike"]
requires: ["INTEGRATION-API"]
decisions: ["DEC-017","DEC-018","DEC-027"]
---

# MCP 适配与按需读取

## 确认方向

MCP 是日常 AI 的薄业务适配层。工具围绕业务意图组织，调用 Java Service。复杂操作先找稳定资源 ID，避免按模糊名称直接写入。快速捕获应明确目标空间，尽量只需标题。回执包含实际结果、资源 ID、空间和必要的版本、状态及链接。

用精简工具集、授权过滤、摘要、分页、局部读取和返回预算控制上下文。首期只验证核心读写，中期按业务需要分组，后期研究渐进发现、Tool Search、延迟加载。不会话级默认注入整个 Workspace。MCP tools/list 分页和 list_changed 本身无法保证客户端按需把工具加载到模型上下文。

## PROPOSED

优先验证 Spring AI MCP Server（Spring MVC / Streamable HTTP）。候选类别为 Discovery、Capture、Execution、Organization、Insight、Administration。首批工具候选为 list_workspaces、get_knowledge_tree、search_tasks、capture_inbox、update_task。按意图选用 workspace_id、node_id、depth、limit、cursor、fields 等输入，控制描述和输出体积。MCP 传输与前端 SSE 通知独立。

## 验证

**TO_VERIFY** 测量工具数、返回体积、调用次数、任务完成与授权正确性。客户端能否读写、按需发现、清楚返回失败和撤销授权需要独立实测。初期集成在 Spring Boot，额外服务、模型网关和调度引擎暂缓。

## 资料与关联

- [普通 AI 连接](AI_CONNECTIONS.md)
- [Spring AI MCP](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-server-boot-starter-docs.html)
- [MCP 工具规范](https://modelcontextprotocol.io/specification/2025-11-25/server/tools)
- [Linear MCP](https://linear.app/docs/mcp)
- [GitHub MCP Server](https://github.com/github/github-mcp-server)
