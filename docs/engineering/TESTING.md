---
id: ENGINEERING-TESTING
status: CONFIRMED
scope: engineering
read_when: ["test-planning","quality-gates","regression"]
requires: ["ENGINEERING-COLLABORATION","DATABASE-CONSTRAINTS"]
decisions: ["DEC-021","DEC-024","DEC-025","DEC-027","DEC-029"]
---

# 测试与环境隔离

## 测试方法

测试按风险分档，不追求覆盖率。**必测**限于出错代价高的规则：知识树循环与并发移动、空间隔离与跨空间拒绝、授权与撤销、统计口径、幂等与版本冲突、数据库迁移。这些用单测或真实数据库集成测试覆盖。普通 CRUD 和 UI 由开发者运行并手动检查，不强制编写测试。核心规则出现缺陷时补回归测试。端到端测试推迟到 V0.9 前再评估。

## 环境与证据

开发、测试、预发布和生产逻辑隔离。优先使用模拟数据与临时数据库，生产不做破坏性测试。CI 只建立必要的格式、类型和构建检查，测试范围逐步增加。验收证据以 CI 结果和实际运行记录为准，失败或未执行的检查按实际记录。

开发、测试、预发布和生产逻辑隔离。优先使用模拟数据与临时数据库，生产不做破坏性测试。CI 分阶段建立格式、Lint、类型、前后端构建与必要测试。Issue 记录验收条件，阶段结果追加 Activity 并关联原始证据。失败或未执行的检查按实际记录，自动化验证功能，人工判断业务及体验。

**PROPOSED** JUnit 5、Mockito、Spring Boot Test/MockMvc、Testcontainers PostgreSQL、Vitest、Vue Test Utils、Playwright、GitHub Actions。**TO_VERIFY** 工具版本、门禁范围、真实依赖环境及关键 E2E 路径。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
