export type DocsSectionId = 'overview' | 'auth' | 'mcp' | 'api' | 'self-hosting'

export interface DocsTocItem {
  id: string
  label: string
}

export interface DocsNavItem {
  id: DocsSectionId
  group: string
  title: string
  shortLabel: string
  description: string
  keywords: string[]
}

export const DOCS_NAV_ITEMS: DocsNavItem[] = [
  {
    id: 'overview',
    group: '核心概念',
    title: '架构总览 & 快速开始',
    shortLabel: '架构总览',
    description: 'Learning OS V3.3 模块化单体、领域模型、多租户隔离与并发 1-RTT 启动架构。',
    keywords: ['architecture', 'overview', 'modulith', 'flyway', 'bootstrap', '架构', '领域模型', '快速开始'],
  },
  {
    id: 'auth',
    group: '认证与会话 API',
    title: '注册、登录与会话安全接口',
    shortLabel: '注册与登录鉴权',
    description: '邀请制注册、邮箱密码登录、双通道 JWT、Refresh 轮换与 0ms 即时踢下线机制。',
    keywords: ['auth', 'login', 'register', 'refresh', 'logout', 'sessions', 'jwt', 'cookie', 'invite', '注册', '登录', '鉴权'],
  },
  {
    id: 'mcp',
    group: 'MCP & AI Agent',
    title: 'MCP & AI Agent 接入指南',
    shortLabel: 'MCP & AI 接入',
    description: '签发 los_mcp_* 令牌、配置 Claude Code / Cursor / Codex，以及 官方 Skill、MCP 工具与 SSE 事件流。',
    keywords: ['mcp', 'ai', 'agent', 'claude', 'cursor', 'codex', 'sse', 'skill', 'los_mcp', '工具'],
  },
  {
    id: 'api',
    group: 'REST OpenAPI 字典',
    title: '交互式 REST OpenAPI 接口字典',
    shortLabel: 'OpenAPI 接口字典',
    description: '实时加载 /api/v1/openapi.json，按模块 Tag 筛选、搜索接口并切换 cURL / TypeScript 示例。',
    keywords: ['api', 'openapi', 'rest', 'swagger', 'curl', 'fetch', 'apifox', 'postman', '接口'],
  },
  {
    id: 'self-hosting',
    group: '自托管与桌面端',
    title: '本地开发与私有化部署',
    shortLabel: '开发与部署',
    description: '本地前后端启动、生产 Docker Compose 环境变量、Flyway 约定与 Tauri 桌面端构建。',
    keywords: ['deploy', 'docker', 'env', 'flyway', 'tauri', 'self-hosting', '部署', '环境变量', '桌面端'],
  },
]

export const DOCS_SECTION_TOC: Record<DocsSectionId, DocsTocItem[]> = {
  overview: [
    { id: 'overview-architecture', label: '1. 系统架构全景' },
    { id: 'overview-domain', label: '2. 核心领域模型与租户边界' },
    { id: 'overview-quickstart', label: '3. 快速跳转' },
  ],
  auth: [
    { id: 'auth-channels', label: '三种鉴权方式对比' },
    { id: 'auth-endpoints', label: '认证与会话接口清单' },
    { id: 'auth-ep-register', label: 'POST /auth/register' },
    { id: 'auth-ep-login', label: 'POST /auth/login' },
    { id: 'auth-ep-refresh', label: 'POST /auth/refresh' },
    { id: 'auth-ep-session', label: 'GET /auth/session' },
    { id: 'auth-ep-logout', label: 'POST /auth/logout' },
  ],
  mcp: [
    { id: 'mcp-token', label: '1. 创建作用域令牌' },
    { id: 'mcp-clients', label: '2. 客户端一键配置模板' },
    { id: 'mcp-skill', label: '3. 官方 Learning OS Skill' },
    { id: 'mcp-tools', label: '4. MCP 工具清单' },
    { id: 'mcp-sse', label: '5. SSE 实时事件流' },
  ],
  api: [
    { id: 'api-explorer', label: 'OpenAPI 3 交互式接口字典' },
  ],
  'self-hosting': [
    { id: 'deploy-local', label: '1. 本地开发与桌面端构建' },
    { id: 'deploy-env', label: '2. 生产 Docker Compose 环境变量' },
    { id: 'deploy-flyway', label: '3. Flyway 数据库迁移约定' },
  ],
}

