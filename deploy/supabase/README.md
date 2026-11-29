# Supabase 部署与验收

适用于 Learning OS 的 PostgreSQL 17 测试项目。先在 Dashboard 禁用 Data API，再按顺序执行 [初始化 SQL](00_init_roles_and_hardening.sql) 的三个事务。业务表和迁移历史由 Flyway 创建。

## 连接方式

| 用途 | 端口 | JDBC 用户名 | JDBC 参数 |
| --- | --- | --- | --- |
| Flyway Direct | `5432` | `learning_os_migrator` | `sslmode=require` |
| Flyway Session Pooler | `5432` | `learning_os_migrator.<ref>` | `sslmode=require` |
| Java Transaction Pooler | `6543` | `learning_os_app.<ref>` | `sslmode=require&prepareThreshold=0` |

从同一个隔离项目的 Connect 面板取主机和端口。Direct 受本机 IPv6 与项目 IPv4 能力影响，无法直连时用 Session Pooler。通过进程环境注入 Flyway 的 `FLYWAY_DB_URL`、`FLYWAY_DB_USERNAME`、`FLYWAY_DB_PASSWORD`，以及应用的 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`。密码单独传给 JDBC。

## 执行顺序

1. 以 `postgres` 执行 SQL 第 1 段。对首次创建的角色，在本机交互式 `psql` 中分别运行 `\password learning_os_migrator` 和 `\password learning_os_app`。空 schema 将 PostgREST 的暴露范围限制在无表、无函数的 schema，并处理禁用 Data API 后因占位 schema 缺失导致的 `503 PGRST002`。 [Supabase 故障说明](https://supabase.com/kb/troubleshooting/schema-pg-pgrst-no-exposed-schemas-does-not-exist)
2. 重新连接为 `learning_os_migrator` 并执行第 2 段。该角色有 `public` 的 `USAGE, CREATE`，拥有 Flyway 创建的表。通过已设置的 `FLYWAY_DB_*` 启动后端，确认目标版本迁移成功后停止本次启动的进程。
3. 在迁移角色连接中执行第 3 段，再以应用配置启动后端。应用角色有 schema `USAGE`，对迁移角色拥有的 `public` 业务表仅有 DML，且无 Flyway 历史表访问权限。RLS 只为该角色放行业务表 DML，Workspace 授权由 Java 校验。每次增量 Flyway 迁移新增表后，在开放应用流量前用迁移角色重跑第 3 段，并复核新表的所有权、RLS、应用 DML 和匿名角色权限。第 3 段动态扫描迁移角色拥有的 `public` 中的表，将 Flyway 历史表排除在业务策略之外。

若新库没有业务表却报 schema 非空，检查 `public.rls_auto_enable()`。HAN-201 在隔离库里临时将该函数移入专用空 schema，保持 `ensure_rls` 触发器启用，待 Flyway 完成后移回函数并删除临时 schema。执行这项恢复前应核对目标函数为该触发器所用，保留 `baseline-on-migrate: false`。

## 验证探针

以迁移角色查询 Flyway 历史；在仅应用 V001、V002 的新库中应有两条成功记录。

```sql
SELECT version, success
FROM public.flyway_schema_history
ORDER BY installed_rank;
```

在本机启动后端验证连接。迁移阶段设置 `FLYWAY_ENABLED=true` 并提供完整的 `FLYWAY_DB_*`，应用验收阶段设置 `FLYWAY_ENABLED=false`。

```sh
cd backend
SERVER_ADDRESS=127.0.0.1 mvn spring-boot:run
# 在另一终端执行，预期 HTTP 200 且 database 为 UP。
curl --fail-with-body http://127.0.0.1:8080/api/v1/health
```

应用角色 JDBC 探针复用同一个参数化 `PreparedStatement`，跨事务重复执行 `SELECT CAST(? AS integer) * 2`。两条独立 JDBC 连接关闭自动提交后，A 执行 `SELECT pg_advisory_xact_lock(1, 2)`，B 执行 `SELECT pg_try_advisory_xact_lock(1, 2)` 应得 `false`。B 回滚、A 提交后，B 在新事务中再执行应得 `true`。业务 CRUD 在事务中回滚。每条 DDL 单独开启事务，验证 `CREATE TABLE`、`ALTER TABLE`、`DROP TABLE public.tasks` 和 `TRUNCATE` 均返回 `42501`，然后回滚。

REST 使用有效匿名凭据。在本机从环境读入 `SUPABASE_API_BASE_URL` 与 `SUPABASE_ANON_KEY`，将 `REST_PROBE_WORKSPACE_ID` 设为已在测试库确认不存在的 UUID。以下命令使用 curl 8.3 或以上的环境变量展开，使 Key 无须出现在命令参数中。legacy `anon` JWT 也可以作为 Bearer token 发送。

```sh
curl --silent --show-error --include \
  --variable %SUPABASE_ANON_KEY --expand-header 'apikey: {{SUPABASE_ANON_KEY}}' \
  "${SUPABASE_API_BASE_URL}/rest/v1/workspaces?select=id&limit=1"

curl --silent --show-error --include --request PATCH \
  --variable %SUPABASE_ANON_KEY --expand-header 'apikey: {{SUPABASE_ANON_KEY}}' \
  --header 'Content-Type: application/json' --data '{"name":"HAN-201-no-match"}' \
  "${SUPABASE_API_BASE_URL}/rest/v1/workspaces?id=eq.${REST_PROBE_WORKSPACE_ID}"
```

HAN-201 使用 publishable key 实测两者均返回 `404 PGRST205`。GET 加 `Accept-Profile: public`，PATCH 加 `Content-Profile: public` 后，两者均返回 `406 PGRST106`。带 legacy `anon` key 的结果待验证。

## 恢复 Data API

未来确需启用时，在目标项目以数据库管理员执行以下命令，恢复由 Dashboard 管理暴露范围。保持替代 schema 为空，并在 Dashboard 配置专用 API schema，排除 `public`。启用后复测匿名读写和 ACL。

```sql
BEGIN;
ALTER ROLE authenticator RESET pgrst.db_schemas;
NOTIFY pgrst;
COMMIT;
```
