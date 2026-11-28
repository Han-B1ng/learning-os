---
id: ARCHITECTURE-MODULES
status: CONFIRMED
scope: architecture
read_when: ["module-design","dependency-review"]
requires: ["ARCHITECTURE-OVERVIEW"]
decisions: ["DEC-018","DEC-026"]
---

# Java 模块边界

## 演进方式

起步采用单 Maven 模块，以 Java Package 区分业务边界。模块之间通过公开的 Java 接口协作，禁止直接使用其他模块内部 Mapper。复杂跨模块只读查询可通过显式查询服务和 SQL JOIN 实现。写操作遵循所属模块业务规则。避免循环依赖。

## 模块候选

| 模块 | 负责 |
| --- | --- |
| identity、workspace | 身份上下文、数据空间及业务授权。 |
| knowledge、task | 知识树、引用、任务、Inbox 与父子关系。 |
| workflow | 稳定状态语义、配置继承、模板、自定义字段。 |
| graph、activity | 只读派生统计及操作追溯。 |

**PROPOSED** 上表为职责拆分，具体包名、公开接口和依赖在首个相应垂直切片中确认。**TO_VERIFY** 跨模块写入的编排、事务和依赖检查。**FUTURE** 按需使用 Spring Modulith 验证边界与管理事件。规划、复习和审计有实际功能后再新增模块。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
