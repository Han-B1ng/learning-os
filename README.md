# Learning OS

面向个人长期学习的知识与任务管理工作空间：以**知识树与图谱**承载长期知识索引，以**任务工作流**驱动学习执行，并通过**最小授权 MCP 协议**向外部 AI 助手开放读写能力。

## 技术栈（V1）

- **Backend**：Java 21、Spring Boot 3.4、Maven、MyBatis-Plus、Flyway、PostgreSQL 16、OpenAPI（springdoc）、自研 Streamable HTTP JSON-RPC MCP 适配层
- **Frontend**：Vue 3、TypeScript、Vite、Tailwind CSS 4、Pinia（纯客户端 UI 状态）、TanStack Vue Query（服务端缓存）、AntV G6（知识图谱）、Vitest
- **Deploy**：Docker Compose、容器内 Nginx（`deploy/nginx/`，宿主机兼容 Nginx/Caddy 反向代理）、Supabase PostgreSQL（Session Pooler + Transaction Pooler）

## 仓库目录

| 目录 | 职责 |
| --- | --- |
| `backend/` | Spring Boot 模块化单体服务、Flyway 迁移（`V001..V005`）、`openapi.json` 契约与单元/集成测试 |
| `frontend/` | Vue 3 工作台前端（树/图谱/列表/看板/Inbox/审计/设置）、AST 架构 Linter 与 Vitest 单测 |
| `deploy/` | 生产容器编排、Nginx 容器配置（`deploy/nginx/`，宿主机兼容 Nginx/Caddy 反代）与 Supabase 角色加固脚本 |
| `docs/` | 精炼后的产品领域基线、V1 架构基线与远期演进储备 |

## 本地开发与验证

### 后端

```bash
# 快速单测与架构/安全/Flyway/MCP 门禁（无需 Docker）
mvn -f backend/pom.xml -Dtest='!*IntegrationTest' test

# 全量测试（含 Testcontainers PostgreSQL 集成测试，需 Docker/Colima）
mvn -f backend/pom.xml verify
```

本地启动详见 [backend/README.md](backend/README.md)，生产部署详见 [deploy/README.md](deploy/README.md)。

### 前端

```bash
npm --prefix frontend ci
npm --prefix frontend run lint
npm --prefix frontend test
npm --prefix frontend run build
npm --prefix frontend run dev
```

## 文档导航

- [AGENTS.md](AGENTS.md) — 工程协作规则、领域不变量与安全红线
- [docs/PRODUCT_AND_DOMAIN.md](docs/PRODUCT_AND_DOMAIN.md) — 产品原则、领域建模与交互设计取舍
- [docs/ARCHITECTURE_BASELINE.md](docs/ARCHITECTURE_BASELINE.md) — V1 生效架构基线
- [docs/ROADMAP_FUTURE.md](docs/ROADMAP_FUTURE.md) — V2+ 演进储备
