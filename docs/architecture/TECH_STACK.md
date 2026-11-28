---
id: ARCHITECTURE-TECH-STACK
status: CONFIRMED
scope: architecture
read_when: ["technology-selection","compatibility"]
requires: ["ARCHITECTURE-OVERVIEW"]
decisions: ["DEC-003","DEC-004","DEC-005","DEC-006","DEC-007","DEC-008","DEC-014","DEC-015","DEC-016","DEC-025","DEC-026"]
---

# 技术选型

## CONFIRMED

| 层 | 选型 |
| --- | --- |
| 后端与构建 | Java、Spring Boot、Maven、MyBatis-Plus；复杂 JOIN、递归与聚合采用显式 SQL。 |
| 数据与迁移 | Supabase PostgreSQL、Flyway、Java 生成 UUID v7。 |
| Web | Vue 3、TypeScript、Vite、Vue Router、Pinia、Tailwind CSS、shadcn-vue、Axios、TanStack Vue Query。 |
| 图谱 | AntV G6 首版。 |
| 同步通知 | SSE，采用基本刷新后直接演进至 SSE 的路径。 |
| 部署 | Docker Compose + Nginx，外部 Supabase PostgreSQL。 |
| 正式认证 | Supabase Auth + Java 业务授权，实现后置。 |

## 候选、扩展与验证

- **PROPOSED** JUG、MapStruct、Web Worker 按需求及验证结果采用。Sigma.js 和 D3.js 为 G6 后备。
- **FUTURE** Spring Modulith 按需引入，桌面客户端优先评估 Tauri，框架尚未定案。
- **TO_VERIFY** JDK、Spring Boot、Maven、Node 和各依赖版本、集成兼容矩阵、SSE 环境行为及 G6 包含 100/500/2000 模拟板块节点的交互与性能。安装与版本锁定在相应工程切片进行。

## 资料与关联

- [HAN-203 图谱验证](https://linear.app/han-b1ng/issue/HAN-203)
- [Web 架构](FRONTEND.md)
