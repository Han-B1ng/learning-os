# V3.7 架构基线

本文整合 Learning OS V3.7（含多用户 JWT 会话加固、团队协作 RBAC 与分组、Web `⌘K` 全文搜索、Markdown ZIP 导入导出、PWA、31 MCP 工具 + 官方 `SKILL.md`、艾宾浩斯智能间隔重复与学习复盘摘要，以及双平台 Tauri 桌面端）当前实际生效的架构决策。

## 一、后端模块化单体（Spring Boot 3.4 / Java 21）

后端按业务域划分为严格隔离的模块包：`activity`、`graph`、`identity`、`integration`、`knowledge`、`mcp`、`planning`、`task`、`workflow`、`workspace`，以及基础设施包 `common`。

- **单向依赖与接口隔离**：
  - `com.learningos.common..` 仅承载 ID 生成、身份上下文、MyBatis-Plus 配置与通用 Web 异常，严禁依赖任何业务模块。
  - 平行领域模块之间严禁直接引用对方的 `.mapper.`、`.entity.`、`.service.` 或 `.controller.`，跨模块协作统一通过 `.api.` 接口及公开 DTO/VO。
  - `mcp` 作为协议适配层，可调用各业务模块的 `.service.`/`.api.`/`.dto.`/`.vo.`，但严禁越层访问其他模块的 `.mapper.` 或 `.entity.`。
- **Controller 轻薄与鉴权下沉**：所有 `@RestController` 仅负责协议映射与请求转发，严禁注入 `*Mapper` 或 `WorkspaceAccessApi`；除 `/mcp` 外全部挂在 `/api/v1/**` 下。
- **Graph 模块严格只读**：`com.learningos.graph..` 仅提供只读聚合查询，禁止写 HTTP 映射与写 SQL。

## 二、数据层与并发一致性（PostgreSQL 16 + Flyway + MyBatis-Plus）

- **UUID v7 主键**：应用侧通过 `UuidV7IdentifierGenerator` 生成时间有序 UUID v7，实体标注 `@TableId(type = IdType.INPUT)` 并由 `LearningOsMetaObjectHandler` 自动填充 `id`、`createdAt`、`updatedAt`。
- **树结构并发防环与乐观锁**：知识树采用邻接表 + PostgreSQL 递归 CTE 查询；节点移动等结构变更在事务内获取 `pg_advisory_xact_lock`（事务级锁，兼容连接池事务模式）防止并发成环；核心可变实体（Workspace、KnowledgeNode、Task）统一使用 `version` 乐观锁防并发覆盖。
- **不可变迁移与安全 SQL**：Flyway 管理 `V001..V009` 迁移脚本（`V009` 引入团队 `teams`、团队成员 `team_members`、工作区分组 `workspace_groups`、任务指派 `assignee_user_id` 与复习人 `reviewer_user_id`），历史脚本 SHA-256 锁定不可篡改，严禁触碰 `auth.`/`storage.`/`realtime.` 等平台 schema；MyBatis Mapper 全面参数化绑定，零容忍 `${` 拼接。
- **多租户隔离与团队协作 RBAC 模型**：
  - **应用层多租户与角色鉴权（`V009`）**：工作区支持个人空间与团队协作空间；所有工作区及下属实体操作统一经 `WorkspaceAccessApi` 校验当前用户的有效角色（`OWNER` / `ADMIN` / `MEMBER` / `VIEWER`），支持读（`VIEWER+`）、写（`MEMBER+`）、管理（`ADMIN+`）三层权限边界；任务支持成员指派（`assignee_user_id`），复习记录记录复盘人（`reviewer_user_id`），并由 PostgreSQL 同工作区复合外键约束兜底防止跨空间关联。
  - **知识检索、数据主权与间隔重复**：提供跨知识节点/任务/复习记录/外部资源的全文检索（`GET /api/v1/workspaces/{workspaceId}/graph/search`，对应前端 `⌘K` 命令面板）；支持工作区 Markdown ZIP 归档导出与导入；`planning` 模块内置艾宾浩斯智能温习排期（`revisit: +1d`、`fuzzy: +3d`、`solid` 连击 `+7d -> +14d -> +30d`）与 `GET /api/v1/workspaces/{workspaceId}/planning/review-summary` 复盘掌握度摘要。
  - **数据库角色边界加固（Supabase RLS）**：`deploy/supabase/00_init_roles_and_hardening.sql` 中的 PostgreSQL RLS 策略对受控后端运行角色 `learning_os_app` 放行，同时封锁 `anon` / `authenticated` 角色经 PostgREST 的直接访问；该层承担的是**数据库角色访问边界加固**，而非按终端用户 JWT 注入的数据库行级隔离。
  - Flyway 迁移走直连或 **Session Pooler（5432）**，以支持会话级锁与事务 DDL；应用运行时可走 **Transaction Pooler（6543）** 并启用 `prepareThreshold=0` 禁用服务端预处理语句缓存。

