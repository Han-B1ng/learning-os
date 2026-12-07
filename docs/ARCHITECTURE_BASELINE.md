# V1 架构基线

本文整合 Learning OS V1 当前实际生效的后端、数据、认证安全、MCP 协议与前端架构决策。

## 一、后端模块化单体（Spring Boot 3.4 / Java 21）

后端按业务域划分为严格隔离的模块包：`activity`、`graph`、`identity`、`knowledge`、`mcp`、`task`、`workflow`、`workspace`，以及基础设施包 `common`。

- **单向依赖与接口隔离**：
  - `com.learningos.common..` 仅承载 ID 生成、身份上下文、MyBatis-Plus 配置与通用 Web 异常，严禁依赖任何业务模块。
  - 平行领域模块之间严禁直接引用对方的 `.mapper.`、`.entity.`、`.service.` 或 `.controller.`，跨模块协作统一通过 `.api.` 接口及公开 DTO/VO。
  - `mcp` 作为协议适配层，可调用各业务模块的 `.service.`/`.api.`/`.dto.`/`.vo.`，但严禁越层访问其他模块的 `.mapper.` 或 `.entity.`。
- **Controller 轻薄与鉴权下沉**：所有 `@RestController` 仅负责协议映射与请求转发，严禁注入 `*Mapper` 或 `WorkspaceAccessApi`；除 `/mcp` 外全部挂在 `/api/v1/**` 下。
- **Graph 模块严格只读**：`com.learningos.graph..` 仅提供只读聚合查询，禁止写 HTTP 映射与写 SQL。

## 二、数据层与并发一致性（PostgreSQL 16 + Flyway + MyBatis-Plus）

- **UUID v7 主键**：应用侧通过 `UuidV7IdentifierGenerator` 生成时间有序 UUID v7，实体标注 `@TableId(type = IdType.INPUT)` 并由 `LearningOsMetaObjectHandler` 自动填充 `id`、`createdAt`、`updatedAt`。
- **树结构并发防环与乐观锁**：知识树采用邻接表 + PostgreSQL 递归 CTE 查询；节点移动等结构变更在事务内获取 `pg_advisory_xact_lock`（事务级锁，兼容连接池事务模式）防止并发成环；核心可变实体（Workspace、KnowledgeNode、Task）统一使用 `version` 乐观锁防并发覆盖。
- **不可变迁移与安全 SQL**：Flyway 管理 `V001..V005` 迁移脚本，历史脚本 SHA-256 锁定不可篡改，严禁触碰 `auth.`/`storage.`/`realtime.` 等平台 schema；MyBatis Mapper 全面参数化绑定，零容忍 `${` 拼接。
- **Supabase 双连接边界**：
  - Flyway 迁移走直连或 **Session Pooler（5432）**，以支持会话级锁与事务 DDL；
  - 应用运行时可走 **Transaction Pooler（6543）** 并启用 `prepareThreshold=0` 禁用服务端预处理语句缓存。
  - 生产库角色权限与 RLS 加固见 `deploy/supabase/00_init_roles_and_hardening.sql`。

## 三、身份认证与安全边界

- **生产口令会话（`prod`）**：启用 `OwnerSessionCurrentUserProvider`，通过 HMAC-SHA256 签名会话 Cookie（`HttpOnly`、`Secure`、`SameSite=Lax`、`Path=/api`）维护单人所有者会话；`/api/v1/auth/unlock` 按客户端 IP 实施内存滑动窗口限流；写请求强制校验可信 `Origin`/`Referer`。
- **开发测试身份隔离（`dev` / `test`）**：`FixedTestCurrentUserProvider` 严格限定 `@Profile("(dev | test) & !prod")`，生产环境绝不装配。
- **REST 与 MCP 通道隔离**：`AiTokenRestRejectionFilter` 拒绝携带 `los_ai_` 令牌访问常规 REST 接口；MCP 端点拒绝浏览器会话 Cookie。

## 四、自研轻量 MCP 适配层

- **协议形态**：在 `/mcp` 上自研轻量 Streamable HTTP JSON-RPC 2.0 端点，不引入重型外部 AI 框架依赖。
- **最小授权模型**：AI 连接（`ai_connections`）签发前缀为 `los_ai_` 的一次性明文令牌（库内仅存 SHA-256 摘要），绑定显式 `workspaceIds` 与细粒度权限集合（`read`、`capture`、`write`、`organize`）。
- **工具安全契约**：`McpToolRegistry` 集中定义精选工具与 OpenAI 兼容 JSON Schema（总序列化体积受限以控制上下文开销）；除 `list_workspaces` 外全部强制校验 `workspaceId`；严禁向 AI 暴露永久删除或授权变更能力。

## 五、前端架构（Vue 3 + TypeScript + Vite）

- **状态分层**：
  - **TanStack Vue Query**（`src/api/queries.ts`）是唯一服务端数据缓存源，统一管理失效刷新与乐观更新；
  - **Pinia**（`src/stores/`）仅保存纯客户端 UI 状态与会话壳状态，禁止直接导入业务实体 API 请求模块。
- **契约与模块边界**：
  - `axios` 仅允许在 `src/api/client.ts` 导入；视图、模块与组件禁止裸调 `fetch('/api/...')`；
  - `src/api/types.ts` 与 `backend/openapi.json` 保持字段级同步（由单测强制校验）；
  - `src/components/` 为无业务依赖的共享 UI 组件层，仅可引用 `src/shared/` 与 `src/api/types`，禁止反向引用 `src/modules/` 或 `src/views/`；
  - `@antv/g6` 严格封装在 `src/modules/graph/` 适配层内，业务逻辑通过引擎无关的图谱语义模型交互。
