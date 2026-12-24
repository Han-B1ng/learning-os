# Learning OS (V3.7)

面向个人与小团队长期学习的知识与任务管理工作空间：以**知识树与图谱**承载长期知识索引，以**任务工作流、周期/里程碑与艾宾浩斯费曼复习**驱动学习执行，并整合**团队/分组/RBAC 协作与任务指派**、**Web `⌘K` 全局全文检索**、**Markdown ZIP 导入导出**、**PWA 轻量入口**、**31 个最小授权 MCP 工具 + 官方 `SKILL.md`** 以及 **macOS / Windows 双平台 Tauri 桌面端**，贯通多入口捕获与实时同步。

## 技术栈（V3.7）

- **Backend**：Java 21、Spring Boot 3.4、Maven、MyBatis-Plus、Flyway（`V001..V009`）、PostgreSQL 16、OpenAPI（springdoc）、SSE 实时通知、自研 Streamable HTTP JSON-RPC MCP 适配层（31 工具 + 官方 `SKILL.md` 分发）
- **Frontend**：Vue 3、TypeScript、Vite、Tailwind CSS 4、PWA Manifest & Service Worker、Pinia（纯客户端 UI 状态）、TanStack Vue Query（服务端缓存）、AntV G6（知识图谱）、Vitest
- **Desktop**：Tauri v2（Rust + 轻量 Webview），支持 macOS（`.dmg`）与 Windows（`.msi` / `.exe`）双平台安装包、全局快捷键 `⌘/Ctrl+Shift+Space` 悬浮 Quick Capture、系统托盘与同源主工作台连接器
- **Deploy**：Docker Compose、容器内 Nginx（`deploy/nginx/`，宿主机兼容 Nginx/Caddy 反向代理）、Supabase PostgreSQL（Session Pooler + Transaction Pooler）

## 仓库目录

| 目录 | 职责 |
| --- | --- |
| `backend/` | Spring Boot 模块化单体服务、Flyway 迁移（`V001..V009`）、`openapi.json` 契约与单元/集成测试 |
| `frontend/` | Vue 3 工作台前端（仪表盘/今日温习队列/树/图谱/列表/看板/周期与里程碑/复盘摘要/Inbox/`⌘K` 全文搜索/审计/团队与工作区设置/PWA）、AST 架构 Linter 与 Vitest 单测 |
| `desktop/` | Tauri v2 跨平台轻量桌面端（全局快捷键悬浮 Quick Capture、系统托盘与同源工作台连接器） |
| `skills/` | 官方 Agent 技能定义（`skills/learning-os/SKILL.md`），随后端构建打包并通过 `GET /api/v1/mcp/skill.md` 分发 |
| `deploy/` | 生产容器编排、Nginx 容器配置（`deploy/nginx/`，宿主机兼容 Nginx/Caddy 反代）与 Supabase 角色加固脚本 |
| `docs/` | 精炼后的产品领域基线、V3.7 架构基线与远期演进储备 |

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

### 桌面端与云端安装包

```bash
npm --prefix desktop test
cargo test --manifest-path desktop/src-tauri/Cargo.toml
```

macOS（`.dmg`）与 Windows（`.msi` / `.exe`）安装包由 GitHub Actions `Desktop (Tauri v2)` 工作流云端构建：可在 [GitHub Releases](https://github.com/Han-B1ng/learning-os/releases/latest) 直接下载最新版本，或在 Actions 中手动触发（`build_installers=true`）获取对应平台 Artifact。

## 文档导航

- 线上公开入口：产品介绍页（`/welcome`）、邀请码注册/登录（`/login`、`/register?invite=...`）、公开开发者文档与交互式 OpenAPI 接口字典（`/docs`、`/docs/auth`、`/docs/mcp`、`/docs/api`，以及 `GET /api/v1/openapi.json`、`GET /api/v1/mcp/skill.md`）
- [AGENTS.md](AGENTS.md) — 工程协作规则、领域不变量与安全红线
- [docs/PRODUCT_AND_DOMAIN.md](docs/PRODUCT_AND_DOMAIN.md) — 产品原则、领域建模与交互设计取舍
- [docs/ARCHITECTURE_BASELINE.md](docs/ARCHITECTURE_BASELINE.md) — V3.7 生效架构基线
- [docs/ROADMAP_FUTURE.md](docs/ROADMAP_FUTURE.md) — V3.7+ 远期演进储备
