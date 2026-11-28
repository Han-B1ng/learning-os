# Learning OS

**Learning OS — A visual, AI-native workspace for lifelong learning.**

一个面向长期学习的可视化、AI 原生知识与任务管理工作空间。用知识树组织积累，用任务推进学习，用视图看清进展。

## Overview

当前处于 **V0.0 工程文档与设计评审**。仓库提供产品、领域与工程设计文档，前后端目录目前只有工程约定和占位文件。

## Philosophy

- **Human-first**。学习路径、节奏与验收由人决定。
- **Visualization-first**。知识图谱呈现结构和任务进度，任务完成率只描述已记录任务的执行情况。
- **AI-native**。日常 AI 可以在授权范围内协作，核心体验可独立使用。

## Features

下表列出目标范围，当前交付是工程设计文档。

| 系统 | 设计目标 |
| --- | --- |
| Knowledge | 自定义知识树、板块层级与同空间引用。 |
| Task | Inbox 快速捕获、任务与子任务、自定义状态、模板和可选时间。 |
| Visualization | Graph、Board、List 与 Dashboard，共用工作空间中的学习数据。 |
| Integration | REST API、MCP、外部 AI 的受控访问及首个 Notion 笔记适配。 |
| Workspace | 多个独立个人空间、切换、数据隔离和权限控制。 |

## Architecture

目标 Web 客户端采用 Vue 3、TypeScript 与 AntV G6，通过 REST API 读取和修改业务数据。SSE 用于变更通知。Spring Boot 模块化单体维护业务规则、授权和事务，Supabase PostgreSQL 保存权威业务数据。外部 AI 经 MCP 适配层使用同一套 Java 业务规则，具体平台能力待实测。 [系统架构](docs/architecture/OVERVIEW.md) · [技术选型](docs/architecture/TECH_STACK.md)

## Project Structure

| 路径 | 当前内容 |
| --- | --- |
| [docs/](docs/INDEX.md) | 八个专题板块、决策记录、机器索引和人类导航。 |
| [frontend/](frontend/AGENTS.md) | 前端工程约定与占位文件。 |
| [backend/](backend/AGENTS.md) | 后端工程约定与占位文件。 |
| [deploy/](deploy/) | 部署目录占位。 |

## Getting Started

从[全局文档索引](docs/INDEX.md)选择与你任务相关的入口。本阶段可在本地阅读、评审和改进文档。应用启动、测试和部署说明将在对应工程具备后补充。

## Documentation

- [人类文档导航](docs/INDEX.md) · [机器索引与任务路由](docs/index.yaml)
- [ADR 专项索引](docs/decisions/INDEX.md)
- [全局协作规范](AGENTS.md) · [文档维护规则](docs/AGENTS.md)

## Roadmap

V0.0 整理工程文档和准备评审。V0.1 规划验证 Java/Supabase、AntV G6 和普通 AI 的受控接入。后续阶段按实际验证证据与用户评审推进。 [版本路线](docs/product/ROADMAP.md)

## Contributing

以 Linear Issue 明确范围和验收，先检查本地工作区和对应的 AGENTS 文档。文档采用 Local-first，按完整板块验收后，由项目所有者授权远程提交和合并。 [Git 工作流](docs/engineering/GIT.md)

## License

许可方式待项目所有者确认。
