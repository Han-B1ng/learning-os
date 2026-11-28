---
id: DOMAIN-AUDIT
status: CONFIRMED
scope: domain
read_when: ["operation-history","review-activities","personal-audit"]
requires: ["DOMAIN-TASK"]
decisions: ["DEC-017","DEC-023","DEC-024","DEC-027"]
---

# 操作、学习记录与审计

## 三类记录

| 记录 | 当前边界 |
| --- | --- |
| Activity History | 首版基础能力。追溯用户或 AI 的操作，记录操作者、入口和实际变更。 |
| Learning History | 学习成果、复习与过程记录，分阶段扩展。保留既有成果，复习活动独立记录。 |
| Learning Audit | 用户主动进行的每日或周期总结，后期可选。 |

复习不覆盖原任务的完成状态，不自动增加有效主任务数。用户如需安排新的可验收行动，可主动创建任务。现有个人学习审计自动化独立运行。

## 未决事项

**TO_VERIFY** 基础操作记录的详细字段、事务一致性、版本记录、隐私、可见性、脱敏和保留期限。**FUTURE** 复习活动字段、界面、间隔复习方法及迁移版本待研究。研究样例中的复习间隔仅用于可调实践模板。

## 资料与关联

- [AI 操作审计](../integration/AUTHORIZATION.md)
- [IES 学习实践指南](https://ies.ed.gov/ncee/wwc/PracticeGuide/1)
- [AERO 间隔学习与提取练习](https://www.edresearch.edu.au/guides-resources/practice-guides/spacing-and-retrieval-practice-guide-full-publication)