export interface AuthEndpointDoc {
  anchorId: string
  method: 'GET' | 'POST' | 'PATCH' | 'DELETE'
  path: string
  summary: string
  auth: '公开' | '公开（需 Refresh Token / Cookie）' | '需登录'
  rateLimit?: string
  notes: string
  requestExample?: string
  responseExample?: string
  buildCurl: (origin: string) => string
  buildFetch: (origin: string) => string
}

function makeFetchSnippet(
  origin: string,
  method: string,
  path: string,
  opts?: { authBearer?: boolean; body?: string },
): string {
  const samplePath = path.replace(/\{([^}]+)\}/g, '<$1>')
  const headers: Record<string, string> = {}
  if (opts?.body) headers['Content-Type'] = 'application/json'
  if (opts?.authBearer) headers.Authorization = 'Bearer <accessToken>'
  const lines = [`const res = await fetch("${origin}${samplePath}", {`]
  lines.push(`  method: "${method}",`)
  lines.push(`  credentials: "include",`)
  if (Object.keys(headers).length > 0) {
    lines.push(`  headers: ${JSON.stringify(headers, null, 4).replace(/\n/g, '\n  ')},`)
  }
  if (opts?.body) {
    lines.push(`  body: JSON.stringify(${opts.body.replace(/\n/g, '\n  ')}),`)
  }
  lines.push('});')
  if (method === 'DELETE' || path.endsWith('/logout')) {
    lines.push('if (!res.ok) throw new Error(`HTTP ${res.status}`);')
  } else {
    lines.push('const data = await res.json();')
    lines.push('console.log(data);')
  }
  return lines.join('\n')
}

