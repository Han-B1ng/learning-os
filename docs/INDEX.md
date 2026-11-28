# 全局文档索引

工程资料当前处于 V0.0 本地评审阶段。`CONFIRMED` 表示设计方向已确认。正文中的候选、待验证和远期能力按各自状态理解。

- [README](../README.md) 介绍项目定位与当前工程状态。
- [根 AGENTS](../AGENTS.md) 规定执行、授权和交付边界。
- [机器索引](index.yaml) 提供可按任务读取的文档注册信息。
- [文档规范](AGENTS.md)、[前端规范](../frontend/AGENTS.md)、[后端规范](../backend/AGENTS.md) 在修改相应目录前阅读。

## 架构决策

通过专项索引查看 DEC 编号、局部修订及历史。 [ADR 专项索引](decisions/INDEX.md)

<details>
<summary>查看已注册的 ADR</summary>

| ID | 文档 | 状态 | 职责范围 |
| --- | --- | --- | --- |
| `DEC-001` | [独立部署策略](decisions/DEC-001-deployment-strategy.md) | CONFIRMED | 部署 |
| `DEC-002` | [Java 后端](decisions/DEC-002-backend-language.md) | CONFIRMED | 后端 |
| `DEC-003` | [Supabase PostgreSQL](decisions/DEC-003-database.md) | CONFIRMED | 数据库 |
| `DEC-004` | [MyBatis-Plus 数据访问](decisions/DEC-004-data-access.md) | CONFIRMED | 后端数据访问 |
| `DEC-005` | [Flyway 数据库迁移](decisions/DEC-005-database-migration.md) | CONFIRMED | 数据库迁移 |
| `DEC-006` | [Spring Boot 后端框架](decisions/DEC-006-backend-framework.md) | CONFIRMED | 后端 |
| `DEC-007` | [Maven 构建](decisions/DEC-007-build-tool.md) | CONFIRMED | 构建 |
| `DEC-008` | [Docker Compose 与 Nginx](decisions/DEC-008-deployment-stack.md) | CONFIRMED | 部署 |
| `DEC-009` | [知识树与图谱映射](decisions/DEC-009-knowledge-tree.md) | CONFIRMED | 学习领域 |
| `DEC-010` | [自定义任务工作流](decisions/DEC-010-task-workflow.md) | CONFIRMED | 学习任务 |
| `DEC-011` | [学习板块配置](decisions/DEC-011-module-configuration.md) | CONFIRMED | 学习板块 |
| `DEC-012` | [图谱任务统计](decisions/DEC-012-graph-statistics.md) | CONFIRMED | 知识图谱 |
| `DEC-013` | [个人 Workspace 与协作演进](decisions/DEC-013-workspace-model.md) | CONFIRMED | Workspace |
| `DEC-014` | [Web 前端技术栈](decisions/DEC-014-frontend-stack.md) | CONFIRMED | 前端 |
| `DEC-015` | [桌面应用路线](decisions/DEC-015-desktop-application.md) | CONFIRMED | 客户端 |
| `DEC-016` | [图谱渲染引擎](decisions/DEC-016-graph-engine.md) | CONFIRMED | 知识图谱 |
| `DEC-017` | [普通对话与 MCP 接入](decisions/DEC-017-ai-integration.md) | CONFIRMED | AI 接入 |
| `DEC-018` | [仓库与应用架构](decisions/DEC-018-repository-architecture.md) | CONFIRMED | 工程架构 |
| `DEC-019` | [AI 协作与交接](decisions/DEC-019-ai-collaboration.md) | CONFIRMED | 工程协作 |
| `DEC-020` | [GitHub Flow 与 PR 审查](decisions/DEC-020-git-workflow.md) | CONFIRMED | 版本控制 |
| `DEC-021` | [质量验证与人工验收](decisions/DEC-021-quality-assurance.md) | CONFIRMED | 质量保障 |
| `DEC-022` | [垂直切片与版本路线](decisions/DEC-022-development-strategy.md) | CONFIRMED | 开发路线 |
| `DEC-023` | [自由规划与版本范围](decisions/DEC-023-product-scope-and-roadmap.md) | CONFIRMED | 产品与路线 |
| `DEC-024` | [多空间、Inbox 与学习活动](decisions/DEC-024-workspace-inbox-and-learning-activity.md) | CONFIRMED | 领域规则 |
| `DEC-025` | [正式认证与数据库边界](decisions/DEC-025-auth-and-database-boundaries.md) | CONFIRMED | 认证与数据 |
| `DEC-026` | [渐进模块化单体与 SSE 通知](decisions/DEC-026-modular-monolith-and-sse.md) | CONFIRMED | 系统架构 |
| `DEC-027` | [独立 AI 连接与首个外部笔记适配器](decisions/DEC-027-ai-connections-and-notes.md) | CONFIRMED | 生态集成 |
| `DEC-028` | [本地优先与 Linear 增量记录](decisions/DEC-028-local-first-and-linear-activity.md) | CONFIRMED | 工程协作 |

