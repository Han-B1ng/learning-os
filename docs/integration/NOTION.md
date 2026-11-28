---
id: INTEGRATION-NOTION
status: CONFIRMED
scope: integration
read_when: ["external-notes","notion-adapter"]
requires: ["INTEGRATION-API","DOMAIN-TASK"]
decisions: ["DEC-017","DEC-023","DEC-027"]
---

# 外部笔记集成与 Notion

## 数据权威与适配器

Notion 是首个外部笔记适配器。学习树、任务、进度和图谱由 Learning OS 管理，外部笔记可承载长文、资料和成果归档。核心任务保留 Markdown 描述和基础记录。采用通用 External Resource 作为关联方向，任务或节点可以链接多个资源，避免让 Notion 页 ID 成为核心模型字段。外部链接与读取权限分别判断。

## 分阶段接入

1. 仅保留外部链接，可独立于第三方 API 使用。
2. 用户明确授权后验证 Notion 搜索、指定读取和主动归档，以按需访问为默认行为。撤权后核心业务可独立使用。
3. **FUTURE** 逐步研究其他主流笔记服务。Obsidian、Apple Notes、OneNote、Evernote、Joplin、Logseq 是候选示例。根据实际用户价值、接口与权限、成本逐个平台确定。有限同步亦须单独验证。

首期不做双向全量同步、默认复制整库或复杂插件平台。**TO_VERIFY** External Resource 结构、权限撤销、元数据粒度、授权搜索及写入结果。各平台接入路径可能采用官方 API、MCP、本地文件或插件，按能力实测。

## 资料与关联

- [Notion MCP](https://developers.notion.com/docs/mcp)
- [AI 授权](AUTHORIZATION.md)
