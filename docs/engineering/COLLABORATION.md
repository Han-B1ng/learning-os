---
id: ENGINEERING-COLLABORATION
status: CONFIRMED
scope: engineering
read_when: ["issue-execution","handoff","linear-activity"]
requires: ["PRODUCT-ROADMAP"]
decisions: ["DEC-019","DEC-020","DEC-028","DEC-029"]
---

# 协作与 Linear 执行

## 权责与证据

用户决定产品、授权调度及最终验收。GPT 负责讨论、研究、评审和 Notion 归档；Codex 负责本地迁移、实现和检查；Grok Bot 按需承接外围协调及辅助；其他 AI 由用户按实际需要安排。Notion 存档讨论与待迁移设计，GitHub 保存经评审的正式工程资产，Linear 追踪执行。新旧确认冲突使用修订决策记录。

执行顺序为理解、检查、规划、实施、验证、评审、报告、验收。前置阅读按任务加载必要文档、代码与契约。采用小而完整的变更，报告实际证据、范围、未决事项和 Git 状态。局部细节自主处理，授权范围执行后汇报。公共 API、数据库、安全或架构的重要变更先讨论。远程代码操作、生产部署和永久删除须明确授权。

## Linear Activity

每个相关 Issue 在开始和完成时各追加一条评论，完成评论附证据链接；遇到阻塞才额外记录。每条聚焦实际变化、证据和下一步。未验收不标 Done。独立缺陷、新需求和技术债按需关联 Issue。访问失败时报告缺口和待补记录。

按实际需要、权限和工具支持使用 Projects、Milestones、Initiatives、Cycles、Triage、子任务、依赖、标签、优先级、估算、模板、自定义视图、Timeline、资源及 GitHub 集成。Issue Activity 跟单项执行，Project Updates 每个版本一次，写阶段成果、风险和下一步。研究反馈回到[设计参考](../design/REFERENCES.md)。团队工作流和项目配置调整需另行确认。

深度使用 Linear 的研究是顺带观察，不构成每个 Issue 的义务。

## 资料与关联

- [HAN-199](https://linear.app/han-b1ng/issue/HAN-199)
- [HAN-200](https://linear.app/han-b1ng/issue/HAN-200)
- [Git 工作流](GIT.md)
- [验收](ACCEPTANCE.md)
