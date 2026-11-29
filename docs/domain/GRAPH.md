---
id: DOMAIN-GRAPH
status: CONFIRMED
scope: domain
read_when: ["graph-development","task-statistics"]
requires: ["DOMAIN-KNOWLEDGE-TREE","DOMAIN-TASK","DOMAIN-WORKFLOW"]
decisions: ["DEC-009","DEC-012","DEC-016","DEC-024","DEC-030","DEC-031"]
---

# 知识图谱与统计

## 节点与观察方式

每个 Workspace 有独立图谱。逻辑根与知识节点显示为节点，任务通过悬浮摘要或板块详情查看。层级与引用区分表达，实线归属、虚线关联属于设计方向。Global 看当前空间全局，Focus 看板块子树，Filter 按条件观察。三种方式共享同一数据。

## 统计定义

统计板块自身及全部后代的有效主任务，按任务 ID 去重。已归属的 Backlog、Todo、In Progress、Review、Done 计入总数。取消、回收站、未归属 Inbox、独立复习活动排除。已归档的完成任务仍计入。子任务和引用不增加统计数量，移动随归属转移。

节点大小按有效主任务数非线性缩放。完成率为已完成有效主任务数除以有效主任务总数，分母为零时未定义。默认色按优先级表达执行状态。**CONFIRMED** 颜色与大小均按整棵子树聚合。Backlog 计入总数，因此含未决定 Backlog 的节点不会显示为绿色，界面需说明这一点。

| 条件 | 默认色 |
| --- | --- |
| 有进行中 | 蓝 |
| 无进行中、有待验收 | 黄 |
| 无进行中或待验收、全部有效任务完成且分母非零 | 绿 |
| 无进行中或待验收、部分完成 | 紫 |
| 空或未开始 | 灰 |

用户可自定义颜色，统计语义固定。完成率、绿色和关联密度均不表达知识掌握程度。

## 待验证

**TO_VERIFY** Filter 是否重算统计、归档未完成任务与归档子树口径、根节点表达、非线性映射参数、性能目标与可访问性。**CONFIRMED** 首版支持节点拖拽固定坐标（Pin）、板块内 1~2 跳局部伴随图谱（Local Graph）以及孤岛检测/瓶颈高亮透镜；图谱生长延时回放归入 V1.1。

## 资料与关联

- [图谱交互](../design/INTERACTION.md)
- [HAN-203 图谱验证](https://linear.app/han-b1ng/issue/HAN-203)