export const AUTH_ENDPOINT_DOCS: AuthEndpointDoc[] = [
  {
    anchorId: 'auth-ep-register',
    method: 'POST',
    path: '/api/v1/auth/register',
    summary: '凭邀请码注册新用户并自动初始化默认个人学习空间',
    auth: '公开',
    rateLimit: '按 IP + 邮箱双维度滑动窗口限流（触发返回 429 + Retry-After）',
    notes:
      '严格遵循“先限流 → 验邀请码 → 查邮箱”顺序，杜绝邮箱枚举。密码长度 8-128 位，邀请码原子扣减可用次数。注册成功后同时签发 HttpOnly Cookie 与 JSON 令牌。',
    requestExample: JSON.stringify(
      {
        email: 'learner@example.com',
        displayName: 'Alex',
        password: 'StrongPassword123!',
        inviteCode: 'LOS-XXXX-XXXX-XXXX',
        deviceLabel: 'Chrome on macOS',
      },
      null,
      2,
    ),
    responseExample: JSON.stringify(
      {
        session: {
          authenticated: true,
          authRequired: true,
          registrationMode: 'invite_only',
          currentSessionId: '01950000-0000-7000-8000-000000000101',
          user: {
            id: '01950000-0000-7000-8000-000000000001',
            email: 'learner@example.com',
            displayName: 'Alex',
            systemRole: 'user',
          },
        },
        accessToken: 'eyJhbGciOiJIUzI1NiJ9...',
        refreshToken: 'los_rt_...',
        expiresAt: '2026-12-15T02:45:00Z',
      },
      null,
      2,
    ),
    buildCurl: (origin) => `curl -X POST "${origin}/api/v1/auth/register" \\
  -H "Content-Type: application/json" \\
  -H "Origin: ${origin}" \\
  -d '{
    "email": "learner@example.com",
    "displayName": "Alex",
    "password": "StrongPassword123!",
    "inviteCode": "LOS-XXXX-XXXX-XXXX"
  }'`,
    buildFetch: (origin) =>
      makeFetchSnippet(origin, 'POST', '/api/v1/auth/register', {
        body: JSON.stringify(
          {
            email: 'learner@example.com',
            displayName: 'Alex',
            password: 'StrongPassword123!',
            inviteCode: 'LOS-XXXX-XXXX-XXXX',
          },
          null,
          2,
        ),
      }),
  },
  {
    anchorId: 'auth-ep-login',
    method: 'POST',
    path: '/api/v1/auth/login',
    summary: '邮箱密码登录（双通道签发 Cookie + Bearer JWT）',
    auth: '公开',
    rateLimit: '按 IP + 邮箱滑动窗口限流（429 + Retry-After）',
    notes:
      '浏览器端自动写入 HttpOnly; SameSite=Lax 的 Access（Path=/api）与 Refresh（Path=/api/v1/auth）Cookie；桌面端与 API 客户端可直接使用响应体中的 accessToken / refreshToken。',
    requestExample: JSON.stringify(
      {
        email: 'learner@example.com',
        password: 'StrongPassword123!',
        deviceLabel: 'Learning OS Desktop',
      },
      null,
      2,
    ),
    responseExample: JSON.stringify(
      {
        session: {
          authenticated: true,
          authRequired: true,
          registrationMode: 'invite_only',
          currentSessionId: '01950000-0000-7000-8000-000000000102',
          user: {
            id: '01950000-0000-7000-8000-000000000001',
            email: 'learner@example.com',
            displayName: 'Alex',
            systemRole: 'user',
          },
        },
        accessToken: 'eyJhbGciOiJIUzI1NiJ9...',
        refreshToken: 'los_rt_...',
        expiresAt: '2026-12-15T02:45:00Z',
      },
      null,
      2,
    ),
    buildCurl: (origin) => `curl -X POST "${origin}/api/v1/auth/login" \\
  -H "Content-Type: application/json" \\
  -H "Origin: ${origin}" \\
  -d '{
    "email": "learner@example.com",
    "password": "StrongPassword123!"
  }'`,
    buildFetch: (origin) =>
      makeFetchSnippet(origin, 'POST', '/api/v1/auth/login', {
        body: JSON.stringify({ email: 'learner@example.com', password: 'StrongPassword123!' }, null, 2),
      }),
  },
  {
    anchorId: 'auth-ep-refresh',
    method: 'POST',
    path: '/api/v1/auth/refresh',
    summary: '轮换 Refresh Token 并签发新的 Access JWT',
    auth: '公开（需 Refresh Token / Cookie）',
    notes:
      '支持 8 秒并发宽限窗口防止浏览器多标签页同时刷新误杀；超过宽限窗口再次提交已轮换旧 Token 将判定为重放攻击，立即整族（token_family_id）熔断并 0ms 驱逐热缓存。',
    requestExample: JSON.stringify({ refreshToken: 'los_rt_...' }, null, 2),
    buildCurl: (origin) => `curl -X POST "${origin}/api/v1/auth/refresh" \\
  -H "Content-Type: application/json" \\
  -H "Origin: ${origin}" \\
  -d '{ "refreshToken": "los_rt_..." }'`,
    buildFetch: (origin) =>
      makeFetchSnippet(origin, 'POST', '/api/v1/auth/refresh', {
        body: JSON.stringify({ refreshToken: 'los_rt_...' }, null, 2),
      }),
  },
  {
    anchorId: 'auth-ep-session',
    method: 'GET',
    path: '/api/v1/auth/session',
    summary: '查询当前会话状态（及 1-RTT 并发聚合冷启动 GET /api/v1/bootstrap）',
    auth: '公开',
    notes:
      '返回 authenticated、authRequired、registrationMode、currentSessionId 与 user。前端冷启动推荐使用 GET /api/v1/bootstrap?workspaceId=... 一次往返并发查库拿到会话与工作台首屏数据。',
    buildCurl: (origin) => `curl "${origin}/api/v1/auth/session" \\
  -H "Authorization: Bearer <accessToken>"`,
    buildFetch: (origin) => makeFetchSnippet(origin, 'GET', '/api/v1/auth/session', { authBearer: true }),
  },
  {
    anchorId: 'auth-ep-logout',
    method: 'POST',
    path: '/api/v1/auth/logout',
    summary: '退出当前设备会话并清理 Cookie',
    auth: '需登录',
    notes: '撤销当前 Refresh Session，0ms 同步驱逐内存鉴权缓存并断开对应的 SSE 长连接。',
    buildCurl: (origin) => `curl -X POST "${origin}/api/v1/auth/logout" \\
  -H "Authorization: Bearer <accessToken>" \\
  -H "Origin: ${origin}"`,
    buildFetch: (origin) => makeFetchSnippet(origin, 'POST', '/api/v1/auth/logout', { authBearer: true }),
  },
  {
    anchorId: 'auth-ep-sessions',
    method: 'GET',
    path: '/api/v1/auth/sessions',
    summary: '列出当前账号所有活跃设备会话',
    auth: '需登录',
    notes: '返回设备标签、IP 摘要、最近活跃时间、过期时间及 current 标记。',
    buildCurl: (origin) => `curl "${origin}/api/v1/auth/sessions" \\
  -H "Authorization: Bearer <accessToken>"`,
    buildFetch: (origin) => makeFetchSnippet(origin, 'GET', '/api/v1/auth/sessions', { authBearer: true }),
  },
  {
    anchorId: 'auth-ep-revoke-session',
    method: 'DELETE',
    path: '/api/v1/auth/sessions/{sessionId}',
    summary: '单设备踢下线（0 秒即时生效）',
    auth: '需登录',
    notes: '立即吊销指定会话并同步清除热缓存，目标设备下一毫秒请求即返回 401。',
    buildCurl: (origin) => `curl -X DELETE "${origin}/api/v1/auth/sessions/<sessionId>" \\
  -H "Authorization: Bearer <accessToken>" \\
  -H "Origin: ${origin}"`,
    buildFetch: (origin) =>
      makeFetchSnippet(origin, 'DELETE', '/api/v1/auth/sessions/{sessionId}', { authBearer: true }),
  },
  {
    anchorId: 'auth-ep-revoke-others',
    method: 'POST',
    path: '/api/v1/auth/sessions/revoke-others',
    summary: '退出除当前设备外的全部其他设备',
    auth: '需登录',
    notes: '保留当前 sessionId，立即吊销其他所有设备会话。',
    buildCurl: (origin) => `curl -X POST "${origin}/api/v1/auth/sessions/revoke-others" \\
  -H "Authorization: Bearer <accessToken>" \\
  -H "Origin: ${origin}"`,
    buildFetch: (origin) =>
      makeFetchSnippet(origin, 'POST', '/api/v1/auth/sessions/revoke-others', { authBearer: true }),
  },
  {
    anchorId: 'auth-ep-change-password',
    method: 'POST',
    path: '/api/v1/auth/change-password',
    summary: '修改当前账号密码并递增 token_version',
    auth: '需登录',
    notes: '递增 token_version、撤销其他设备会话，并为当前设备签发新的 Access JWT。',
    requestExample: JSON.stringify(
      { currentPassword: 'OldPassword123!', newPassword: 'NewStrongPassword456!' },
      null,
      2,
    ),
    buildCurl: (origin) => `curl -X POST "${origin}/api/v1/auth/change-password" \\
  -H "Content-Type: application/json" \\
  -H "Authorization: Bearer <accessToken>" \\
  -H "Origin: ${origin}" \\
  -d '{ "currentPassword": "OldPassword123!", "newPassword": "NewStrongPassword456!" }'`,
    buildFetch: (origin) =>
      makeFetchSnippet(origin, 'POST', '/api/v1/auth/change-password', {
        authBearer: true,
        body: JSON.stringify({ currentPassword: 'OldPassword123!', newPassword: 'NewStrongPassword456!' }, null, 2),
      }),
  },
]