## 三、身份认证与外部集成安全边界

- **多用户 JWT + 可吊销 Refresh Session（`V008` / V3.0.1 加固）**：
  - 使用标准 RFC 7519 `HS256` Access JWT（默认 15 分钟，`HttpOnly; SameSite=Lax; Path=/api` 与 `Authorization: Bearer` 双通道）与数据库持久化可吊销 Refresh Session（默认 30 天，`Path=/api/v1/auth`，库内仅存 SHA-256 摘要，支持 Rotation 轮换、极短 8 秒并发宽限期防多标签页误杀，以及超宽限期重放攻击整族 `token_family_id` 熔断）；
  - 密码采用 `BCryptPasswordEncoder(10)` 哈希；彻底移除 legacy 环境变量口令直登接口（`/api/v1/auth/unlock`），`AUTH_BOOTSTRAP_ADMIN_PASSWORD`（及兼容回退 `OWNER_AUTH_PASSCODE`）仅用于首次空库引导且绝不覆盖已有 `password_hash`；
  - 每次验签 Access JWT 实时核验用户 `status == 'active'`、`token_version` 以及 JWT `sid` 对应的 `auth_refresh_sessions` 活跃状态（`revoked_at IS NULL AND expires_at > NOW()`），并采用请求级去重 + 容量有界短 TTL 内存热缓存（30s）与 `WorkspaceService` 所有权缓存（60s）消除跨境重复查库；单设备踢下线、退出其他设备、改密、重放熔断或管理员停用账号均通过同步事件监听 + 事务提交后双保险 0ms 驱逐热缓存，同时经 `common.event.AuthSessionInvalidatedEvent` 实时断开对应 SSE 长连接并阻断被停用用户的 MCP AI 令牌；
  - 新用户注册采用邀请制（`user_invites` 原子扣减次数）并自动初始化独立个人学习空间；登录与注册接口均按 IP + 邮箱双维度滑动窗口限流（`429` + `Retry-After`），注册接口严格遵循“先限流 → 再验邀请码 → 最后查邮箱”顺序以杜绝邮箱枚举；写请求在 Cookie 模式下严格校验可信 `Origin`/`Referer`。
- **开发测试身份隔离（`dev` / `test`）**：`FixedTestCurrentUserProvider` 严格限定 `@Profile("(dev | test) & !prod")`，生产环境绝不装配；`JwtCurrentUserProvider` 仅在非 `prod` 且未显式携带 JWT/登出标记时允许回退本地开发身份。
- **REST 与 MCP 通道隔离**：`AiTokenRestRejectionFilter` 拒绝携带 `los_ai_` 令牌访问常规 REST 接口；MCP 端点拒绝浏览器会话 Cookie。
- **外部集成加密与防 SSRF**：`integration` 模块使用 `INTEGRATION_ENCRYPTION_KEY` 派生密钥，以 `AES-256-GCM` + 随机 IV 将外部凭据（如 Notion Token）加密落库；出站 HTTP 客户端强制限定官方 API 域名并禁用自动重定向，杜绝 SSRF 与凭据泄露。

## 四、自研轻量 MCP 适配层与多入口 SSE 实时同步

