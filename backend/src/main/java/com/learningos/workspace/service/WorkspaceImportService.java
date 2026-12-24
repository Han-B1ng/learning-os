package com.learningos.workspace.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import com.learningos.common.identity.CurrentUser;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.knowledge.api.KnowledgeImportApi;
import com.learningos.knowledge.api.KnowledgeImportApi.ExistingLink;
import com.learningos.knowledge.api.KnowledgeImportApi.ExistingNode;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.vo.KnowledgeNodeResponse;
import com.learningos.task.api.TaskImportApi;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.vo.TaskResponse;
import com.learningos.workflow.api.WorkflowStatusApi;
import com.learningos.workflow.api.WorkflowStatusView;
import com.learningos.workspace.vo.WorkspaceImportItem;
import com.learningos.workspace.vo.WorkspaceImportResponse;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class WorkspaceImportService {

    static final long MAX_IMPORT_BYTES = 25L * 1024 * 1024; // 25 MB
    static final int MAX_MARKDOWN_FILES = 500;
    private static final int MAX_NODE_NAME_LENGTH = 200;
    private static final int MAX_TASK_TITLE_LENGTH = 300;
    private static final Set<String> VALID_PRIORITIES = Set.of("urgent", "high", "medium", "low", "none");
    private static final Set<String> OS_JUNK_NAMES = Set.of(".ds_store", "thumbs.db", "desktop.ini");
    private static final Pattern WINDOWS_DRIVE_PATTERN = Pattern.compile("^[A-Za-z]:.*");
    private static final Pattern WIKILINK_PATTERN = Pattern.compile("(?<!!)\\[\\[([^\\]|#^]+)(?:#[^\\]|]*)?(?:\\|[^\\]]*)?\\]\\]");

    private final CurrentUserProvider currentUserProvider;
    private final WorkspaceService workspaceService;
    private final KnowledgeImportApi knowledgeImportApi;
    private final TaskImportApi taskImportApi;
    private final WorkflowStatusApi workflowStatusApi;
    private final ApplicationEventPublisher eventPublisher;

    public WorkspaceImportService(
            CurrentUserProvider currentUserProvider,
            WorkspaceService workspaceService,
            KnowledgeImportApi knowledgeImportApi,
            TaskImportApi taskImportApi,
            WorkflowStatusApi workflowStatusApi,
            ApplicationEventPublisher eventPublisher
    ) {
        this.currentUserProvider = currentUserProvider;
        this.workspaceService = workspaceService;
        this.knowledgeImportApi = knowledgeImportApi;
        this.taskImportApi = taskImportApi;
        this.workflowStatusApi = workflowStatusApi;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public WorkspaceImportResponse previewMarkdown(
            UUID workspaceId,
            MultipartFile file,
            List<MultipartFile> files
    ) throws IOException {
        return runImport(workspaceId, file, files, true);
    }

    @Transactional
    public WorkspaceImportResponse executeMarkdownImport(
            UUID workspaceId,
            MultipartFile file,
            List<MultipartFile> files
    ) throws IOException {
        WorkspaceImportResponse response = runImport(workspaceId, file, files, false);
        eventPublisher.publishEvent(
                WorkspaceChangedEvent.fromCurrentActor(workspaceId, "workspace", workspaceId, "imported")
        );
        return response;
    }

    private WorkspaceImportResponse runImport(
            UUID workspaceId,
            MultipartFile file,
            List<MultipartFile> files,
            boolean preview
    ) throws IOException {
        CurrentUser user = currentUserProvider.requireCurrentUser();
        workspaceService.requireWorkspaceWrite(workspaceId, user.id());

        CollectedInput collected = collectInput(file, files);
        List<MarkdownFileEntry> markdownFiles = stripCommonRootWrapper(collected.markdownFiles());
        markdownFiles.sort(Comparator.comparing(MarkdownFileEntry::normalizedPath));

        List<ExistingNode> existingNodes = knowledgeImportApi.listActiveNodes(workspaceId);
        Set<ExistingLink> knownNodeLinks = new HashSet<>(knowledgeImportApi.listExistingLinks(workspaceId));
        List<WorkflowStatusView> workspaceStatuses = workflowStatusApi.listByWorkspaceId(workspaceId);

        Map<NodeKey, UUID> existingByParentAndName = new HashMap<>();
        Map<NodeKey, UUID> resolvedByParentAndName = new HashMap<>();
        Map<UUID, ExistingNode> existingById = new HashMap<>();
        Map<String, UUID> nodeNameToId = new LinkedHashMap<>();
        Map<String, UUID> nodePathToId = new LinkedHashMap<>();

        for (ExistingNode node : existingNodes) {
            existingById.put(node.id(), node);
            if (!node.archived()) {
                NodeKey key = new NodeKey(node.parentId(), normalizeLookupKey(node.name()));
                existingByParentAndName.putIfAbsent(key, node.id());
                resolvedByParentAndName.putIfAbsent(key, node.id());
                nodeNameToId.putIfAbsent(normalizeLookupKey(node.name()), node.id());
            }
        }
        for (ExistingNode node : existingNodes) {
            if (!node.archived()) {
                String fullPath = buildExistingNodePath(node, existingById);
                if (!fullPath.isEmpty()) {
                    nodePathToId.putIfAbsent(fullPath, node.id());
                }
            }
        }

        Set<UUID> reusedNodeIds = new HashSet<>();
        List<WorkspaceImportItem> items = new ArrayList<>();
        List<PendingLinkSource> linkSources = new ArrayList<>();

        int nodesToCreate = 0;
        int nodesCreated = 0;
        int tasksToCreate = 0;
        int tasksCreated = 0;

        for (MarkdownFileEntry entry : markdownFiles) {
            List<String> segments = entry.segments();
            List<String> folderSegments = segments.subList(0, segments.size() - 1);
            String filename = segments.get(segments.size() - 1);

            UUID currentParentId = null;
            StringBuilder folderPathBuilder = new StringBuilder();

            for (String rawFolder : folderSegments) {
                String folderName = truncate(rawFolder.trim(), MAX_NODE_NAME_LENGTH);
                if (folderName.isEmpty()) {
                    folderName = "Untitled";
                }
                String parentPath = folderPathBuilder.toString();
                if (!folderPathBuilder.isEmpty()) {
                    folderPathBuilder.append('/');
                }
                folderPathBuilder.append(folderName);
                String currentPath = folderPathBuilder.toString();

                NodeKey key = new NodeKey(currentParentId, normalizeLookupKey(folderName));
                UUID nodeId = resolvedByParentAndName.get(key);
                if (nodeId != null) {
                    if (existingByParentAndName.containsKey(key) && reusedNodeIds.add(nodeId)) {
                        items.add(new WorkspaceImportItem(currentPath, "node", folderName, parentPath, true));
                    }
                } else {
                    if (preview) {
                        nodeId = UUID.randomUUID();
                        nodesToCreate++;
                    } else {
                        KnowledgeNodeResponse created = knowledgeImportApi.createNode(
                                workspaceId,
                                new CreateKnowledgeNodeRequest(currentParentId, folderName, null, null, null)
                        );
                        nodeId = created.id();
                        nodesCreated++;
                        nodesToCreate++;
                    }
                    resolvedByParentAndName.put(key, nodeId);
                    nodeNameToId.putIfAbsent(normalizeLookupKey(folderName), nodeId);
                    nodePathToId.putIfAbsent(normalizeLookupKey(currentPath), nodeId);
                    items.add(new WorkspaceImportItem(currentPath, "node", folderName, parentPath, false));
                }
                currentParentId = nodeId;
            }

            String folderPath = folderPathBuilder.toString();
            String folderName = folderSegments.isEmpty() ? null : folderSegments.get(folderSegments.size() - 1);
            String stem = stripMarkdownExtension(filename).trim();
            ParsedMarkdown parsed = parseMarkdown(entry.content());
            List<String> wikilinks = extractWikilinks(parsed.body());

            boolean isFolderDescription = currentParentId != null && isNodeDescriptionFilename(stem, folderName);
            if (isFolderDescription) {
                if (!preview && parsed.body() != null && !parsed.body().isBlank()) {
                    knowledgeImportApi.appendDescription(workspaceId, currentParentId, parsed.body());
                }
                items.add(new WorkspaceImportItem(
                        entry.normalizedPath(),
                        "node_description",
                        folderName != null ? folderName : stem,
                        folderPath,
                        reusedNodeIds.contains(currentParentId)
                ));
                if (!wikilinks.isEmpty()) {
                    linkSources.add(new PendingLinkSource(true, currentParentId, null, wikilinks));
                }
            } else {
                String rawTitle = (parsed.title() != null && !parsed.title().isBlank()) ? parsed.title() : stem;
                String title = truncate(rawTitle.trim(), MAX_TASK_TITLE_LENGTH);
                if (title.isEmpty()) {
                    title = "Untitled";
                }
                String body = (parsed.body() != null && !parsed.body().isBlank()) ? parsed.body() : null;
                UUID statusId = resolveStatusId(parsed.status(), workspaceStatuses);

                UUID taskId;
                if (preview) {
                    taskId = UUID.randomUUID();
                    tasksToCreate++;
                } else {
                    TaskResponse createdTask = taskImportApi.createTask(
                            workspaceId,
                            new CreateTaskRequest(
                                    currentParentId,
                                    null,
                                    title,
                                    body,
                                    statusId,
                                    parsed.priority(),
                                    null,
                                    parsed.dueDate(),
                                    null,
                                    null
                            )
                    );
                    taskId = createdTask.id();
                    tasksCreated++;
                    tasksToCreate++;
                }
                items.add(new WorkspaceImportItem(
                        entry.normalizedPath(),
                        currentParentId != null ? "task" : "inbox_task",
                        title,
                        folderPath,
                        false
                ));
                if (!wikilinks.isEmpty()) {
                    linkSources.add(new PendingLinkSource(false, taskId, currentParentId, wikilinks));
                }
            }
        }

        int linksToCreate = 0;
        int linksCreated = 0;
        Set<TaskNodeLinkKey> plannedTaskLinks = new HashSet<>();

        for (PendingLinkSource source : linkSources) {
            for (String rawTarget : source.targets()) {
                UUID targetNodeId = resolveWikilinkTarget(rawTarget, nodePathToId, nodeNameToId);
                if (targetNodeId == null) {
                    continue;
                }
                if (source.isNodeSource()) {
                    if (targetNodeId.equals(source.sourceId())) {
                        continue;
                    }
                    ExistingLink linkKey = new ExistingLink(source.sourceId(), targetNodeId);
                    if (!knownNodeLinks.add(linkKey)) {
                        continue;
                    }
                    if (preview) {
                        linksToCreate++;
                    } else if (knowledgeImportApi.createLinkIfAbsent(workspaceId, source.sourceId(), targetNodeId)) {
                        linksCreated++;
                        linksToCreate++;
                    }
                } else {
                    if (targetNodeId.equals(source.taskPrimaryNodeId())) {
                        continue;
                    }
                    TaskNodeLinkKey taskLinkKey = new TaskNodeLinkKey(source.sourceId(), targetNodeId);
                    if (!plannedTaskLinks.add(taskLinkKey)) {
                        continue;
                    }
                    if (preview) {
                        linksToCreate++;
                    } else if (taskImportApi.addLinkedNodeIfAbsent(workspaceId, source.sourceId(), targetNodeId)) {
                        linksCreated++;
                        linksToCreate++;
                    }
                }
            }
        }

        return new WorkspaceImportResponse(
                preview,
                nodesToCreate,
                nodesCreated,
                reusedNodeIds.size(),
                tasksToCreate,
                tasksCreated,
                linksToCreate,
                linksCreated,
                List.copyOf(collected.skippedFiles()),
                List.copyOf(items)
        );
    }

    private CollectedInput collectInput(MultipartFile file, List<MultipartFile> files) throws IOException {
        boolean hasFile = file != null && (!file.isEmpty()
                || (file.getOriginalFilename() != null && file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".md")));
        List<MultipartFile> validFiles = files == null
                ? List.of()
                : files.stream().filter(f -> f != null && f.getOriginalFilename() != null).toList();

        if (!hasFile && validFiles.isEmpty()) {
            throw new IllegalArgumentException("Please provide a .zip archive or Markdown files to import");
        }

        List<MarkdownFileEntry> markdownFiles = new ArrayList<>();
        List<String> skippedFiles = new ArrayList<>();
        long[] totalBytes = {0L};

        if (hasFile) {
            checkByteBudget(totalBytes, file.getSize());
            byte[] bytes = file.getBytes();
            String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.zip";
            if (isZipUpload(originalName, bytes)) {
                readZipEntries(bytes, markdownFiles, skippedFiles, totalBytes);
            } else {
                addSingleFileEntry(originalName, bytes, markdownFiles, skippedFiles);
            }
        }

        for (MultipartFile item : validFiles) {
            checkByteBudget(totalBytes, item.getSize());
            String originalName = item.getOriginalFilename();
            if (originalName == null || originalName.isBlank()) {
                continue;
            }
            addSingleFileEntry(originalName, item.getBytes(), markdownFiles, skippedFiles);
        }

        return new CollectedInput(markdownFiles, skippedFiles);
    }

    private void readZipEntries(
            byte[] zipBytes,
            List<MarkdownFileEntry> markdownFiles,
            List<String> skippedFiles,
            long[] totalBytes
    ) throws IOException {
        try {
            readZipWithCharset(zipBytes, StandardCharsets.UTF_8, markdownFiles, skippedFiles, totalBytes);
        } catch (IllegalArgumentException ex) {
            if (isSecurityOrLimitException(ex)) {
                throw ex;
            }
            markdownFiles.clear();
            skippedFiles.clear();
            totalBytes[0] = zipBytes.length;
            Charset fallback = Charset.isSupported("GB18030") ? Charset.forName("GB18030") : StandardCharsets.ISO_8859_1;
            readZipWithCharset(zipBytes, fallback, markdownFiles, skippedFiles, totalBytes);
        }
    }

    private void readZipWithCharset(
            byte[] zipBytes,
            Charset charset,
            List<MarkdownFileEntry> markdownFiles,
            List<String> skippedFiles,
            long[] totalBytes
    ) throws IOException {
        long uncompressedBytes = 0L;
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), charset)) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String rawName = entry.getName();
                if (rawName == null || rawName.isBlank()) {
                    zis.closeEntry();
                    continue;
                }
                List<String> segments = validateAndSplitPath(rawName);
                if (entry.isDirectory() || rawName.endsWith("/") || rawName.endsWith("\\")) {
                    zis.closeEntry();
                    continue;
                }
                if (segments.isEmpty()) {
                    zis.closeEntry();
                    continue;
                }
                String normalizedPath = String.join("/", segments);
                if (isJunkOrHiddenPath(segments)) {
                    skippedFiles.add(normalizedPath);
                    zis.closeEntry();
                    continue;
                }
                String filename = segments.get(segments.size() - 1);
                if (!filename.toLowerCase(Locale.ROOT).endsWith(".md")) {
                    skippedFiles.add(normalizedPath);
                    zis.closeEntry();
                    continue;
                }
                if (markdownFiles.size() >= MAX_MARKDOWN_FILES) {
                    throw new IllegalArgumentException(
                            "Import limit exceeded: maximum " + MAX_MARKDOWN_FILES + " Markdown files allowed"
                    );
                }
                byte[] contentBytes = readBounded(zis, MAX_IMPORT_BYTES - uncompressedBytes);
                uncompressedBytes += contentBytes.length;
                totalBytes[0] = Math.max(totalBytes[0], uncompressedBytes);
                markdownFiles.add(new MarkdownFileEntry(
                        segments,
                        new String(contentBytes, StandardCharsets.UTF_8)
                ));
                zis.closeEntry();
            }
        }
    }

    private void addSingleFileEntry(
            String rawPath,
            byte[] bytes,
            List<MarkdownFileEntry> markdownFiles,
            List<String> skippedFiles
    ) {
        List<String> segments = validateAndSplitPath(rawPath);
        if (segments.isEmpty()) {
            return;
        }
        String normalizedPath = String.join("/", segments);
        if (isJunkOrHiddenPath(segments)) {
            skippedFiles.add(normalizedPath);
            return;
        }
        String filename = segments.get(segments.size() - 1);
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".md")) {
            skippedFiles.add(normalizedPath);
            return;
        }
        if (markdownFiles.size() >= MAX_MARKDOWN_FILES) {
            throw new IllegalArgumentException(
                    "Import limit exceeded: maximum " + MAX_MARKDOWN_FILES + " Markdown files allowed"
            );
        }
        markdownFiles.add(new MarkdownFileEntry(
                segments,
                new String(bytes, StandardCharsets.UTF_8)
        ));
    }

    static List<String> validateAndSplitPath(String rawPath) {
        if (rawPath.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Invalid archive path: null byte not allowed");
        }
        String unified = rawPath.replace('\\', '/');
        if (unified.startsWith("/") || WINDOWS_DRIVE_PATTERN.matcher(unified).matches()) {
            throw new IllegalArgumentException("Invalid archive path: absolute paths are not allowed");
        }
        String[] parts = unified.split("/");
        List<String> segments = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                throw new IllegalArgumentException("Invalid archive path: path traversal is not allowed");
            }
            segments.add(Normalizer.normalize(part, Normalizer.Form.NFC));
        }
        return segments;
    }

    private static boolean isJunkOrHiddenPath(List<String> segments) {
        for (String segment : segments) {
            String lower = segment.toLowerCase(Locale.ROOT);
            if ("__macosx".equals(lower) || OS_JUNK_NAMES.contains(lower) || segment.startsWith(".")) {
                return true;
            }
        }
        return false;
    }

    private static List<MarkdownFileEntry> stripCommonRootWrapper(List<MarkdownFileEntry> entries) {
        if (entries.isEmpty()) {
            return new ArrayList<>();
        }
        String candidateRoot = entries.get(0).segments().get(0);
        boolean allShareRoot = true;
        boolean hasNestedFolder = false;
        for (MarkdownFileEntry entry : entries) {
            List<String> segs = entry.segments();
            if (segs.size() < 2 || !segs.get(0).equals(candidateRoot)) {
                allShareRoot = false;
                break;
            }
            if (segs.size() >= 3) {
                hasNestedFolder = true;
            }
        }
        if (!allShareRoot || !hasNestedFolder) {
            return new ArrayList<>(entries);
        }
        List<MarkdownFileEntry> stripped = new ArrayList<>(entries.size());
        for (MarkdownFileEntry entry : entries) {
            stripped.add(new MarkdownFileEntry(
                    entry.segments().subList(1, entry.segments().size()),
                    entry.content()
            ));
        }
        return stripped;
    }

    static ParsedMarkdown parseMarkdown(String rawContent) {
        if (rawContent == null || rawContent.isEmpty()) {
            return new ParsedMarkdown(null, null, null, null, "");
        }
        String content = rawContent.startsWith("\uFEFF") ? rawContent.substring(1) : rawContent;
        content = content.replace("\r\n", "\n").replace("\r", "\n");

        if (!content.startsWith("---")) {
            return new ParsedMarkdown(null, null, null, null, content.strip());
        }
        int firstNewline = content.indexOf('\n');
        if (firstNewline < 0 || !content.substring(0, firstNewline).trim().equals("---")) {
            return new ParsedMarkdown(null, null, null, null, content.strip());
        }

        String[] lines = content.substring(firstNewline + 1).split("\n", -1);
        int closingLineIndex = -1;
        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if ("---".equals(trimmed) || "...".equals(trimmed)) {
                closingLineIndex = i;
                break;
            }
        }
        if (closingLineIndex < 0) {
            // Unclosed / malformed YAML frontmatter: gracefully fall back to raw markdown body
            return new ParsedMarkdown(null, null, null, null, content.strip());
        }

        String title = null;
        String priority = null;
        String status = null;
        LocalDate dueDate = null;

        for (int i = 0; i < closingLineIndex; i++) {
            String line = lines[i];
            if (line.isBlank() || line.startsWith(" ") || line.startsWith("\t") || line.trim().startsWith("#")) {
                continue;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = unquoteYamlValue(line.substring(colon + 1).trim());
            if (value == null || value.isBlank()) {
                continue;
            }
            switch (key) {
                case "title" -> title = value;
                case "priority" -> {
                    String lower = value.toLowerCase(Locale.ROOT);
                    if (VALID_PRIORITIES.contains(lower)) {
                        priority = lower;
                    }
                }
                case "status" -> status = value;
                case "duedate", "due_date", "due" -> dueDate = parseLocalDateLenient(value);
                default -> {
                    // Ignore unknown frontmatter keys gracefully
                }
            }
        }

        StringBuilder bodyBuilder = new StringBuilder();
        for (int i = closingLineIndex + 1; i < lines.length; i++) {
            if (i > closingLineIndex + 1) {
                bodyBuilder.append('\n');
            }
            bodyBuilder.append(lines[i]);
        }
        return new ParsedMarkdown(title, priority, status, dueDate, bodyBuilder.toString().strip());
    }

    private static String unquoteYamlValue(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        String v = raw;
        if ((v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2)
                || (v.startsWith("'") && v.endsWith("'") && v.length() >= 2)) {
            v = v.substring(1, v.length() - 1);
        }
        v = v.trim();
        if (v.equalsIgnoreCase("null") || v.equals("~")) {
            return null;
        }
        return v;
    }

    private static LocalDate parseLocalDateLenient(String raw) {
        if (raw == null || raw.length() < 10) {
            return null;
        }
        String candidate = raw.length() > 10 ? raw.substring(0, 10) : raw;
        try {
            return LocalDate.parse(candidate);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    static List<String> extractWikilinks(String markdownBody) {
        if (markdownBody == null || markdownBody.isBlank()) {
            return List.of();
        }
        Set<String> targets = new LinkedHashSet<>();
        Matcher matcher = WIKILINK_PATTERN.matcher(markdownBody);
        while (matcher.find()) {
            String target = matcher.group(1).trim();
            if (!target.isEmpty()) {
                targets.add(Normalizer.normalize(target, Normalizer.Form.NFC));
            }
        }
        return List.copyOf(targets);
    }

    private static UUID resolveWikilinkTarget(
            String rawTarget,
            Map<String, UUID> nodePathToId,
            Map<String, UUID> nodeNameToId
    ) {
        String cleaned = rawTarget.replace('\\', '/').trim();
        if (cleaned.toLowerCase(Locale.ROOT).endsWith(".md")) {
            cleaned = cleaned.substring(0, cleaned.length() - 3);
        }
        cleaned = cleaned.replaceAll("^/+|/+$", "");
        if (cleaned.isEmpty()) {
            return null;
        }
        String normalized = normalizeLookupKey(cleaned);
        UUID byPath = nodePathToId.get(normalized);
        if (byPath != null) {
            return byPath;
        }
        UUID byName = nodeNameToId.get(normalized);
        if (byName != null) {
            return byName;
        }
        int lastSlash = cleaned.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash < cleaned.length() - 1) {
            return nodeNameToId.get(normalizeLookupKey(cleaned.substring(lastSlash + 1)));
        }
        return null;
    }

    private static UUID resolveStatusId(String requestedStatus, List<WorkflowStatusView> statuses) {
        if (requestedStatus == null || requestedStatus.isBlank() || statuses.isEmpty()) {
            return null;
        }
        String target = requestedStatus.trim().toLowerCase(Locale.ROOT);
        for (WorkflowStatusView status : statuses) {
            if (status.name() != null && status.name().trim().toLowerCase(Locale.ROOT).equals(target)) {
                return status.id();
            }
        }
        String normalizedCategory = target.replace(' ', '_').replace('-', '_');
        for (WorkflowStatusView status : statuses) {
            if (status.category() != null && status.category().trim().toLowerCase(Locale.ROOT).equals(normalizedCategory)) {
                return status.id();
            }
        }
        return null;
    }

    private static boolean isNodeDescriptionFilename(String stem, String folderName) {
        if (stem.equalsIgnoreCase("index")
                || stem.equalsIgnoreCase("_index")
                || stem.equalsIgnoreCase("readme")) {
            return true;
        }
        return folderName != null && stem.equalsIgnoreCase(folderName.trim());
    }

    private static String stripMarkdownExtension(String filename) {
        if (filename.toLowerCase(Locale.ROOT).endsWith(".md")) {
            return filename.substring(0, filename.length() - 3);
        }
        return filename;
    }

    private static String buildExistingNodePath(ExistingNode node, Map<UUID, ExistingNode> existingById) {
        List<String> parts = new ArrayList<>();
        ExistingNode cursor = node;
        int guard = 0;
        while (cursor != null && guard++ < 64) {
            parts.add(0, normalizeLookupKey(cursor.name()));
            cursor = cursor.parentId() != null ? existingById.get(cursor.parentId()) : null;
        }
        return String.join("/", parts);
    }

    private static String normalizeLookupKey(String value) {
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    private static String truncate(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength).trim();
    }

    private static boolean isZipUpload(String filename, byte[] bytes) {
        if (filename.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            return true;
        }
        return bytes.length >= 4
                && bytes[0] == 'P'
                && bytes[1] == 'K'
                && (bytes[2] == 3 || bytes[2] == 5 || bytes[2] == 7)
                && (bytes[3] == 4 || bytes[3] == 6 || bytes[3] == 8);
    }

    private static void checkByteBudget(long[] totalBytes, long addition) {
        if (addition < 0) {
            return;
        }
        totalBytes[0] += addition;
        if (totalBytes[0] > MAX_IMPORT_BYTES) {
            throw new IllegalArgumentException("Import payload exceeds 25 MB limit");
        }
    }

    private static byte[] readBounded(InputStream in, long remainingBudget) throws IOException {
        if (remainingBudget < 0) {
            throw new IllegalArgumentException("Import payload exceeds 25 MB limit");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long readTotal = 0L;
        int n;
        while ((n = in.read(buffer)) != -1) {
            readTotal += n;
            if (readTotal > remainingBudget) {
                throw new IllegalArgumentException("Import payload exceeds 25 MB limit");
            }
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static boolean isSecurityOrLimitException(IllegalArgumentException ex) {
        String msg = ex.getMessage();
        return msg != null && (msg.contains("Invalid archive path")
                || msg.contains("Import limit exceeded")
                || msg.contains("25 MB limit"));
    }

    private record CollectedInput(List<MarkdownFileEntry> markdownFiles, List<String> skippedFiles) {
    }

    private record MarkdownFileEntry(List<String> segments, String content) {
        String normalizedPath() {
            return String.join("/", segments);
        }
    }

    private record NodeKey(UUID parentId, String normalizedName) {
    }

    private record TaskNodeLinkKey(UUID taskId, UUID targetNodeId) {
    }

    private record PendingLinkSource(
            boolean isNodeSource,
            UUID sourceId,
            UUID taskPrimaryNodeId,
            List<String> targets
    ) {
    }

    record ParsedMarkdown(
            String title,
            String priority,
            String status,
            LocalDate dueDate,
            String body
    ) {
    }
}
