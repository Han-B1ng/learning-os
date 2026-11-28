# 前端工程规范

继承[根 AGENTS](../AGENTS.md)。按 [frontend_development 与相关路由](../docs/index.yaml)加载文档；涉及公共 API、统计、安全或实时更新时加入对应风险阅读。

- 使用 Vue 3 和 TypeScript。Axios 管理 HTTP，Pinia 管理界面及客户端偏好，TanStack Vue Query 管理服务端数据、缓存和失效。服务端事实只保留一个查询缓存来源。
- 复用设计令牌和已有基础组件。业务组件保留在所属模块，G6 封装在图谱适配层。界面状态须支持键盘操作、对比度和非颜色提示。
- 优先在客户端完成布局、视觉计算和获授权范围内的局部处理。权限、统计语义、最终业务校验及持久化由服务端负责。局部数据的筛选不得当作全量结果。
- SSE 发出变更通知，查询缓存随后按契约刷新。SSE 认证传递、事件格式、重连与缓存粒度仍待实现验证。
- 按风险检查组件、交互和关键端到端路径，覆盖适用的加载、空态、错误、大规模数据与可访问性。构建、测试命令和版本以真实工程为准。

[前端架构](../docs/architecture/FRONTEND.md) · [交互规范](../docs/design/INTERACTION.md) · [测试规范](../docs/engineering/TESTING.md)