</details>

## 产品

定位、产品原则、需求范围和版本计划。

| ID | 文档 | 状态 | 何时阅读 |
| --- | --- | --- | --- |
| `PRODUCT-OVERVIEW` | [产品定位](product/OVERVIEW.md) | CONFIRMED | 理解用户、核心价值及产品边界。 |
| `PRODUCT-PRINCIPLES` | [产品核心原则](product/PRINCIPLES.md) | CONFIRMED | 评审体验、自主性与 AI 协作取舍。 |
| `PRODUCT-REQUIREMENTS` | [功能范围](product/REQUIREMENTS.md) | CONFIRMED | 核对五个系统、核心视图与首版边界。 |
| `PRODUCT-ROADMAP` | [版本路线](product/ROADMAP.md) | CONFIRMED | 核对版本目标、固定边界与验证顺序。 |

## 领域

学习结构、任务模型、工作流及统计规则。

| ID | 文档 | 状态 | 何时阅读 |
| --- | --- | --- | --- |
| `DOMAIN-AUDIT` | [操作、学习记录与审计](domain/AUDIT.md) | CONFIRMED | 区分操作追溯、学习记录和主动审计。 |
| `DOMAIN-GRAPH` | [知识图谱与统计](domain/GRAPH.md) | CONFIRMED | 核对有效主任务、汇总、状态和图谱视图。 |
| `DOMAIN-KNOWLEDGE-TREE` | [学习知识树](domain/KNOWLEDGE_TREE.md) | CONFIRMED | 定义知识节点、层级、引用和移动。 |
| `DOMAIN-PLANNING` | [自主学习规划](domain/PLANNING.md) | CONFIRMED | 区分任务日期和未来的 Cycle、Milestone、Timeline。 |
| `DOMAIN-TASK` | [学习任务与 Inbox](domain/TASK.md) | CONFIRMED | 定义任务归属、Inbox、父子关系与可选属性。 |
| `DOMAIN-WORKFLOW` | [工作流、模板与字段](domain/WORKFLOW.md) | CONFIRMED | 定义状态语义、继承、覆盖与模板。 |
| `DOMAIN-WORKSPACE` | [工作空间](domain/WORKSPACE.md) | CONFIRMED | 核对空间归属、跨空间限制与隔离。 |

## 数据库

逻辑模型、数据完整性与 Flyway。

| ID | 文档 | 状态 | 何时阅读 |
| --- | --- | --- | --- |
| `DATABASE-CONSTRAINTS` | [数据完整性与资源生命周期](database/CONSTRAINTS.md) | CONFIRMED | 核对完整性、生命周期及并发边界。 |
| `DATABASE-MIGRATIONS` | [Flyway 迁移规范](database/MIGRATIONS.md) | CONFIRMED | 评审 Flyway 版本、迁移角色与验证。 |
| `DATABASE-OVERVIEW` | [数据库逻辑模型](database/OVERVIEW.md) | CONFIRMED | 查看身份映射、业务 ID 和逻辑数据模型。 |

## 架构

系统边界、前后端、部署和演进。

