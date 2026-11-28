---
id: DESIGN-PRINCIPLES
status: CONFIRMED
scope: design
read_when: ["design-system","ui-review","accessibility"]
requires: ["PRODUCT-PRINCIPLES"]
decisions: ["DEC-012","DEC-014","DEC-016"]
---

# 设计系统与体验原则

## 体验规范

采用 Content First、Calm Interface、High Density、Consistency、Progressive Disclosure、Desktop First、Accessible。使内容易扫读、界面克制、操作可预测；保证键盘可达和合理对比，状态有文字或图标等辅助表达。

使用 Color、Typography、Spacing、Radius、Elevation、Motion、Density、Layout 令牌。Tailwind CSS 与 shadcn-vue 提供基础组件，任务卡片、知识树、图谱、工作流等业务组件归各自模块。首版支持浅色、深色、跟随系统。**FUTURE** 信息密度调节、强调色、图谱外观和自定义主题分阶段研究。

## 验收方向

按 Environment（窗口、设备、运行环境）、Appearance（主题、对比、状态）、Hierarchy（信息层级、密度、规模）检查。覆盖空态、长文本、装载、失败、断网和大量任务/节点。图谱颜色遵守统计语义。

**TO_VERIFY** 具体令牌值、字级、动画、布局尺寸及 WCAG 适用目标留待 V0.4 原型验证。

## 资料与关联

- [设计研究](REFERENCES.md)
- [图谱统计语义](../domain/GRAPH.md)
