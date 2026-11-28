---
id: DESIGN-INTERACTION
status: CONFIRMED
scope: design
read_when: ["ui-prototype","graph-ux","quick-capture"]
requires: ["DESIGN-PRINCIPLES","PRODUCT-REQUIREMENTS","DOMAIN-GRAPH"]
decisions: ["DEC-009","DEC-016","DEC-023","DEC-024"]
---

# 导航与交互设计

## 工作台方向

默认入口为图谱。左侧统一 Workspace Switcher、Inbox、My Tasks、Graph、Dashboard、可展开 Knowledge Tree 与 Settings。侧栏可折叠、调宽。顶部显示当前视图、搜索、筛选和快捷操作。中央可展示 Graph、Board、List 或 Dashboard。任务详情按需打开侧面板。从图谱或侧栏进入板块后可切换 List/Board。**FUTURE** 可自定义启动页及 Timeline。

## 首版交互

- 全局搜索、快速捕获、右键上下文菜单和详情面板。Inbox 捕获最小输入为想法文字，默认 Backlog 且未归属。
- 图谱支持悬浮摘要、进入板块、缩放、平移、Focus、Filter 及 Reset View。键盘可达且状态不只用颜色表达。
- 拖放、命令面板、撤销及快捷键逐步完善。撤销须遵守权限和并发约束。**FUTURE** 批量操作、macOS 全局快捷捕获、分享菜单或浏览器入口。

**PROPOSED** Cmd+K 为命令面板候选快捷键。**TO_VERIFY** 导航顺序、窄窗口、键位冲突、布局固定与保存、视觉位置拖动与真实归属移动的区分、手势、图标和性能。所有原型示例使用模拟数据。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
