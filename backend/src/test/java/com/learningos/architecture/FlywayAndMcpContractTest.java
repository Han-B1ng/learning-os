package com.learningos.architecture;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.learningos.mcp.protocol.McpToolRegistry;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class FlywayAndMcpContractTest {

    private static final Map<String, String> LOCKED_MIGRATION_SHA256 = new LinkedHashMap<>() {{
        put("V001__init_core_schema.sql",
                "4e80f856fff0ba7b371d412c70c16558e8ce7fcae265a198a9cb5b00ab8e6c5d");
        put("V002__add_workflow_status_default_unique_index.sql",
                "624485bbb497a15e3dcab599338932f7a2f425e60c4e9818a6cec0a0eb0dc2f6");
        put("V003__add_links_and_activity_logs.sql",
                "f0cf5fd49b4246c6e34f39afe70c136ae142b99fe08dd64812a2c9b37eeeda19");
        put("V004__add_ai_connections.sql",
                "a911d3378391a4c9be3eaa2907241ef0456af296728f5722b63867ee1764c3bc");
        put("V005__add_v1_linear_obsidian_enhancements.sql",
                "c146dfafac527cd933f7bc3f3f847a15b048e7d3d6fe229d03df7ca846fcc2a1");
        put("V006__add_cycles_milestones_and_reviews.sql",
                "268fd3f6e8e333d9adbba454e0a573519fe6eec2a06b3f6e2b1aa3ceb83ef44c");
        put("V007__add_scoped_workflows_and_integrations.sql",
                "3dd448af008d68bdcb33bb69c10f547ce9cc154fead9b42cd806706f75c517b7");
        put("V008__add_multi_user_jwt_auth_and_security.sql",
                "df92619fea192410451cafd7fbb1f7702f1c99502f3c0c6e1915025d0e48398a");
        put("V009__add_teams_groups_and_workspace_collaboration.sql",
                "867cc07ac8c22b98421c0b907023a5d1229386bec334baf00dc660b35838a394");
    }};

    private static final Pattern MIGRATION_NAME_PATTERN = Pattern.compile("^V(\\d{3})__[a-z0-9_]+\\.sql$");
    private static final Pattern PLATFORM_SCHEMA_PATTERN = Pattern.compile(
            "\\b(auth|storage|realtime)\\.", Pattern.CASE_INSENSITIVE
    );
    private static final Pattern CONSTRAINT_PATTERN = Pattern.compile(
            "\\bCONSTRAINT\\s+([a-zA-Z_][a-zA-Z0-9_]*)", Pattern.CASE_INSENSITIVE
    );
    private static final Pattern CREATE_INDEX_PATTERN = Pattern.compile(
            "\\bCREATE\\s+(?:UNIQUE\\s+)?INDEX\\s+(?:CONCURRENTLY\\s+)?(?:IF\\s+NOT\\s+EXISTS\\s+)?([a-zA-Z_][a-zA-Z0-9_]*)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> ALLOWED_MCP_PERMISSIONS = Set.of("read", "capture", "write", "organize");
    private static final List<String> FORBIDDEN_MCP_NAME_FRAGMENTS = List.of(
            "permanent", "purge", "ai_connection", "revoke", "grant", "delete"
    );
    private static final int MAX_MCP_TOOL_SCHEMA_BYTES = 24576;

    @Test
    void publishedFlywayMigrationsMustRemainImmutable() throws Exception {
        Path migrationDir = resolveMigrationDir();

        for (Map.Entry<String, String> entry : LOCKED_MIGRATION_SHA256.entrySet()) {
            Path sqlFile = migrationDir.resolve(entry.getKey());
            assertThat(sqlFile)
                    .as("Locked migration file must exist: %s", entry.getKey())
                    .exists();
            String actualHash = sha256Hex(Files.readAllBytes(sqlFile));
            assertThat(actualHash)
                    .as("Historical Flyway migration %s must never be modified", entry.getKey())
                    .isEqualTo(entry.getValue());
        }
    }

    @Test
    void allFlywayMigrationsMustFollowNamingSchemaAndConstraintConventions() throws IOException {
        Path migrationDir = resolveMigrationDir();
        List<Path> sqlFiles;
        try (Stream<Path> stream = Files.list(migrationDir)) {
            sqlFiles = stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".sql"))
                    .sorted()
                    .toList();
        }

        assertThat(sqlFiles).hasSizeGreaterThanOrEqualTo(LOCKED_MIGRATION_SHA256.size());

        List<Integer> versions = new ArrayList<>();
        List<String> violations = new ArrayList<>();

        for (Path sqlFile : sqlFiles) {
            String filename = sqlFile.getFileName().toString();
            Matcher nameMatcher = MIGRATION_NAME_PATTERN.matcher(filename);
            if (!nameMatcher.matches()) {
                violations.add(filename + " does not match ^V\\d{3}__[a-z0-9_]+\\.sql$");
                continue;
            }
            versions.add(Integer.parseInt(nameMatcher.group(1)));

            String sql = stripSqlComments(Files.readString(sqlFile, StandardCharsets.UTF_8));
            Matcher platformMatcher = PLATFORM_SCHEMA_PATTERN.matcher(sql);
            if (platformMatcher.find()) {
                violations.add(filename + " references forbidden platform schema: " + platformMatcher.group(1));
            }

            Matcher constraintMatcher = CONSTRAINT_PATTERN.matcher(sql);
            while (constraintMatcher.find()) {
                String constraintName = constraintMatcher.group(1);
                if (!constraintName.startsWith("uq_")
                        && !constraintName.startsWith("fk_")
                        && !constraintName.startsWith("ck_")) {
                    violations.add(filename + " has non-standard constraint name: " + constraintName);
                }
            }

            Matcher indexMatcher = CREATE_INDEX_PATTERN.matcher(sql);
            while (indexMatcher.find()) {
                String indexName = indexMatcher.group(1);
                if (!indexName.startsWith("idx_") && !indexName.startsWith("uq_")) {
                    violations.add(filename + " has non-standard index name: " + indexName);
                }
            }
        }

        for (int i = 0; i < versions.size(); i++) {
            int expected = i + 1;
            if (versions.get(i) != expected) {
                violations.add("Migration version sequence broken at index " + i
                        + ": expected " + expected + ", found " + versions.get(i));
            }
        }

        assertThat(violations).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void mcpToolRegistryMustSatisfyPermissionSafetyAndOpenAiSchemaContracts() throws Exception {
        List<McpToolRegistry.ToolDefinition> tools = McpToolRegistry.allTools();
        assertThat(tools).isNotEmpty();

        List<Map<String, Object>> wireTools = new ArrayList<>();
        List<String> violations = new ArrayList<>();

        for (McpToolRegistry.ToolDefinition tool : tools) {
            String name = tool.name();
            String lowerName = name.toLowerCase(Locale.ROOT);

            if (tool.anyRequiredPermissions() == null || tool.anyRequiredPermissions().isEmpty()) {
                violations.add(name + " must declare non-empty anyRequiredPermissions");
            } else if (!ALLOWED_MCP_PERMISSIONS.containsAll(tool.anyRequiredPermissions())) {
                violations.add(name + " has invalid permissions: " + tool.anyRequiredPermissions());
            }

            for (String forbidden : FORBIDDEN_MCP_NAME_FRAGMENTS) {
                if (lowerName.contains(forbidden)) {
                    violations.add(name + " exposes forbidden operation keyword: " + forbidden);
                }
            }

            Map<String, Object> schema = tool.inputSchema();
            if (schema == null || !"object".equals(schema.get("type"))) {
                violations.add(name + " inputSchema must have type='object'");
                continue;
            }
            Object rawProps = schema.get("properties");
            if (!(rawProps instanceof Map<?, ?> props)) {
                violations.add(name + " inputSchema.properties must be a non-null object");
                continue;
            }
            Object rawRequired = schema.get("required");
            List<String> required = rawRequired instanceof List<?> list
                    ? list.stream().map(String::valueOf).toList()
                    : List.of();

            if (!"list_workspaces".equals(name) && !required.contains("workspaceId")) {
                violations.add(name + " must require workspaceId");
            }
            for (String reqField : required) {
                if (!props.containsKey(reqField)) {
                    violations.add(name + " lists required field '" + reqField + "' missing from properties");
                }
            }

            wireTools.add(tool.toMcpWireFormat());
        }

        byte[] serialized = new ObjectMapper().writeValueAsBytes(wireTools);
        assertThat(serialized.length)
                .as("Serialized MCP tools payload must stay compact (< %d bytes)", MAX_MCP_TOOL_SCHEMA_BYTES)
                .isLessThan(MAX_MCP_TOOL_SCHEMA_BYTES);

        assertThat(violations).isEmpty();
    }

    private static Path resolveMigrationDir() {
        Path cwd = Path.of("").toAbsolutePath();
        Path direct = cwd.resolve("src/main/resources/db/migration");
        if (Files.isDirectory(direct)) {
            return direct;
        }
        Path nested = cwd.resolve("backend/src/main/resources/db/migration");
        if (Files.isDirectory(nested)) {
            return nested;
        }
        throw new IllegalStateException("Cannot locate Flyway migration directory from " + cwd);
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(digest.digest(bytes));
    }

    private static String stripSqlComments(String sql) {
        return sql
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)--.*$", " ");
    }
}