export interface McpToolDoc {
  name: string
  permissions: string[]
  description: string
  requiredParams: string
}

export const MCP_TOOL_DOCS: McpToolDoc[] = [
  { name: 'list_workspaces', permissions: ['read'], description: '列出当前 AI 连接已授权的工作空间', requiredParams: '无' },
  { name: 'get_knowledge_tree', permissions: ['read'], description: '获取知识树、子树统计与工作流状态。compact 返回精简大纲', requiredParams: 'workspaceId' },
  { name: 'list_workflow_statuses', permissions: ['read'], description: '列出工作区工作流状态及 ID', requiredParams: 'workspaceId' },
  { name: 'list_activities', permissions: ['read'], description: '按游标分页读取活动日志与进度评论', requiredParams: 'workspaceId' },
  { name: 'get_local_graph', permissions: ['read'], description: '读取指定知识节点 1~2 跳局部关系图谱', requiredParams: 'workspaceId, nodeId' },
  { name: 'search_knowledge', permissions: ['read'], description: '跨节点、任务、复述和资料进行关键词检索，返回路径与命中摘要', requiredParams: 'workspaceId, query' },
  { name: 'batch_get_knowledge', permissions: ['read'], description: '批量读取完整节点和任务，各最多 20 个 ID。include 可选 stats、links、tasks、subtasks、dependencies、resources、reviews', requiredParams: 'workspaceId' },
  { name: 'quick_record', permissions: ['capture', 'write'], description: '一步记录 Markdown 与资料链接。有 write 且指定节点时直接记录到该板块，否则进 Inbox', requiredParams: 'workspaceId, title' },
  { name: 'append_content', permissions: ['capture', 'write'], description: '追加 Markdown 并可同步更新任务状态。仅 capture 时追加评论', requiredParams: 'workspaceId, targetType, targetId, markdown' },
  { name: 'link_knowledge', permissions: ['organize', 'write'], description: '批量建立节点链接、任务次级归属与先修依赖，自动跳过重复项', requiredParams: 'workspaceId' },
  { name: 'archive_task_to_notion', permissions: ['write'], description: '归档任务摘要、评论和复述至 Notion', requiredParams: 'workspaceId, taskId' },
  { name: 'search_tasks', permissions: ['read'], description: '按板块、状态、优先级和 query 筛选活跃任务。compact 返回摘要', requiredParams: 'workspaceId' },
  { name: 'get_task_detail', permissions: ['read'], description: '获取任务详情、子任务与次级关联板块', requiredParams: 'workspaceId, taskId' },
  { name: 'list_planning_horizon', permissions: ['read'], description: '列出周期 Cycles、里程碑与到期复述记录', requiredParams: 'workspaceId' },
  { name: 'get_effective_node_workflow', permissions: ['read'], description: '查询知识节点就近继承生效的工作流与任务模板', requiredParams: 'workspaceId, nodeId' },
  { name: 'capture_inbox', permissions: ['capture', 'write'], description: '快速捕获任务进入工作区收件箱（nodeId=null）', requiredParams: 'workspaceId, title' },
  { name: 'add_progress_comment', permissions: ['capture', 'write'], description: '为单个活跃任务或知识节点追加 Markdown 进度评论', requiredParams: 'workspaceId, body, taskId 或 nodeId' },
  { name: 'create_task', permissions: ['write'], description: '在指定知识板块下创建任务或单层子任务', requiredParams: 'workspaceId, title' },
  { name: 'update_task', permissions: ['write'], description: '更新任务标题、正文、状态、优先级、日期或暂缓。version 可选', requiredParams: 'workspaceId, taskId' },
  { name: 'add_task_dependency', permissions: ['write', 'organize'], description: '添加任务前置依赖并自动防环', requiredParams: 'workspaceId, taskId, blockerTaskId' },
  { name: 'add_external_resource', permissions: ['write'], description: '挂载 HTTP/HTTPS 外部学习资料至节点或任务', requiredParams: 'workspaceId, title, url' },
  { name: 'record_learning_review', permissions: ['write'], description: '写入独立费曼复述记录（solid/fuzzy/revisit），不重置任务完成状态', requiredParams: 'workspaceId, nodeId|taskId' },
  { name: 'organize_task', permissions: ['organize'], description: '将收件箱任务归入知识板块或调整父子归属（需 version）', requiredParams: 'workspaceId, taskId, version' },
  { name: 'create_knowledge_node', permissions: ['organize'], description: '创建顶级或子级知识板块节点', requiredParams: 'workspaceId, name' },
  { name: 'move_knowledge_node', permissions: ['organize'], description: '带防环与乐观锁移动知识子树', requiredParams: 'workspaceId, nodeId, version' },
  { name: 'update_knowledge_node', permissions: ['organize', 'write'], description: '更新知识板块名称、描述、图标、排序或收藏状态。version 可选', requiredParams: 'workspaceId, nodeId' },
  { name: 'archive_knowledge_node', permissions: ['organize'], description: '归档知识节点及未归档子孙节点', requiredParams: 'workspaceId, nodeId, version' },
  { name: 'unarchive_knowledge_node', permissions: ['organize'], description: '取消归档知识节点及已归档子孙节点', requiredParams: 'workspaceId, nodeId, version' },
  { name: 'create_knowledge_link', permissions: ['organize', 'write'], description: '在同空间两个知识节点之间建立图谱关联', requiredParams: 'workspaceId, sourceNodeId, targetNodeId' },
  { name: 'link_task_node', permissions: ['organize', 'write'], description: '为任务关联次级知识板块', requiredParams: 'workspaceId, taskId, nodeId' },
  { name: 'manage_planning_item', permissions: ['organize'], description: '管理周期/里程碑创建更新、任务挂载与未完成任务顺延', requiredParams: 'workspaceId, targetType, action' },
]

