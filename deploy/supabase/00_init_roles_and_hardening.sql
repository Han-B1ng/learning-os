-- 按 README 中的顺序逐段执行。每段是独立事务。
-- 第 1 段：迁移前，以 Supabase 数据库管理员角色 postgres 执行。
BEGIN;

DO $$
BEGIN
    IF current_user <> 'postgres' THEN
        RAISE EXCEPTION 'Run section 1 as postgres';
    END IF;
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'learning_os_migrator') THEN
        CREATE ROLE learning_os_migrator LOGIN;
    END IF;
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'learning_os_app') THEN
        CREATE ROLE learning_os_app LOGIN;
    END IF;
    IF EXISTS (
        SELECT FROM pg_roles
        WHERE rolname IN ('learning_os_migrator', 'learning_os_app')
          AND (NOT rolcanlogin OR rolsuper OR rolcreaterole OR rolcreatedb OR rolreplication OR rolbypassrls)
    ) OR pg_has_role('learning_os_app', 'learning_os_migrator', 'MEMBER') THEN
        RAISE EXCEPTION 'Existing Learning OS roles do not meet the expected permissions';
    END IF;
END $$;

-- 新角色创建后，在本机 psql 里用以下命令交互输入各自独立的 <REPLACE_WITH_STRONG_PASSWORD>。
-- \password learning_os_migrator
-- \password learning_os_app
-- 重跑脚本时沿用现有密码，密码轮换单独执行。

REVOKE CREATE ON SCHEMA public FROM PUBLIC, anon, authenticated, learning_os_app;
GRANT USAGE, CREATE ON SCHEMA public TO learning_os_migrator;
GRANT USAGE ON SCHEMA public TO learning_os_app;

-- Data API 已在 Dashboard 禁用且出现 PGRST002 时，指向专用空 schema。
CREATE SCHEMA IF NOT EXISTS pgrst_no_exposed_schemas;

DO $$
DECLARE
    empty_schema oid := 'pgrst_no_exposed_schemas'::regnamespace;
BEGIN
    IF has_schema_privilege('learning_os_app', 'public', 'CREATE')
       OR NOT EXISTS (
           SELECT FROM pg_namespace
           WHERE oid = empty_schema AND nspowner = 'postgres'::regrole
       )
       OR EXISTS (SELECT FROM pg_class WHERE relnamespace = empty_schema)
       OR EXISTS (SELECT FROM pg_proc WHERE pronamespace = empty_schema)
       OR EXISTS (
           SELECT FROM pg_db_role_setting s
           CROSS JOIN LATERAL unnest(s.setconfig) AS config(value)
           WHERE s.setdatabase IN (0, (SELECT oid FROM pg_database WHERE datname = current_database()))
             AND s.setrole = 'authenticator'::regrole
             AND config.value LIKE 'pgrst.db_schemas=%'
             AND (
                 s.setdatabase <> 0
                 OR config.value <> 'pgrst.db_schemas=pgrst_no_exposed_schemas'
             )
       ) THEN
        RAISE EXCEPTION 'Check inherited schema privileges or existing PostgREST configuration';
    END IF;
END $$;

REVOKE ALL ON SCHEMA pgrst_no_exposed_schemas FROM PUBLIC, anon, authenticated;
ALTER ROLE authenticator SET pgrst.db_schemas = 'pgrst_no_exposed_schemas';
NOTIFY pgrst;

COMMIT;

-- 第 2 段：迁移前，重新连接为 learning_os_migrator。
BEGIN;

DO $$
BEGIN
    IF current_user <> 'learning_os_migrator' THEN
        RAISE EXCEPTION 'Run section 2 as learning_os_migrator';
    END IF;
END $$;

ALTER DEFAULT PRIVILEGES FOR ROLE learning_os_migrator
    REVOKE ALL ON TABLES FROM learning_os_app, anon, authenticated, PUBLIC;
ALTER DEFAULT PRIVILEGES FOR ROLE learning_os_migrator IN SCHEMA public
    REVOKE ALL ON TABLES FROM learning_os_app, anon, authenticated, PUBLIC;
ALTER DEFAULT PRIVILEGES FOR ROLE learning_os_migrator IN SCHEMA public
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO learning_os_app;

COMMIT;

-- 第 3 段：Flyway 完成初始或增量迁移后，以 learning_os_migrator 执行。
BEGIN;

DO $$
DECLARE
    table_name text;
BEGIN
    IF current_user <> 'learning_os_migrator' THEN
        RAISE EXCEPTION 'Run section 3 as learning_os_migrator after Flyway';
    END IF;

    FOR table_name IN
        SELECT tablename
        FROM pg_catalog.pg_tables
        WHERE schemaname = 'public'
          AND tableowner = 'learning_os_migrator'
          AND tablename <> 'flyway_schema_history'
        ORDER BY tablename
    LOOP
        EXECUTE format(
            'REVOKE ALL ON TABLE public.%I FROM learning_os_app, anon, authenticated, PUBLIC',
            table_name
        );
        EXECUTE format(
            'GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE public.%I TO learning_os_app',
            table_name
        );
        EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', table_name);
        EXECUTE format('DROP POLICY IF EXISTS han201_java_dml ON public.%I', table_name);
        EXECUTE format(
            'CREATE POLICY han201_java_dml ON public.%I FOR ALL TO learning_os_app USING (true) WITH CHECK (true)',
            table_name
        );
    END LOOP;
END $$;

REVOKE ALL ON TABLE public.flyway_schema_history
    FROM learning_os_app, anon, authenticated, PUBLIC;

COMMIT;
