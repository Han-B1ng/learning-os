---
id: ENGINEERING-TESTING
status: CONFIRMED
scope: engineering
read_when: ["test-planning","quality-gates","regression"]
requires: ["ENGINEERING-COLLABORATION","DATABASE-CONSTRAINTS"]
decisions: ["DEC-021","DEC-024","DEC-025","DEC-027"]
---

# 测试与环境隔离

## 测试方法

采用测试金字塔。快速单测覆盖关键规则，集成测试经过真实约束和迁移，少量端到端测试覆盖关键入口。核心逻辑可适度 TDD。缺陷先复现并留回归，普通 CRUD 与测试同步，UI 结合组件检查与人工体验，Spike 按验证目标记录证据。覆盖重点优先于固定覆盖率。

- 知识树循环、并发移动、空间隔离与跨空间关系拒绝。
- Inbox 不统计，父任务不自动完成，模板/继承及状态迁移。
- 引用去重、归档完成保留、回收站恢复。
- 自然语言读写、只读授权、撤销、最小权限、回执和同步。
- 幂等、版本冲突、数据库迁移与数据一致性。

## 环境与证据

开发、测试、预发布和生产逻辑隔离。优先使用模拟数据与临时数据库，生产不做破坏性测试。CI 分阶段建立格式、Lint、类型、前后端构建与必要测试。Issue 记录验收条件，阶段结果追加 Activity 并关联原始证据。失败或未执行的检查按实际记录，自动化验证功能，人工判断业务及体验。

**PROPOSED** JUnit 5、Mockito、Spring Boot Test/MockMvc、Testcontainers PostgreSQL、Vitest、Vue Test Utils、Playwright、GitHub Actions。**TO_VERIFY** 工具版本、门禁范围、真实依赖环境及关键 E2E 路径。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