| ID | 文档 | 状态 | 何时阅读 |
| --- | --- | --- | --- |
| `ARCHITECTURE-BACKEND` | [Java 后端架构](architecture/BACKEND.md) | CONFIRMED | 定位后端接口、业务规则、事务与持久层职责。 |
| `ARCHITECTURE-DEPLOYMENT` | [独立部署架构](architecture/DEPLOYMENT.md) | CONFIRMED | 核对独立部署、环境隔离和代理边界。 |
| `ARCHITECTURE-EXTENSIBILITY` | [架构演进边界](architecture/EXTENSIBILITY.md) | CONFIRMED | 核对后续扩展何时进入工程范围。 |
| `ARCHITECTURE-FRONTEND` | [Web 前端架构](architecture/FRONTEND.md) | CONFIRMED | 定位前端状态、缓存、SSE 和本地计算职责。 |
| `ARCHITECTURE-MODULES` | [Java 模块边界](architecture/MODULES.md) | CONFIRMED | 评审 Java 模块职责与依赖。 |
| `ARCHITECTURE-OVERVIEW` | [系统架构](architecture/OVERVIEW.md) | CONFIRMED | 了解客户端、服务、数据和外部入口边界。 |
| `ARCHITECTURE-TECH-STACK` | [技术选型](architecture/TECH_STACK.md) | CONFIRMED | 核对已选定技术与待验证候选。 |

## 集成

业务入口、外部服务及授权。

| ID | 文档 | 状态 | 何时阅读 |
| --- | --- | --- | --- |
| `INTEGRATION-AI-CONNECTIONS` | [日常 AI 连接](integration/AI_CONNECTIONS.md) | CONFIRMED | 评审连接生命周期、平台实测和撤权。 |
| `INTEGRATION-API` | [统一业务 API](integration/API.md) | CONFIRMED | 评审 REST、OpenAPI 和调用契约。 |
| `INTEGRATION-AUTHORIZATION` | [AI 业务授权与操作追溯](integration/AUTHORIZATION.md) | CONFIRMED | 核对 AI 权限、风险控制和操作追溯。 |
| `INTEGRATION-MCP` | [MCP 适配与按需读取](integration/MCP.md) | CONFIRMED | 设计少量工具、渐进发现和按需数据读取。 |
| `INTEGRATION-NOTION` | [外部笔记集成与 Notion](integration/NOTION.md) | CONFIRMED | 了解 Notion 与其他外部笔记服务的接入边界。 |

## 设计

设计系统、研究和交互。

| ID | 文档 | 状态 | 何时阅读 |
| --- | --- | --- | --- |
| `DESIGN-INTERACTION` | [导航与交互设计](design/INTERACTION.md) | CONFIRMED | 设计导航、快速捕获与图谱交互。 |
| `DESIGN-PRINCIPLES` | [设计系统与体验原则](design/PRINCIPLES.md) | CONFIRMED | 核对设计令牌、主题和可访问性方向。 |
| `DESIGN-REFERENCES` | [设计参考与 Linear 工程研究](design/REFERENCES.md) | CONFIRMED | 定位参考产品、Linear 研究及验证资料。 |

## 工程

协作、Git、测试、安全与验收。

| ID | 文档 | 状态 | 何时阅读 |
| --- | --- | --- | --- |
| `ENGINEERING-ACCEPTANCE` | [验收与完成标准](engineering/ACCEPTANCE.md) | CONFIRMED | 核对 Definition of Done 及人工验收。 |
| `ENGINEERING-COLLABORATION` | [协作与 Linear 执行](engineering/COLLABORATION.md) | CONFIRMED | 按实际进度管理协作、Linear Activity 与交接。 |
| `ENGINEERING-GIT` | [Git、Worktree 与评审流程](engineering/GIT.md) | CONFIRMED | 核对本地流程、分支、评审与远程授权。 |
| `ENGINEERING-SECURITY` | [安全边界与纵深防御](engineering/SECURITY.md) | CONFIRMED | 核对空间权限、远程访问与数据库安全。 |
| `ENGINEERING-TESTING` | [测试与环境隔离](engineering/TESTING.md) | CONFIRMED | 制定风险分级测试、环境隔离与证据范围。 |

## 按任务阅读

按实际改动匹配所有相关路由。先合并必要阅读与已触发的条件项，再递归展开必要依赖。同一 ID 只读一次。表中的条件增读叠加下节的通用风险增读。

