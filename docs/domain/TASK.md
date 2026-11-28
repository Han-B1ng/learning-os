---
id: DOMAIN-TASK
status: CONFIRMED
scope: domain
read_when: ["task-model","inbox","task-relations"]
requires: ["DOMAIN-WORKSPACE","DOMAIN-KNOWLEDGE-TREE"]
decisions: ["DEC-010","DEC-012","DEC-023","DEC-024","DEC-030"]
---

# 学习任务与 Inbox

## 任务与归属

任务是有限、可验收的学习活动。成熟任务管理能力沿用适合学习场景的 Linear 思路，具体切片和字段优先级按产品范围确定。已归属任务只有一个主要板块，可关联同空间的多个节点和任务，也可关联外部资料。移动任务时统计随归属转移。链接不会复制任务或改变统计归属。

Inbox 是空间级待处理区。用户可只输入一段想法，板块、标签、优先级和日期均可之后补充。未归属默认 Backlog，不参与知识图谱统计。整理时选择主要板块，仍可保留 Backlog，决定执行后再改为 Todo。**CONFIRMED** Inbox 是统一任务模型的未归属视图：`node_id` 为空即 Inbox，不单独建表。数据库以 CHECK 约束保证未归属任务没有父任务，且不计入统计。

父任务和子任务属于同一板块，跨板块关系使用引用。子任务全部完成后，父任务由用户独立验收。子任务不单独增加图谱有效主任务数。

## 属性与待定项

开始/截止时间均可选。**PROPOSED** 模型包含稳定 ID、标题、Markdown 描述、状态、优先级、标签、负责人、耗时、验收标准、自定义字段和资源引用。优先级参考 Urgent、High、Medium、Low、No Priority。Related、Blocking/Blocked by、Duplicate 等关系按实现优先级确认。

**TO_VERIFY** 空标题或草稿处理、未归属的状态约束、归入板块时状态映射、父子深度与移动一致性、关系循环及可读任务编号。日期语义见[自主规划](PLANNING.md)。

## 资料与关联

- [工作流](WORKFLOW.md)
- [图谱统计](GRAPH.md)
