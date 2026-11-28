---
id: ENGINEERING-GIT
status: CONFIRMED
scope: engineering
read_when: ["git-workflow","local-docs","pull-request-review"]
requires: ["ENGINEERING-COLLABORATION"]
decisions: ["DEC-019","DEC-020","DEC-028"]
---

# Git、Worktree 与评审流程

## 日常工作流

GitHub Flow 以 main 为稳定分支，按 Linear Issue 创建短期任务分支。分支可用 docs/HAN-xxx-topic、feat/、fix/、refactor/ 或 spike/。按完整逻辑单元使用 Conventional Commits。Worktree 按需隔离并行目录，并行任务仍须协调公共接口和依赖。

文档优先在本地编写、检查和提交。完整板块经用户验收后，再按明确授权批量 Push、创建远程 PR 或 Merge。已有 PR、分支和用户修改受保护。生产部署需单独授权，默认禁用 Force Push。

## 审查和合并

PR 关联 Issue，写明需求、改动范围、实测证据、风险和未验证项。简单文档自查。一般业务功能执行独立审查及必要测试；公共 API 检查受影响模块，数据库迁移专项验证，认证权限严格审查，核心架构另需用户确认。合并由用户或明确授权者决定。CI 和测试证据优先于口头声明。

**TO_VERIFY** Worktree 在实际工具中的支持、分支保护、GitHub Actions、PR 模板和 Linear GitHub 关联能力。当前文档交付不预配置这些设施。

## 资料与关联

- [测试规范](TESTING.md)
- [验收规范](ACCEPTANCE.md)
