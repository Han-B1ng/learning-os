# 决策索引

V0.0 设计与工程准备阶段确认的 31 项决策。决策日期为 2026-11-28。技术验证与详细设计事项见各 ADR 的 Verification。

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [Notion 设计讨论](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)

| 编号 | 标题 | 状态 | 相对路径 |
| --- | --- | --- | --- |
| DEC-001 | 独立部署策略 | CONFIRMED | [DEC-001-deployment-strategy.md](./DEC-001-deployment-strategy.md) |
| DEC-002 | Java 后端 | CONFIRMED | [DEC-002-backend-language.md](./DEC-002-backend-language.md) |
| DEC-003 | Supabase PostgreSQL | CONFIRMED | [DEC-003-database.md](./DEC-003-database.md) |
| DEC-004 | MyBatis-Plus 数据访问 | CONFIRMED | [DEC-004-data-access.md](./DEC-004-data-access.md) |
| DEC-005 | Flyway 数据库迁移 | CONFIRMED | [DEC-005-database-migration.md](./DEC-005-database-migration.md) |
| DEC-006 | Spring Boot 后端框架 | CONFIRMED | [DEC-006-backend-framework.md](./DEC-006-backend-framework.md) |
| DEC-007 | Maven 构建 | CONFIRMED | [DEC-007-build-tool.md](./DEC-007-build-tool.md) |
| DEC-008 | Docker Compose 与 Nginx | CONFIRMED | [DEC-008-deployment-stack.md](./DEC-008-deployment-stack.md) |
| DEC-009 | 知识树与图谱映射 | CONFIRMED | [DEC-009-knowledge-tree.md](./DEC-009-knowledge-tree.md) |
| DEC-010 | 自定义任务工作流 | CONFIRMED | [DEC-010-task-workflow.md](./DEC-010-task-workflow.md) |
| DEC-011 | 学习板块配置 | CONFIRMED | [DEC-011-module-configuration.md](./DEC-011-module-configuration.md) |
| DEC-012 | 图谱任务统计 | CONFIRMED | [DEC-012-graph-statistics.md](./DEC-012-graph-statistics.md) |
| DEC-013 | 个人 Workspace 与协作演进 | CONFIRMED | [DEC-013-workspace-model.md](./DEC-013-workspace-model.md) |
| DEC-014 | Web 前端技术栈 | CONFIRMED | [DEC-014-frontend-stack.md](./DEC-014-frontend-stack.md) |
| DEC-015 | 桌面应用路线 | CONFIRMED | [DEC-015-desktop-application.md](./DEC-015-desktop-application.md) |
| DEC-016 | 图谱渲染引擎 | CONFIRMED | [DEC-016-graph-engine.md](./DEC-016-graph-engine.md) |
| DEC-017 | 普通对话与 MCP 接入 | CONFIRMED | [DEC-017-ai-integration.md](./DEC-017-ai-integration.md) |
| DEC-018 | 仓库与应用架构 | CONFIRMED | [DEC-018-repository-architecture.md](./DEC-018-repository-architecture.md) |
| DEC-019 | AI 协作与交接 | CONFIRMED | [DEC-019-ai-collaboration.md](./DEC-019-ai-collaboration.md) |
| DEC-020 | GitHub Flow 与 PR 审查 | CONFIRMED | [DEC-020-git-workflow.md](./DEC-020-git-workflow.md) |
| DEC-021 | 质量验证与人工验收 | CONFIRMED | [DEC-021-quality-assurance.md](./DEC-021-quality-assurance.md) |
| DEC-022 | 垂直切片与版本路线 | CONFIRMED | [DEC-022-development-strategy.md](./DEC-022-development-strategy.md) |
| DEC-023 | 自由规划与版本范围 | CONFIRMED | [DEC-023-product-scope-and-roadmap.md](./DEC-023-product-scope-and-roadmap.md) |
| DEC-024 | 多空间、Inbox 与学习活动 | CONFIRMED | [DEC-024-workspace-inbox-and-learning-activity.md](./DEC-024-workspace-inbox-and-learning-activity.md) |
| DEC-025 | 正式认证与数据库边界 | CONFIRMED | [DEC-025-auth-and-database-boundaries.md](./DEC-025-auth-and-database-boundaries.md) |
| DEC-026 | 渐进模块化单体与 SSE 通知 | CONFIRMED | [DEC-026-modular-monolith-and-sse.md](./DEC-026-modular-monolith-and-sse.md) |
| DEC-027 | 独立 AI 连接与首个外部笔记适配器 | CONFIRMED | [DEC-027-ai-connections-and-notes.md](./DEC-027-ai-connections-and-notes.md) |
| DEC-028 | 本地优先与 Linear 增量记录 | CONFIRMED | [DEC-028-local-first-and-linear-activity.md](./DEC-028-local-first-and-linear-activity.md) |
| DEC-029 | 精简评审与测试流程 | CONFIRMED | [DEC-029-lightweight-review-process.md](./DEC-029-lightweight-review-process.md) |
| DEC-030 | 领域模型基线 | CONFIRMED | [DEC-030-domain-model-baseline.md](./DEC-030-domain-model-baseline.md) |
| DEC-031 | Linear 执行流与 Obsidian 视图首版增强基线 | CONFIRMED | [DEC-031-linear-obsidian-v1-enhancements.md](./DEC-031-linear-obsidian-v1-enhancements.md) |

## 当前口径与历史修订

DEC-001 至 DEC-022 保留初始记录。下表所列为局部修订，适用时采用后续 ADR，其余原决定继续有效。新 ADR 使用 `amends` 标记局部范围；将来若有整项替代，再使用 `supersedes` 并标记原记录 `SUPERSEDED`。本次没有整项替代。

| 新 ADR | 原 ADR | 调整范围 |
| --- | --- | --- |
| DEC-023 | DEC-022 | 自由规划、首版范围和 V0.5 生态互通。 |
| DEC-024 | DEC-009、010、011、012、013 | 开放嵌套、任务范围、配置、Inbox 统计例外、复习与多空间。 |
| DEC-025 | DEC-003、005、013、022 | 正式认证后置、安全边界、UUID v7、逻辑数据模型、回收站及迁移规则。 |
| DEC-026 | DEC-014、018 | Vue Query、SSE、客户端计算与模块化单体的演进。 |
| DEC-027 | DEC-017、018 | 精简工具、渐进发现、独立授权与 Notion 优先。 |
| DEC-028 | DEC-019、020、021 | Local-first、分阶段 Linear Activity 与验收证据。 |
| DEC-030 | DEC-009、010、012、024、025 | 根不持久化、状态 category、Inbox 建模、子树聚合统计与并发防环。 |
| DEC-031 | DEC-009、010、016、023、024、026、030 | 空间级任务编号、先修阻塞、Snooze、收藏与固定坐标、1~2 跳局部图谱、双链反链、自定义视图及前端性能边界。 |
| DEC-029 | DEC-019、020、021、028 | 测试按风险分档、两档验收、两类 Activity、直接 PR 与按风险合并。 |

`CONFIRMED` 表示设计决定已确认。候选、待实测与未来扩展见各文档具体条目。
