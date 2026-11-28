# 后端工程规范

继承[根 AGENTS](../AGENTS.md)。按 [backend_development 与相关路由](../docs/index.yaml)加载文档；涉及公共 API、数据库、权限和跨模块规则时加入对应风险阅读。

- 使用 Spring Boot Java 模块化单体。初期单 Maven 模块，通过 Package 和公开 Java 接口隔离业务职责。禁止直接访问其他模块的内部 Mapper，跨模块只读统计用明确的查询接口。
- MyBatis-Plus 处理常规访问与 CRUD，复杂 JOIN、递归与聚合保留参数化显式 SQL。Flyway 管理应用 schema，数据库约束与服务校验共同保护完整性，迁移与应用账号权限分离。
- Service 统一验证身份、Workspace 归属和操作授权，维护事务、并发、必要幂等与审计。测试身份仅限受控环境；远程验证须先具备 HTTPS、隔离与最小授权。
- REST 与 MCP 复用同一业务服务及约束。SSE 在提交后发送变更信号，按空间隔离，查询和写入仍使用业务契约。SSE 协议细节及平台能力待验证。
- 按实际风险执行单测、真实数据库集成与关键端到端检查，重点覆盖隔离、拒绝越权、状态冲突、迁移与恢复。构建、测试命令和版本以真实工程为准。

[后端架构](../docs/architecture/BACKEND.md) · [数据库约束](../docs/database/CONSTRAINTS.md) · [工程安全](../docs/engineering/SECURITY.md) · [测试规范](../docs/engineering/TESTING.md)
