---
id: ENGINEERING-ACCEPTANCE
status: CONFIRMED
scope: engineering
read_when: ["acceptance-review","definition-of-done"]
requires: ["ENGINEERING-TESTING","PRODUCT-ROADMAP"]
decisions: ["DEC-021","DEC-022","DEC-023","DEC-028","DEC-029"]
---

# 验收与完成标准

## Definition of Done

日常任务：满足 Issue 目标，CI 通过，开发者自行运行并核对过，同步受影响文档，报告真实证据和已知问题，无已知阻断问题。纯文档变更做链接与格式检查。

版本里程碑（V0.1、V0.9、V1.0）：由用户做人工验收，判断业务逻辑、体验和价值。日常任务不设分层验收。

## 执行与跟踪

按真实团队工作流推进，需复核当前状态名称。Backlog、Todo、In Progress、Done 是最小流程，其余状态按需增加。验收失败的原需求留原 Issue，独立缺陷关联 Bug，新构想进入 Backlog，架构分歧先研究和记录，非阻断技术债按需独立跟踪。

各版本范围以[版本路线](../product/ROADMAP.md)为准。V0.1 以实测证据验收，V0.9 验证实际体验、安全和稳定性，V1.0 须经人工验收及数据迁移授权。**TO_VERIFY** 实际验收角色、各验证切片的通过标准及现有 Linear 状态映射。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
