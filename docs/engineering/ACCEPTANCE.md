---
id: ENGINEERING-ACCEPTANCE
status: CONFIRMED
scope: engineering
read_when: ["acceptance-review","definition-of-done"]
requires: ["ENGINEERING-TESTING","PRODUCT-ROADMAP"]
decisions: ["DEC-021","DEC-022","DEC-023","DEC-028"]
---

# 验收与完成标准

## Definition of Done

成果满足 Issue 的目标和验收条件，遵守最新业务和架构规范。完成针对性测试与自查，按风险做独立评审，同步受影响文档和契约，报告真实证据、已知问题及范围，并完成 Linear Activity。不存在已知阻断问题，由用户或明确授权者验收。纯文档变更采用对应的文档检查。

| 层 | 验收内容 |
| --- | --- |
| L1 Technical | 构建、测试、类型、约束等技术证据。 |
| L2 Functional | 实际运行、业务逻辑、异常路径与需求。 |
| L3 Product | 用户主导体验、价值、视觉与效率判断。 |

## 执行与跟踪

按真实团队工作流推进，需复核当前状态名称。Backlog、Todo、In Progress、In Review、Acceptance、Done 是目标流程示意。验收失败的原需求留原 Issue，独立缺陷关联 Bug，新构想进入 Backlog，架构分歧先研究和记录，非阻断技术债按需独立跟踪。

各版本范围以[版本路线](../product/ROADMAP.md)为准。V0.1 以实测证据验收，V0.9 验证实际体验、安全和稳定性，V1.0 须经人工验收及数据迁移授权。**TO_VERIFY** 实际验收角色、各验证切片的通过标准及现有 Linear 状态映射。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
