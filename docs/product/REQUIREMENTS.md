---
id: PRODUCT-REQUIREMENTS
status: CONFIRMED
scope: product
read_when: ["feature-scope","release-planning"]
requires: ["PRODUCT-PRINCIPLES"]
decisions: ["DEC-009","DEC-010","DEC-017","DEC-023","DEC-024","DEC-027"]
---

# 功能范围

## 核心系统

| 系统 | 首版方向 |
| --- | --- |
| Knowledge | 学习方向和板块、自由嵌套、同空间引用、知识树与图谱联动。技术容量待验证。 |
| Task | Inbox、主要归属、任务与子任务、自定义状态、优先级、标签、模板、字段、关系及可选开始/截止时间。详细字段与落地顺序在领域设计中确定。 |
| Visualization | Graph、Board、List、Dashboard 共享业务事实。图谱节点表达知识结构，任务在摘要或板块中查看。 |
| Integration | 统一业务 API、MCP、普通 AI 读取和受控写入、Notion 资料关联。账号与平台能力逐项实测。 |
| Workspace | 默认个人空间，可新增及切换独立空间。空间隔离、用户身份、权限和基础操作历史贯穿相关功能。 |

## 视图与阶段

- **CONFIRMED** Graph 用于观察知识体系与任务统计，Board 按状态管理任务，List 适合高密度筛选和编辑，Dashboard 汇总当前任务、近期截止事项与任务进度。
- **FUTURE** Timeline 根据开始和截止时间展示任务分布。高级自定义视图、Cycle、Milestone、复习活动及趋势分析分阶段评审。
- **FUTURE** 主动学习审计、自动提醒及强制学习约束属于后续评审范围。保留首版基础操作历史和即时记录能力，详细边界见 [记录与审计](../domain/AUDIT.md)。

## 实现边界

首版不扩展为完整笔记编辑器、通用项目管理、内置模型服务或自动学习代理。现有个人学习自动化独立运行，迁移需用户批准。**TO_VERIFY** 任务属性、各视图交互、扩展与产品验收的最终切片范围。

## 资料与关联

- [版本路线](ROADMAP.md)
- [任务](../domain/TASK.md)
- [自主规划](../domain/PLANNING.md)
- [用户界面交互](../design/INTERACTION.md)
