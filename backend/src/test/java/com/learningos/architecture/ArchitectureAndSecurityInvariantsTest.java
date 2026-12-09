package com.learningos.architecture;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.learningos.common.identity.FixedTestCurrentUserProvider;
import com.learningos.graph.service.GraphService;
import com.learningos.mcp.controller.McpController;
import com.learningos.workspace.api.WorkspaceAccessApi;
import org.apache.ibatis.type.UnknownTypeHandler;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Profiles;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class ArchitectureAndSecurityInvariantsTest {

    private static final String BASE_PKG = "com.learningos";
    private static final Set<String> DOMAIN_MODULES = Set.of(
            "activity", "graph", "identity", "integration", "knowledge", "planning", "task", "workflow", "workspace"
    );
    private static final Set<String> ALL_BUSINESS_MODULES = Set.of(
            "activity", "graph", "identity", "integration", "knowledge", "mcp", "planning", "task", "workflow", "workspace"
    );
    private static final Set<String> FORBIDDEN_CROSS_DOMAIN_SUBPACKAGES = Set.of(
            "mapper", "entity", "service", "controller"
    );
    private static final Set<String> FORBIDDEN_MCP_TARGET_SUBPACKAGES = Set.of(
            "mapper", "entity"
    );
    private static final Pattern DESCRIPTOR_CLASS_PATTERN = Pattern.compile("L(com/learningos/[A-Za-z0-9_/$]+);");
    private static final Pattern WRITE_SQL_PATTERN = Pattern.compile(
            "\\b(INSERT|UPDATE|DELETE|ALTER|DROP|TRUNCATE)\\b", Pattern.CASE_INSENSITIVE
    );

    @Test
    void commonPackageMustNotDependOnAnyBusinessModule() throws IOException {
        Map<String, Set<String>> deps = scanCompiledDependencies();
        List<String> violations = new ArrayList<>();

        for (Map.Entry<String, Set<String>> entry : deps.entrySet()) {
            String source = entry.getKey();
            if (!"common".equals(moduleOf(source))) {
                continue;
            }
            for (String target : entry.getValue()) {
                String targetModule = moduleOf(target);
                if (targetModule != null && ALL_BUSINESS_MODULES.contains(targetModule)) {
                    violations.add(source + " -> " + target);
                }
            }
        }

        assertThat(violations)
                .as("com.learningos.common.. must not depend on any business module")
                .isEmpty();
    }

    @Test
    void businessModulesMustRespectPackageBoundaries() throws IOException {
        Map<String, Set<String>> deps = scanCompiledDependencies();
        List<String> violations = new ArrayList<>();

        for (Map.Entry<String, Set<String>> entry : deps.entrySet()) {
            String source = entry.getKey();
            String sourceModule = moduleOf(source);
            if (sourceModule == null || !ALL_BUSINESS_MODULES.contains(sourceModule)) {
                continue;
            }

            for (String target : entry.getValue()) {
                String targetModule = moduleOf(target);
                if (targetModule == null || sourceModule.equals(targetModule) || "common".equals(targetModule)) {
                    continue;
                }
                if (!ALL_BUSINESS_MODULES.contains(targetModule)) {
                    continue;
                }
                String targetSubpkg = subpackageOf(target);
                if (DOMAIN_MODULES.contains(sourceModule)) {
                    if (targetSubpkg != null && FORBIDDEN_CROSS_DOMAIN_SUBPACKAGES.contains(targetSubpkg)) {
                        violations.add(source + " -> " + target);
                    }
                } else if ("mcp".equals(sourceModule)) {
                    if (targetSubpkg != null && FORBIDDEN_MCP_TARGET_SUBPACKAGES.contains(targetSubpkg)) {
                        violations.add(source + " -> " + target);
                    }
                }
            }
        }

        assertThat(violations)
                .as("Cross-module dependencies must respect modular monolith package boundaries")
                .isEmpty();
    }

    @Test
    void restControllersMustNotDependOnMappersOrWorkspaceAccessApi() throws Exception {
        List<Class<?>> classes = loadAllCompiledClasses();
        Map<String, Set<String>> deps = scanCompiledDependencies();
        List<String> violations = new ArrayList<>();

        for (Class<?> clazz : classes) {
            if (!clazz.isAnnotationPresent(RestController.class)) {
                continue;
            }
            for (Field field : clazz.getDeclaredFields()) {
                checkForbiddenControllerDependency(clazz, field.getType(), violations);
            }
            for (Constructor<?> ctor : clazz.getDeclaredConstructors()) {
                for (Class<?> paramType : ctor.getParameterTypes()) {
                    checkForbiddenControllerDependency(clazz, paramType, violations);
                }
            }
            for (String target : deps.getOrDefault(clazz.getName(), Set.of())) {
                if (target.endsWith("Mapper") || WorkspaceAccessApi.class.getName().equals(target)) {
                    violations.add(clazz.getName() + " bytecode references " + target);
                }
            }
        }

        assertThat(violations)
                .as("@RestController must not directly depend on *Mapper or WorkspaceAccessApi")
                .isEmpty();
    }

    @Test
    void restControllersMustUseApiV1PrefixExceptMcpController() throws Exception {
        List<Class<?>> classes = loadAllCompiledClasses();
        List<String> violations = new ArrayList<>();
        int controllerCount = 0;

        for (Class<?> clazz : classes) {
            if (!clazz.isAnnotationPresent(RestController.class)) {
                continue;
            }
            controllerCount++;
            RequestMapping mapping = clazz.getAnnotation(RequestMapping.class);
            if (mapping == null) {
                violations.add(clazz.getName() + " is missing class-level @RequestMapping");
                continue;
            }
            String[] paths = mapping.path().length > 0 ? mapping.path() : mapping.value();
            if (paths.length == 0) {
                violations.add(clazz.getName() + " has empty @RequestMapping path");
                continue;
            }
            if (clazz.equals(McpController.class)) {
                if (!Arrays.equals(paths, new String[]{"/mcp"})) {
                    violations.add("McpController must map to /mcp, found " + Arrays.toString(paths));
                }
                continue;
            }
            for (String path : paths) {
                if (!path.startsWith("/api/v1")) {
                    violations.add(clazz.getName() + " maps to non-/api/v1 path: " + path);
                }
            }
        }

        assertThat(controllerCount).isGreaterThan(0);
        assertThat(violations).isEmpty();
    }

    @Test
    void graphModuleMustBeStrictlyReadOnly() throws Exception {
        List<Class<?>> classes = loadAllCompiledClasses();
        List<String> violations = new ArrayList<>();

        for (Class<?> clazz : classes) {
            if (!"graph".equals(moduleOf(clazz.getName()))) {
                continue;
            }
            for (Method method : clazz.getDeclaredMethods()) {
                if (method.isAnnotationPresent(PostMapping.class)
                        || method.isAnnotationPresent(PutMapping.class)
                        || method.isAnnotationPresent(PatchMapping.class)
                        || method.isAnnotationPresent(DeleteMapping.class)) {
                    violations.add(clazz.getName() + "#" + method.getName() + " has write HTTP mapping");
                }
            }
        }

        Path graphMapperPath = resolveBackendRoot()
                .resolve("src/main/java/com/learningos/graph/mapper/GraphQueryMapper.java");
        assertThat(graphMapperPath).exists();
        String mapperSource = stripJavaComments(Files.readString(graphMapperPath));
        Matcher writeSql = WRITE_SQL_PATTERN.matcher(mapperSource);
        if (writeSql.find()) {
            violations.add("GraphQueryMapper contains forbidden write SQL keyword: " + writeSql.group(1));
        }

        assertThat(violations).isEmpty();
    }

    @Test
    void myBatisMappersMustNotUseStringInterpolation() throws IOException {
        Path mainJava = resolveBackendRoot().resolve("src/main/java/com/learningos");
        List<String> violations = new ArrayList<>();
        int mapperCount = 0;

        try (Stream<Path> stream = Files.walk(mainJava)) {
            List<Path> mapperFiles = stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith("Mapper.java"))
                    .toList();
            for (Path mapperFile : mapperFiles) {
                mapperCount++;
                String source = stripJavaComments(Files.readString(mapperFile));
                if (source.contains("${")) {
                    violations.add(mainJava.relativize(mapperFile) + " contains forbidden '${' interpolation");
                }
            }
        }

        assertThat(mapperCount).isGreaterThan(0);
        assertThat(violations).isEmpty();
    }

    @Test
    void myBatisPlusEntitiesMustFollowIdFillAndTypeHandlerConventions() throws Exception {
        List<Class<?>> classes = loadAllCompiledClasses();
        List<String> violations = new ArrayList<>();
        int entityCount = 0;

        for (Class<?> clazz : classes) {
            TableName tableName = clazz.getAnnotation(TableName.class);
            if (tableName == null) {
                continue;
            }
            entityCount++;
            boolean hasCustomTypeHandler = false;

            for (Field field : clazz.getDeclaredFields()) {
                if ("id".equals(field.getName()) && UUID.class.equals(field.getType())) {
                    TableId tableId = field.getAnnotation(TableId.class);
                    if (tableId == null || tableId.type() != IdType.INPUT) {
                        violations.add(clazz.getSimpleName() + ".id must be annotated with @TableId(type = IdType.INPUT)");
                    }
                }
                TableField tableField = field.getAnnotation(TableField.class);
                if ("createdAt".equals(field.getName())) {
                    if (tableField == null || tableField.fill() != FieldFill.INSERT) {
                        violations.add(clazz.getSimpleName() + ".createdAt must have @TableField(fill = FieldFill.INSERT)");
                    }
                }
                if ("updatedAt".equals(field.getName())) {
                    if (tableField == null || tableField.fill() != FieldFill.INSERT_UPDATE) {
                        violations.add(clazz.getSimpleName() + ".updatedAt must have @TableField(fill = FieldFill.INSERT_UPDATE)");
                    }
                }
                if (tableField != null && tableField.typeHandler() != UnknownTypeHandler.class) {
                    hasCustomTypeHandler = true;
                }
            }

            if (hasCustomTypeHandler && !tableName.autoResultMap()) {
                violations.add(clazz.getSimpleName() + " uses a custom typeHandler without @TableName(autoResultMap = true)");
            }
        }

        assertThat(entityCount).isGreaterThan(0);
        assertThat(violations).isEmpty();
    }

    @Test
    void fixedTestIdentityProviderMustNeverActivateInProd() {
        Profile profile = FixedTestCurrentUserProvider.class.getAnnotation(Profile.class);
        assertThat(profile).isNotNull();
        assertThat(profile.value()).isNotEmpty();

        Profiles parsed = Profiles.of(profile.value());
        assertThat(parsed.matches(Set.of("dev")::contains)).isTrue();
        assertThat(parsed.matches(Set.of("test")::contains)).isTrue();
        assertThat(parsed.matches(Set.of("prod")::contains)).isFalse();
        assertThat(parsed.matches(Set.of("dev", "prod")::contains)).isFalse();
        assertThat(parsed.matches(Set.of("test", "prod")::contains)).isFalse();
        assertThat(parsed.matches(Set.of("default")::contains)).isFalse();
    }

    @Test
    void graphFiveColorPriorityRulesHold() {
        // 1. Blue (inProgress > 0) takes top priority over review, done, backlog
        assertThat(GraphService.computeDefaultColorKey(5, 3, 1, 1)).isEqualTo("blue");
        assertThat(GraphService.computeDefaultColorKey(1, 0, 1, 0)).isEqualTo("blue");

        // 2. Yellow (review > 0, no inProgress) beats green/purple/gray
        assertThat(GraphService.computeDefaultColorKey(4, 2, 0, 1)).isEqualTo("yellow");
        assertThat(GraphService.computeDefaultColorKey(1, 0, 0, 1)).isEqualTo("yellow");

        // 3. Green (effective > 0 && done == effective) — never green when backlog/todo leaves effective > done
        assertThat(GraphService.computeDefaultColorKey(3, 3, 0, 0)).isEqualTo("green");
        assertThat(GraphService.computeDefaultColorKey(4, 3, 0, 0)).isNotEqualTo("green");

        // 4. Purple (done > 0 && done < effective, no inProgress/review)
        assertThat(GraphService.computeDefaultColorKey(4, 3, 0, 0)).isEqualTo("purple");
        assertThat(GraphService.computeDefaultColorKey(2, 1, 0, 0)).isEqualTo("purple");

        // 5. Gray (empty or no done/inProgress/review)
        assertThat(GraphService.computeDefaultColorKey(0, 0, 0, 0)).isEqualTo("gray");
        assertThat(GraphService.computeDefaultColorKey(3, 0, 0, 0)).isEqualTo("gray");
    }

    private static void checkForbiddenControllerDependency(Class<?> controller, Class<?> depType, List<String> violations) {
        if (depType.getName().endsWith("Mapper")) {
            violations.add(controller.getName() + " depends on mapper " + depType.getName());
        }
        if (WorkspaceAccessApi.class.equals(depType)) {
            violations.add(controller.getName() + " directly depends on WorkspaceAccessApi");
        }
    }

    private static Path resolveBackendRoot() {
        Path cwd = Path.of("").toAbsolutePath();
        if (Files.isDirectory(cwd.resolve("src/main/java"))) {
            return cwd;
        }
        Path nested = cwd.resolve("backend");
        if (Files.isDirectory(nested.resolve("src/main/java"))) {
            return nested;
        }
        throw new IllegalStateException("Cannot locate backend directory from " + cwd);
    }

    private static List<Class<?>> loadAllCompiledClasses() throws Exception {
        Path classesRoot = resolveBackendRoot().resolve("target/classes");
        Path baseDir = classesRoot.resolve("com/learningos");
        assertThat(baseDir).exists();

        List<Class<?>> result = new ArrayList<>();
        ClassLoader cl = Thread.currentThread().getContextClassLoader();
        try (Stream<Path> stream = Files.walk(baseDir)) {
            List<Path> classFiles = stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".class"))
                    .toList();
            for (Path classFile : classFiles) {
                String rel = classesRoot.relativize(classFile).toString();
                String className = rel.substring(0, rel.length() - ".class".length())
                        .replace('/', '.')
                        .replace('\\', '.');
                if (className.endsWith(".package-info")) {
                    continue;
                }
                result.add(Class.forName(className, false, cl));
            }
        }
        return result;
    }

    private static Map<String, Set<String>> scanCompiledDependencies() throws IOException {
        Path classesRoot = resolveBackendRoot().resolve("target/classes");
        Path baseDir = classesRoot.resolve("com/learningos");
        assertThat(baseDir).exists();

        Map<String, Set<String>> deps = new LinkedHashMap<>();
        try (Stream<Path> stream = Files.walk(baseDir)) {
            List<Path> classFiles = stream
                    .filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".class"))
                    .toList();
            for (Path classFile : classFiles) {
                String rel = classesRoot.relativize(classFile).toString();
                String className = rel.substring(0, rel.length() - ".class".length())
                        .replace('/', '.')
                        .replace('\\', '.');
                Set<String> referenced = readClassConstantPoolReferences(classFile);
                referenced.remove(className);
                deps.put(className, referenced);
            }
        }
        return deps;
    }

    private static Set<String> readClassConstantPoolReferences(Path classFile) throws IOException {
        Set<String> refs = new LinkedHashSet<>();
        try (DataInputStream in = new DataInputStream(Files.newInputStream(classFile))) {
            int magic = in.readInt();
            if (magic != 0xCAFEBABE) {
                return refs;
            }
            in.readUnsignedShort(); // minor
            in.readUnsignedShort(); // major
            int cpCount = in.readUnsignedShort();
            String[] utf8 = new String[cpCount];
            List<Integer> classNameIndices = new ArrayList<>();

            for (int i = 1; i < cpCount; i++) {
                int tag = in.readUnsignedByte();
                switch (tag) {
                    case 1 -> utf8[i] = in.readUTF();
                    case 3, 4 -> in.skipBytes(4);
                    case 5, 6 -> {
                        in.skipBytes(8);
                        i++;
                    }
                    case 7 -> classNameIndices.add(in.readUnsignedShort());
                    case 8, 16, 19, 20 -> in.skipBytes(2);
                    case 9, 10, 11, 12, 17, 18 -> in.skipBytes(4);
                    case 15 -> in.skipBytes(3);
                    default -> throw new IOException("Unsupported constant pool tag " + tag + " in " + classFile);
                }
            }

            for (int idx : classNameIndices) {
                String internalName = utf8[idx];
                if (internalName != null && internalName.startsWith("com/learningos/")) {
                    refs.add(internalName.replace('/', '.'));
                }
            }
            for (String s : utf8) {
                if (s == null || !s.contains("com/learningos/")) {
                    continue;
                }
                Matcher m = DESCRIPTOR_CLASS_PATTERN.matcher(s);
                while (m.find()) {
                    refs.add(m.group(1).replace('/', '.'));
                }
            }
        }
        return refs;
    }

    private static String moduleOf(String className) {
        if (!className.startsWith(BASE_PKG + ".")) {
            return null;
        }
        String rest = className.substring(BASE_PKG.length() + 1);
        int dot = rest.indexOf('.');
        return dot < 0 ? null : rest.substring(0, dot);
    }

    private static String subpackageOf(String className) {
        if (!className.startsWith(BASE_PKG + ".")) {
            return null;
        }
        String rest = className.substring(BASE_PKG.length() + 1);
        int firstDot = rest.indexOf('.');
        if (firstDot < 0) {
            return null;
        }
        String afterModule = rest.substring(firstDot + 1);
        int secondDot = afterModule.indexOf('.');
        return secondDot < 0 ? null : afterModule.substring(0, secondDot);
    }

    private static String stripJavaComments(String source) {
        return source
                .replaceAll("(?s)/\\*.*?\\*/", " ")
                .replaceAll("(?m)//.*$", " ");
    }
}
