---
id: DATABASE-OVERVIEW
status: CONFIRMED
scope: database
read_when: ["data-model","identity-data","postgres-design"]
requires: ["DOMAIN-WORKSPACE","DOMAIN-TASK","DOMAIN-WORKFLOW"]
decisions: ["DEC-003","DEC-004","DEC-025","DEC-030"]
---

# 数据库逻辑模型

## 已确认模型

Supabase PostgreSQL 持久化业务事实。正式认证为 Supabase Auth 与 Java 业务授权，正式登录、注册和 JWT 实现后置。受控开发或测试可使用固定测试用户，Workspace 归属和数据隔离从第一天保留。远程 AI 验证使用独立、可撤销的最小授权。

核心实体 ID 用 PostgreSQL 原生 uuid，由 Java 统一生成 UUID v7。人类可读任务编号独立设计。UUID 不能充当权限凭证，内置时间戳不替代创建时间。关联表可采用组合主键或唯一约束。

知识节点采用邻接表（parent_id），使用递归 CTE 查询层级与汇总，跨节点引用单独持久化。业务只维护一套树。自定义字段使用独立定义表和任务 JSONB 值，使用稳定字段 ID 作为键。状态、归属、日期等核心字段采用关系型列，Java 校验字段类型、有效定义、继承和移动后的配置。

## 概念实体候选

- 身份与归属。users、workspaces、workspace_members。
- 知识与任务。knowledge_nodes、tasks、task_relations、knowledge_links、task_knowledge_links。Inbox 在逻辑上为未归属任务视图。
- 配置、标签与历史。workflows、workflow_statuses、task_templates、custom_field_definitions、labels、task_labels、activity_logs。

## 未决与验证

**PROPOSED** JUG、统一身份上下文与测试/正式 Provider。**TO_VERIFY** JDK、JUG/JDBC/MyBatis 类型映射、真实索引性能、Auth subject 映射、递归查询及并发循环检查。字段作用域、选择项 ID、缺省/null、类型迁移、表基数及物理模型待定。**FUTURE** 瓶颈出现后再评估物化路径、闭包表或图分析。Cycle、Milestone 和主动学习审计按实际功能新增结构。

## 资料与关联

- [RFC 9562](https://www.rfc-editor.org/rfc/rfc9562.html)
- [PostgreSQL UUID 类型](https://www.postgresql.org/docs/current/datatype-uuid.html)
- [JUG](https://github.com/cowtowncoder/java-uuid-generator)
- [数据约束](CONSTRAINTS.md)
