---
id: DATABASE-MIGRATIONS
status: CONFIRMED
scope: database
read_when: ["schema-change","migration-review"]
requires: ["DATABASE-CONSTRAINTS"]
decisions: ["DEC-005","DEC-025"]
---

# Flyway 迁移规范

## 唯一迁移入口

应用 schema 使用 Flyway 版本化 SQL。Supabase 的平台 schema 由平台管理。Supabase CLI 与应用 Flyway 不并行管理同一应用结构。迁移脚本提交 Git，flyway_schema_history 保存版本与校验信息。

已进入共享环境的迁移均不得改写，包括已分发但尚未执行的版本。修复以新的增量版本交付。脚本编号须协调避免冲突。以 V001__init_workspace.sql 为命名示例，实际顺序由依赖决定。表与字段采用 snake_case，索引 idx_、唯一约束 uq_、外键 fk_、检查约束 ck_。

## 验证与发布

区分开发、测试和生产。测试空库初始化与旧版本升级，高风险迁移前准备可验证的备份和恢复方案。迁移角色与应用角色分离，按需授权。禁止绕过迁移直接修改生产 schema。

**TO_VERIFY** Flyway/JDK/Supabase 连接方式、受控执行位置和时机、角色权限、事务与非事务 DDL、恢复策略和生产/测试隔离。V0.0 只确认规范。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