- **MCP 协议形态**：在 `/mcp` 上自研轻量 Streamable HTTP JSON-RPC 2.0 端点，不引入重型外部 AI 框架依赖。
- **最小授权模型**：AI 连接（`ai_connections`）签发前缀为 `los_ai_` 的一次性明文令牌（库内仅存 SHA-256 摘要），绑定显式 `workspaceIds` 与细粒度权限集合（`read`、`capture`、`write`、`organize`）。
- **工具安全契约（31 Tools + 官方 Skill）**：`McpToolRegistry` 集中定义 31 个精选工具与 OpenAI 兼容 JSON Schema（总序列化体积受限以控制上下文开销）；除 `list_workspaces` 外全部强制校验 `workspaceId` 且实时遵循当前团队 RBAC 成员权限；严禁向 AI 暴露永久删除或授权变更能力。
- **MCP V3.5**：`search_knowledge` 返回关键词命中摘要，`batch_get_knowledge` 按需读取节点与任务上下文。`quick_record` 与 `append_content` 根据连接权限选择归属与写入方式。`update_task` 和 `update_knowledge_node` 的 MCP 调用可省略版本，更新服务在事务中锁定并读取最新记录。REST 更新仍要求版本。`link_knowledge` 使用领域校验并幂等跳过重复边。
- **官方 Agent Skill**：`skills/learning-os/SKILL.md` 是唯一源文件。后端构建将其打入 classpath，并通过公开的 `GET /api/v1/mcp/skill.md` 返回 UTF-8 Markdown。公开文档和工作台 AI 设置页提供客户端安装命令。
- **多入口 SSE 实时同步**：写操作在数据库事务提交后通过 `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` 向工作区订阅者广播轻量变更事件，服务端每 25 秒发送注释心跳保活；前端通过 `EventSource` 接收事件并按域触发 TanStack Vue Query 缓存失效，统一覆盖 Web 多标签页、桌面端 Quick Capture 与外部 MCP 写入。

## 五、前端与 Tauri v2 轻量桌面壳架构

- **状态分层、PWA 与冷启动加速（Vue 3 + TypeScript + Vite）**：
  - **公开门户与 1-RTT 聚合启动**：`/welcome`、`/login`、`/register`（支持 `?invite=` 与 `?redirect=`）与 `/docs/:section?`（含实时 `/api/v1/openapi.json` 交互式接口浏览器与双平台桌面端下载入口）为免登录 0ms 直出公开路由且不加载 AntV G6；已登录冷启动经 `GET /api/v1/bootstrap` 一次往返预填 `workspaces`、`tree`、`inbox`、`views`、`statuses` 缓存；
  - **PWA 与快捷工作流**：提供 Web App Manifest 与轻量 Service Worker 安装能力，移动端及桌面浏览器均可一键安装为主屏应用；工作台内置 `⌘K` 全局全文搜索、仪表盘「今日到期温习队列」一键复盘与规划页「学习复盘与掌握度概览」；
  - **TanStack Vue Query**（`src/api/queries.ts`）是唯一服务端数据缓存源，在 SSE 实时失效与本地 mutation 失效护航下默认 `staleTime = 120s`、`refetchOnWindowFocus = false`，并配合工作台空闲/悬停路由分包预取（隔离 AntV G6 按需加载）；
  - **Pinia**（`src/stores/`）仅保存纯客户端 UI 状态与会话壳状态，禁止直接导入业务实体 API 请求模块。
- **契约与模块边界**：
  - `axios` 仅允许在 `src/api/client.ts` 导入；视图、模块与组件禁止裸调 `fetch('/api/...')`；
  - `src/api/types.ts` 与 `backend/openapi.json` 保持字段级同步（由单测强制校验）；
  - `src/components/` 为无业务依赖的共享 UI 组件层，仅可引用 `src/shared/` 与 `src/api/types`，禁止反向引用 `src/modules/` 或 `src/views/`；
  - `@antv/g6` 严格封装在 `src/modules/graph/` 适配层内，业务逻辑通过引擎无关的图谱语义模型交互。
- **Tauri v2 轻量桌面壳（`desktop/`）**：
  - 仅承担全局快捷键悬浮 Quick Capture、系统托盘与同源主工作台 Webview 容器；
  - Rust 侧维护与服务端同源的会话桥接以完成极速捕获，内存中的 `access_token`、`refresh_token` 与 `reqwest` Cookie Jar 严格绑定规范化 `server_origin`（`scheme://host[:port]`），切换 `serverUrl` 时立即清空旧 Origin 凭据与 Cookie，杜绝跨服泄漏；所有业务状态仍以远端/本地后端为唯一数据源，零本地离线库。
