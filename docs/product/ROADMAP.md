---
id: PRODUCT-ROADMAP
status: CONFIRMED
scope: product
read_when: ["release-planning","milestones"]
requires: ["PRODUCT-REQUIREMENTS"]
decisions: ["DEC-018","DEC-022","DEC-023","DEC-025"]
---

# 版本路线

## 当前阶段划分

| 版本 | 目标 | 主要范围 |
| --- | --- | --- |
| V0.0 | 工程准备 | 核心文档、设计评审、仓库规范、分支保护和 CI 的后续准备。 |
| V0.1 | 可行性验证 | 首先实测普通 AI 对话读写及最小授权，同时验证 Java/Supabase 和 G6 原型。 |
| V0.2 | 工程基础 | Workspace、数据隔离、统一 API、数据库迁移和身份边界。受控本地工作可用固定测试身份。 |
| V0.3 | 学习管理 | 统一知识树、任务、Inbox、工作流和基础属性。 |
| V0.4 | 核心可视化 | UI 研究、设计系统、Graph、Dashboard、Board、List。 |
| V0.5 | 生态互通 | MCP、日常 AI 入口与 Notion 关联，实施顺序依据验证结果。 |
| V0.9 | 真实试用 | 个人体验改进、安全、性能、稳定性及人工验收。 |
| V1.0 | 正式可用 | 核心范围通过用户验收，既有数据仅按批准范围迁移。 |
| V1.x+ | 扩展 | Timeline、独立桌面应用、协作空间及更多集成。具体顺序待评审。 |

## 交付约束

采用垂直切片，按 Linear Issue 动态分配，持续集成并逐段验收。V0.5 沿用生态互通口径。可选规划保留，强制每日计划、主动审计和提醒不作 V1.0 前提。正式登录注册后置。任何远程写入先具备身份与最小权限控制。

**TO_VERIFY** 正式认证、平台可用性及后续扩展的具体版本。路线依据技术证据和用户裁决调整，当前无固定交付日期。

## 资料与关联

- [发布与验收](../engineering/ACCEPTANCE.md)
- [HAN-201 Java 与 Supabase 验证](https://linear.app/han-b1ng/issue/HAN-201)
- [HAN-202 普通 AI 验证](https://linear.app/han-b1ng/issue/HAN-202)
- [HAN-203 图谱和部署验证](https://linear.app/han-b1ng/issue/HAN-203)
