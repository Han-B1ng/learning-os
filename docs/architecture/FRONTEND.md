---
id: ARCHITECTURE-FRONTEND
status: CONFIRMED
scope: architecture
read_when: ["vue-development","server-cache","realtime-updates"]
requires: ["ARCHITECTURE-TECH-STACK","DOMAIN-GRAPH"]
decisions: ["DEC-014","DEC-016","DEC-026","DEC-031"]
---

# Web 前端架构

## 状态与同步

Axios 承担 HTTP，Pinia 保存客户端界面和偏好，TanStack Vue Query 管理服务端数据、缓存、去重和失效刷新。服务端事实只由对应查询缓存维护。初期写入后使相关缓存失效，重新聚焦时按需刷新。多入口同步阶段直接采用 SSE，无专门的定时轮询过渡。事务提交后通知，按 Workspace 隔离，断线重连后重新拉取数据。SSE 发送变更信号，业务写入仍通过 API。

## 客户端计算

G6 封装为可替换的图谱适配组件。布局、视觉大小/颜色映射、动画、缩放拖动、表单即时校验、Markdown 安全渲染、图表和局部预览优先在客户端。局部筛选和排序只作用于已加载、获授权的数据；服务端提供必要的权威统计。视觉计算不得更改业务统计含义。用户主动 Pin 固定节点时持久化坐标，其余采用客户端布局与缩放 LOD 降噪。坚持 Vue Query 乐观更新、长列表虚拟滚动与纯 Markdown 轻量双链，明确不引入 IndexedDB 离线双向同步引擎与重型富文本块编辑器。

## 待定项

**PROPOSED** app/layouts/modules/shared/api/router/styles 是目录候选；重计算可评估 Web Worker。**TO_VERIFY** 缓存 key、失效粒度、SSE 认证传递和事件格式、重连及代理行为、性能和无障碍。**FUTURE** 用户主动保存布局、其他客户端与离线数据架构均需单独设计。

## 资料与关联

- [Notion 开发档案](https://app.notion.com/p/4262c5fade648169b6a7ecf831683daa)
