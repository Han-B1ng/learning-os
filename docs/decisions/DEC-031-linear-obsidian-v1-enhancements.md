---
id: DEC-031
title: "Linear 执行流与 Obsidian 视图首版增强基线"
status: CONFIRMED
date: 2026-11-29
scope: "产品与领域规则"
depends_on: []
amends: ["DEC-009","DEC-010","DEC-016","DEC-023","DEC-024","DEC-026","DEC-030"]
---

# DEC-031 · Linear 执行流与 Obsidian 视图首版增强基线

## Context

完成 V001~V004 后端核心与 Penpot 前端设计审稿后，需将个人版高价值的 Linear 执行效率能力、Obsidian 局部视图与双链能力、以及 UI 设计稿与数据库之间的字段差集统一固化为首版（V1）定稿基线，同时明确前端工程性能边界。

## Decision

1. **任务模型补齐与空间级稳定编号**：
   - 每个 Workspace 拥有短前缀（如 `LOS`）与单调递增计数，生成空间级人类可读任务编号（如 `LOS-16`），跨知识板块移动任务时编号保持不变。
   - `tasks` 正式支持优先级（`urgent`、`high`、`medium`、`low`、`none`）、可选 `start_date` / `due_date`、Inbox 暂缓唤醒时间 `snoozed_until`、以及查询板块任务时可选聚合整棵子树（`includeSubtree=true`）。
   - 支持同空间任务先修阻塞关系（`Blocked by / Blocking`，禁止自阻塞与有向环）及轻量学习任务模板（创建时复制预填描述与子任务清单）。
2. **知识树收藏、固定坐标与双链反链**：
   - `knowledge_nodes` 支持星标收藏（`is_favorite`）与可选图谱固定坐标（`pinned_x`、`pinned_y`，拖拽锁定空间记忆，未锁定时客户端自动布局）。
   - 支持通用外部资料链接（`external_resources`，挂载于板块或任务，首版存标题、URL 与类型）及描述内 `[[双链]]` 解析与反向链接（Backlinks）汇总查询。
3. **Obsidian 视图增强与自定义视图**：
   - 除空间全局图谱外，板块页提供 1~2 跳局部伴随图谱（Local Graph）与图谱透镜（孤岛检测、阻塞/待验收瓶颈高亮）。
   - 侧栏 `Views` 承载可保存的自定义筛选与分组配置（`saved_views`）。
   - Cycles（周冲刺）、Milestones（跨学科阶段目标）、左右双窗分屏与图谱生长延时回放归入 V1.1 进阶范围。
4. **Linear 纯粹工作台规范与前端性能边界**：
   - 采用零横分割线单栏侧栏、中性选中态（不占用五色统计语义）、左上角集成搜索与快速新建、侧栏 `0px` 完全收起与单键快捷键中枢。
   - 前端坚持 TanStack Vue Query 内存缓存与乐观更新、长列表虚拟滚动、G6 Canvas/LOD 渲染与纯 Markdown 轻量双链；明确不做浏览器端 IndexedDB 离线双向同步引擎与重型富文本块编辑器。

## Constraints

空间隔离、唯一主归属与 DEC-012/030 五色子树统计口径保持不变。新增持久化结构一律通过 `V005+` 增量迁移交付，禁止改写 `V001`~`V004`。前端按壳层导航（F1）、任务执行流（F2）、图谱与连接（F3）分阶段交付。

## Rationale

以最小的数据模型增量打通“Linear 高频行动推进 + Obsidian 跨学科空间连接”，并提前锁死前端复杂度上限。

## Verification

验证 `V005` 迁移、空间级任务编号并发唯一性、先修依赖防环、子树任务查询、反链聚合与前端三阶段构建测试。

## References

- [DEC-009](./DEC-009-knowledge-tree.md) · [DEC-010](./DEC-010-task-workflow.md) · [DEC-016](./DEC-016-graph-engine.md) · [DEC-023](./DEC-023-product-scope-and-roadmap.md) · [DEC-024](./DEC-024-workspace-inbox-and-learning-activity.md) · [DEC-026](./DEC-026-modular-monolith-and-sse.md) · [DEC-030](./DEC-030-domain-model-baseline.md)
- [决策索引](./INDEX.md)
