---
id: ENGINEERING-GIT
status: CONFIRMED
scope: engineering
read_when: ["git-workflow","local-docs","pull-request-review"]
requires: ["ENGINEERING-COLLABORATION"]
decisions: ["DEC-019","DEC-020","DEC-028","DEC-029"]
---

# Git、Worktree 与评审流程

## 日常工作流

GitHub Flow 以 main 为稳定分支，按 Linear Issue 创建短期任务分支。分支可用 docs/HAN-xxx-topic、feat/、fix/、refactor/ 或 spike/。按完整逻辑单元使用 Conventional Commits。Worktree 按需隔离并行目录，并行任务仍须协调公共接口和依赖。

文档和代码都在本地完成并自查后，推送任务分支并直接创建 PR，不再按板块等待逐项验收。纯文档变更可自行合并。已有 PR、分支和用户修改受保护。生产部署需单独授权，默认禁用 Force Push。

## 审查和合并

PR 关联 Issue，写明改动范围、实际证据和未验证项。认证权限与数据库迁移须严格审查并经用户确认后合并；公共 API 与核心架构变更先由用户确认。其余变更由开发者自行合并，AI 评审可选。CI 结果优先于口头声明。

**TO_VERIFY** Worktree 在实际工具中的支持、分支保护、GitHub Actions、PR 模板和 Linear GitHub 关联能力。当前文档交付不预配置这些设施。

## 资料与关联

- [测试规范](TESTING.md)
- [验收规范](ACCEPTANCE.md)
