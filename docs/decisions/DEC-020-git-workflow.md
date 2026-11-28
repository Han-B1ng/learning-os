---
id: DEC-020
title: "GitHub Flow 与 PR 审查"
status: CONFIRMED
date: 2026-11-28
scope: "版本控制"
depends_on: []
---

# DEC-020 · GitHub Flow 与 PR 审查

## Context

并行开发及审查需要统一的 Git 工作方式。

## Decision

采用 GitHub Flow，按 Linear Issue 创建任务分支，通过 PR 审查，并按风险分级授权合并。尝试使用 Git Worktree 进行并行开发。

## Constraints

分支保护与 CI 配置稍后实施。合并须服从风险分级授权。

## Rationale

用任务分支与 PR 保留每项变更的审查记录。

## Verification

尝试 Worktree 并行开发，并在后续确定分支保护与 CI 配置。

## References

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [DEC-019 AI 协作与交接](./DEC-019-ai-collaboration.md)
- [DEC-021 质量验证与人工验收](./DEC-021-quality-assurance.md)
