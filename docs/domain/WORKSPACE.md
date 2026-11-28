---
id: DOMAIN-WORKSPACE
status: CONFIRMED
scope: domain
read_when: ["workspace-model","tenant-isolation"]
requires: ["PRODUCT-REQUIREMENTS"]
decisions: ["DEC-013","DEC-024","DEC-025","DEC-030"]
---

# 工作空间

## 数据与权限边界

个人默认获得一个空间，可自行新增和切换。每个 Workspace 拥有一套知识树和任务数据，隔离工作流、模板、自定义字段、图谱、计划和业务连接授权。学科以空间内知识节点组织。个人空间的逻辑根默认展示 Me，未来团队空间可展示团队名称。

同空间内允许跨方向或板块引用。跨空间知识链接、任务关系、统计及联合图谱均不支持。AI 可分别获得多个空间授权，每次调用须明确目标空间。服务端逐次核对身份、目标资源归属和操作权限。未来教师身份本身不授予私人空间访问权。

## 待设计

- **PROPOSED** 空间名称、图标、归档/恢复与确认删除的交互及个人偏好存储。
- **TO_VERIFY** 资源和授权跨空间时能否在 Service 和数据库层均被拒绝。身份映射及成员模型待细化。
- **FUTURE** 共享、团队、成员邀请、角色权限、教师生态和空间复制迁移。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