| 任务 | 路由 | 必要阅读 | 条件增读 |
| --- | --- | --- | --- |
| 产品范围或路线变化 | `product_change` | [PRODUCT-REQUIREMENTS](product/REQUIREMENTS.md)、[PRODUCT-PRINCIPLES](product/PRINCIPLES.md) | `release_scope` → [PRODUCT-ROADMAP](product/ROADMAP.md)、[ENGINEERING-ACCEPTANCE](engineering/ACCEPTANCE.md)；`user_interface` → [DESIGN-PRINCIPLES](design/PRINCIPLES.md)、[DESIGN-INTERACTION](design/INTERACTION.md)；`decision_revision` → [DEC-023](decisions/DEC-023-product-scope-and-roadmap.md) |
| 任务、Inbox 或工作流 | `task_management` | [DOMAIN-TASK](domain/TASK.md)、[DOMAIN-WORKFLOW](domain/WORKFLOW.md)、[DOMAIN-WORKSPACE](domain/WORKSPACE.md) | `user_interface` → [DESIGN-INTERACTION](design/INTERACTION.md)；`statistics` → [DEC-024](decisions/DEC-024-workspace-inbox-and-learning-activity.md) |
| 知识树、板块或引用 | `knowledge_management` | [DOMAIN-KNOWLEDGE-TREE](domain/KNOWLEDGE_TREE.md) | `user_interface` → [DESIGN-INTERACTION](design/INTERACTION.md)；`database_integrity` → [DATABASE-OVERVIEW](database/OVERVIEW.md)；`statistics` → [DEC-024](decisions/DEC-024-workspace-inbox-and-learning-activity.md) |
| 图谱呈现与统计 | `graph_visualization` | [DOMAIN-GRAPH](domain/GRAPH.md) | `user_interface` → [ARCHITECTURE-FRONTEND](architecture/FRONTEND.md)、[DESIGN-INTERACTION](design/INTERACTION.md)；`statistics` → [DEC-012](decisions/DEC-012-graph-statistics.md)、[DEC-024](decisions/DEC-024-workspace-inbox-and-learning-activity.md)；`cross_module` → [ARCHITECTURE-BACKEND](architecture/BACKEND.md) |
| 数据库结构、约束或迁移 | `database_change` | [DATABASE-OVERVIEW](database/OVERVIEW.md)、[DATABASE-CONSTRAINTS](database/CONSTRAINTS.md)、[DATABASE-MIGRATIONS](database/MIGRATIONS.md) | `database_integrity` → [DEC-005](decisions/DEC-005-database-migration.md)、[DEC-025](decisions/DEC-025-auth-and-database-boundaries.md)；`authorization` → [DEC-025](decisions/DEC-025-auth-and-database-boundaries.md) |
| 后端业务实现 | `backend_development` | [ARCHITECTURE-BACKEND](architecture/BACKEND.md) | `external_service` → [ARCHITECTURE-DEPLOYMENT](architecture/DEPLOYMENT.md)；`realtime` → [DEC-026](decisions/DEC-026-modular-monolith-and-sse.md) |
| 前端功能与组件 | `frontend_development` | [ARCHITECTURE-FRONTEND](architecture/FRONTEND.md)、[DESIGN-PRINCIPLES](design/PRINCIPLES.md) | `user_interface` → [DESIGN-INTERACTION](design/INTERACTION.md)；`realtime` → [DEC-026](decisions/DEC-026-modular-monolith-and-sse.md) |
| 公共 REST 或接口契约 | `api_change` | [INTEGRATION-API](integration/API.md) | `realtime` → [DEC-026](decisions/DEC-026-modular-monolith-and-sse.md)；`external_service` → [INTEGRATION-NOTION](integration/NOTION.md) |
| MCP 工具与 AI 连接 | `mcp_integration` | [INTEGRATION-MCP](integration/MCP.md)、[INTEGRATION-AUTHORIZATION](integration/AUTHORIZATION.md) | `public_api` → [DEC-027](decisions/DEC-027-ai-connections-and-notes.md)；`external_service` → [INTEGRATION-AI-CONNECTIONS](integration/AI_CONNECTIONS.md)；`decision_revision` → [DEC-017](decisions/DEC-017-ai-integration.md)、[DEC-027](decisions/DEC-027-ai-connections-and-notes.md) |
| 权限、认证或数据安全 | `security_change` | [ENGINEERING-SECURITY](engineering/SECURITY.md)、[INTEGRATION-AUTHORIZATION](integration/AUTHORIZATION.md)、[DOMAIN-WORKSPACE](domain/WORKSPACE.md) | `authorization` → [DEC-025](decisions/DEC-025-auth-and-database-boundaries.md)、[DEC-027](decisions/DEC-027-ai-connections-and-notes.md)；`decision_revision` → [DEC-025](decisions/DEC-025-auth-and-database-boundaries.md)、[DEC-027](decisions/DEC-027-ai-connections-and-notes.md) |
| 环境、部署或发布准备 | `deployment` | [ARCHITECTURE-DEPLOYMENT](architecture/DEPLOYMENT.md)、[ENGINEERING-GIT](engineering/GIT.md) | `external_service` → [INTEGRATION-AI-CONNECTIONS](integration/AI_CONNECTIONS.md)；`realtime` → [DEC-026](decisions/DEC-026-modular-monolith-and-sse.md) |
| 文档、入口或 ADR 维护 | `documentation` | [ENGINEERING-COLLABORATION](engineering/COLLABORATION.md) | `decision_revision` → [DEC-018](decisions/DEC-018-repository-architecture.md)、[ENGINEERING-ACCEPTANCE](engineering/ACCEPTANCE.md)；`release_scope` → [PRODUCT-ROADMAP](product/ROADMAP.md) |
| 代码或设计评审 | `code_review` | [ENGINEERING-GIT](engineering/GIT.md)、[ENGINEERING-ACCEPTANCE](engineering/ACCEPTANCE.md) | `decision_revision` → [ARCHITECTURE-OVERVIEW](architecture/OVERVIEW.md)；`user_interface` → [DESIGN-PRINCIPLES](design/PRINCIPLES.md) |

