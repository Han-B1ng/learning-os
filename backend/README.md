# Learning OS Backend

Spring Boot modular monolith backend (Java 21, Maven, MyBatis-Plus, Flyway, PostgreSQL).

## Prerequisites

- JDK 21+
- Maven 3.9+
- Docker (required for Testcontainers PostgreSQL integration tests)

## Build & Test

Run all unit and Testcontainers PostgreSQL integration tests:

```bash
cd backend
mvn clean verify
```

If you use Colima on macOS instead of Docker Desktop, pass the Colima socket:

```bash
cd backend
DOCKER_HOST=unix://$HOME/.colima/default/docker.sock \
TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock \
mvn clean verify
```

Run tests only:

```bash
cd backend
mvn test
```

## Local Run

Configure database connection via environment variables (see root `.env.example`):

```bash
cd backend
SPRING_PROFILES_ACTIVE=dev \
DB_URL=jdbc:postgresql://localhost:5432/learning_os \
DB_USERNAME=learning_os \
DB_PASSWORD=your-password \
mvn spring-boot:run
```

Verify health endpoint:

```bash
curl http://localhost:8080/api/v1/health
```

## Database Connections (Local vs Supabase)

- **Flyway migrations** (`FLYWAY_DB_URL`, `FLYWAY_DB_USERNAME`, `FLYWAY_DB_PASSWORD`): use a **direct connection** or **Supabase Session Pooler (port 5432)** because Flyway acquires PostgreSQL advisory locks (`pg_advisory_lock`) and executes transactional DDL that are incompatible with transaction-mode pooling.
- **Application runtime** (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`): can use either the **Supabase Transaction Pooler (port 6543)** with `?sslmode=require&prepareThreshold=0` (to disable JDBC server-side prepared statements under PgBouncer transaction pooling) or the Session Pooler (port 5432). Note: `pg_advisory_xact_lock` (DEC-030) is transaction-scoped and works in both session and transaction pooling, whereas session-level advisory locks require session mode.
- **Fixed test identity**: `FixedTestCurrentUserProvider` is restricted to `@Profile({"dev", "test"})` and is never registered under `prod`.

## MyBatis-Plus Entity Conventions (UUID v7 & Timestamps)

- **Primary key (`java.util.UUID`)**: MyBatis-Plus `IdType.ASSIGN_UUID` returns `String` and does not populate `java.util.UUID` fields. Entities therefore declare `@TableId(type = IdType.INPUT)` on `UUID id` and rely on `LearningOsMetaObjectHandler` to auto-fill `id` via `UuidV7IdentifierGenerator.generateUuid()` on insert when `id` is `null` (Services may also call `generateUuid()` explicitly when the ID is needed before persistence).
- **Timestamps (`created_at` / `updated_at`)**: Annotate `createdAt` with `@TableField(fill = FieldFill.INSERT)` and `updatedAt` with `@TableField(fill = FieldFill.INSERT_UPDATE)` (using `Instant` or `OffsetDateTime`). `LearningOsMetaObjectHandler` fills both on insert and always refreshes `updatedAt` on update.
- **UUID / JSONB columns**: `UuidTypeHandler` is registered globally for `java.util.UUID`; JSONB columns use `JsonbTypeHandler` (with `@TableName(autoResultMap = true)` when using `BaseMapper`).