export interface EnvVarDoc {
  name: string
  required: string
  example: string
  description: string
}

export const SELF_HOSTING_ENV_VARS: EnvVarDoc[] = [
  { name: 'SPRING_PROFILES_ACTIVE', required: '生产必填', example: 'prod', description: '启用生产安全拦截器、严格 Origin 校验与连接池保活参数。' },
  { name: 'DB_URL', required: '必填', example: 'jdbc:postgresql://db.example.com:6543/postgres?prepareThreshold=0', description: '应用运行时数据库连接（Transaction Pooler 须开启 prepareThreshold=0）。' },
  { name: 'DB_USERNAME / DB_PASSWORD', required: '必填', example: 'learning_os_app / <strong-db-password>', description: 'PostgreSQL 应用运行角色凭据。' },
  { name: 'AUTH_JWT_SECRET', required: '生产必填', example: '<64-char-random-hex-secret>', description: 'HS256 Access JWT 签名密钥（至少 32 字节高熵随机串）。' },
  { name: 'AUTH_BOOTSTRAP_ADMIN_PASSWORD', required: '首次引导必填', example: '<initial-admin-password>', description: '首次空库启动时创建初始管理员密码；绝不覆盖已有账号密码。' },
  { name: 'OWNER_EMAIL / OWNER_DISPLAY_NAME', required: '推荐配置', example: 'admin@example.com / Admin', description: '初始管理员邮箱与展示昵称。' },
  { name: 'CORS_ALLOWED_ORIGINS', required: '生产必填', example: 'https://learning.example.com', description: '允许跨域与 Cookie 写请求 Origin 校验的受信来源列表（逗号分隔）。' },
  { name: 'INTEGRATION_ENCRYPTION_KEY', required: '使用 Notion 必填', example: '<32-byte-base64-or-hex-key>', description: '外部集成凭据 AES-256-GCM 加密主密钥。' },
  { name: 'DB_POOL_MIN_IDLE / DB_POOL_MAX_SIZE', required: '可选调优', example: '2 / 10', description: 'HikariCP 保活连接数（默认 min=2, max=10, keepalive=60000ms）。' },
]