### 风险增读

| 触发项 | 何时触发 | 通用增读 |
| --- | --- | --- |
| `database_integrity` | schema、查询数据约束、迁移或持久化行为变化 | [DATABASE-CONSTRAINTS](database/CONSTRAINTS.md)、[DATABASE-MIGRATIONS](database/MIGRATIONS.md)、[ENGINEERING-TESTING](engineering/TESTING.md) |
| `public_api` | 外部可见请求、响应、错误或入口契约变化 | [INTEGRATION-API](integration/API.md)、[ENGINEERING-TESTING](engineering/TESTING.md) |
| `authorization` | 身份、授权、空间隔离、审计或受控 AI 写入 | [DOMAIN-WORKSPACE](domain/WORKSPACE.md)、[INTEGRATION-AUTHORIZATION](integration/AUTHORIZATION.md)、[ENGINEERING-SECURITY](engineering/SECURITY.md) |
| `cross_module` | 跨模块规则、事务、依赖或数据流变化 | [ARCHITECTURE-MODULES](architecture/MODULES.md)、[ENGINEERING-TESTING](engineering/TESTING.md) |
| `statistics` | 任务统计资格、汇总、分母、状态语义或筛选统计变化 | [DOMAIN-GRAPH](domain/GRAPH.md)、[ENGINEERING-TESTING](engineering/TESTING.md) |
| `user_interface` | 改动面向用户的视图、组件、交互或无障碍 | — |
| `realtime` | 改动变更通知、缓存刷新、断线重连或事件契约 | [ARCHITECTURE-FRONTEND](architecture/FRONTEND.md)、[INTEGRATION-API](integration/API.md) |
| `external_service` | 改动外部平台、第三方服务或连接兼容性 | — |
| `decision_revision` | 新增、局部修订或替代架构决策 | — |
| `release_scope` | 改动版本目标、验收范围或发布前提 | [PRODUCT-ROADMAP](product/ROADMAP.md) |

没匹配到路由时，通过 `scope` 和 `read_when` 找最相关的专题，再展开依赖及风险阅读。新增或修订 ADR 时，从专项索引补读受影响的原决定和现有修订。

## 维护

各文档 Front Matter 是注册元数据的唯一来源。变更文件路径、ID、状态或依赖时，先修改源文档，再同步机器索引与本页；路由和读取策略按实际任务单独维护。必要依赖来自 `requires`，ADR 使用现有 `depends_on`。普通链接、关联 ADR 与修订关系按需追溯。发现冲突时记录双方来源、影响与待确认事项。

交付前校验 YAML、唯一 ID、注册覆盖、导航路径与状态、路由引用、依赖环及风险增读。 [文档维护规则](AGENTS.md)
