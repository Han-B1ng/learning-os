package com.learningos.workspace.service;

import com.fasterxml.jackson.core.io.JsonStringEncoder;
import com.learningos.common.identity.CurrentUserProvider;
import com.learningos.common.web.ResourceNotFoundException;
import com.learningos.knowledge.api.KnowledgeExportQueryApi;
import com.learningos.knowledge.api.KnowledgeExportQueryApi.Link;
import com.learningos.knowledge.api.KnowledgeExportQueryApi.Node;
import com.learningos.planning.api.PlanningExportQueryApi;
import com.learningos.planning.api.PlanningExportQueryApi.Review;
import com.learningos.task.api.TaskExportQueryApi;
import com.learningos.task.api.TaskExportQueryApi.Resource;
import com.learningos.task.api.TaskExportQueryApi.Task;
import com.learningos.workspace.entity.WorkspaceEntity;
import com.learningos.workspace.mapper.WorkspaceMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@Service
public class WorkspaceExportService {

    private final CurrentUserProvider users;
    private final WorkspaceService access;
    private final WorkspaceMapper workspaces;
    private final KnowledgeExportQueryApi knowledge;
    private final TaskExportQueryApi tasks;
    private final PlanningExportQueryApi planning;

    public WorkspaceExportService(CurrentUserProvider users, WorkspaceService access, WorkspaceMapper workspaces,
                                  KnowledgeExportQueryApi knowledge, TaskExportQueryApi tasks,
                                  PlanningExportQueryApi planning) {
        this.users = users;
        this.access = access;
        this.workspaces = workspaces;
        this.knowledge = knowledge;
        this.tasks = tasks;
        this.planning = planning;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Archive export(UUID workspaceId) throws IOException {
        UUID userId = users.requireCurrentUser().id();
        access.requireWorkspaceRead(workspaceId, userId);
        WorkspaceEntity workspace = workspaces.selectById(workspaceId);
        if (workspace == null || workspace.getDeletedAt() != null) {
            throw new ResourceNotFoundException("Workspace not found");
        }

        var tree = knowledge.loadKnowledge(workspaceId);
        var execution = tasks.loadTasks(workspaceId);
        var plan = planning.loadPlanning(workspaceId);
        var nodes = tree.nodes().stream().collect(Collectors.toMap(Node::id, Function.identity()));
        var children = tree.nodes().stream().filter(n -> n.parentId() != null && nodes.containsKey(n.parentId()))
                .collect(Collectors.groupingBy(Node::parentId));
        var outgoing = tree.links().stream().collect(Collectors.groupingBy(Link::source));
        var incoming = tree.links().stream().collect(Collectors.groupingBy(Link::target));
        var taskRows = execution.tasks().stream().collect(Collectors.toMap(Task::id, Function.identity()));
        var subtasks = execution.tasks().stream().filter(t -> t.parentId() != null)
                .collect(Collectors.groupingBy(Task::parentId));
        var blockers = execution.dependencies().stream().filter(d -> taskRows.containsKey(d.blockerId()))
                .collect(Collectors.groupingBy(TaskExportQueryApi.Dependency::blockedId,
                        Collectors.mapping(d -> taskRows.get(d.blockerId()), Collectors.toList())));
        var resources = execution.resources().stream().collect(Collectors.groupingBy(Resource::targetId));
        var reviews = plan.reviews().stream().collect(Collectors.groupingBy(Review::targetId));

        var folders = new HashMap<UUID, Path>();
        Set<String> usedFolders = new HashSet<>();
        for (Node node : tree.nodes()) {
            if (node.parentId() == null || !nodes.containsKey(node.parentId())) {
                assignFolders(node, Path.of("nodes"), folders, children, usedFolders);
            }
        }

        String prefix = workspace.getIssuePrefix();
        var buffer = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            write(zip, Path.of("README.md"), readme(workspace, tree.nodes().size(), execution.tasks().size(), plan));
            for (Node node : tree.nodes()) {
                Path folder = folders.get(node.id());
                Path file = folder.resolve("_index.md");
                var md = new StringBuilder("---\n");
                field(md, "id", node.id());
                field(md, "name", node.name());
                field(md, "path", archivePath(folder));
                md.append("archived: ").append(node.archived()).append('\n');
                field(md, "updatedAt", node.updatedAt());
                body(md, node.name(), node.description());
                var targets = outgoing.getOrDefault(node.id(), List.of()).stream().map(Link::target).toList();
                var sources = incoming.getOrDefault(node.id(), List.of()).stream().map(Link::source).toList();
                appendLinks(md, "Outgoing Links", targets, folder, nodes, folders);
                appendLinks(md, "Backlinks", sources, folder, nodes, folders);
                appendNotes(md, resources.getOrDefault(node.id(), List.of()), reviews.getOrDefault(node.id(), List.of()));
                write(zip, file, md.toString());
            }
            for (Task task : execution.tasks()) {
                Path folder = task.nodeId() == null ? Path.of("inbox") : folders.get(task.nodeId());
                if (folder == null) folder = Path.of("inbox");
                String identifier = identifier(prefix, task);
                var md = new StringBuilder("---\n");
                field(md, "identifier", identifier);
                field(md, "title", task.title());
                field(md, "status", task.status());
                field(md, "priority", task.priority());
                field(md, "startDate", task.startDate());
                field(md, "dueDate", task.dueDate());
                field(md, "updatedAt", task.updatedAt());
                body(md, identifier + " " + task.title(), task.description());
                md.append("\n## Subtasks\n");
                for (Task child : subtasks.getOrDefault(task.id(), List.of())) {
                    md.append(child.done() ? "- [x] " : "- [ ] ").append(identifier(prefix, child))
                            .append(" ").append(inline(child.title())).append('\n');
                }
                md.append("\n## Blocked By\n");
                for (Task blocker : blockers.getOrDefault(task.id(), List.of())) {
                    md.append("- ").append(identifier(prefix, blocker)).append(" ").append(inline(blocker.title())).append('\n');
                }
                appendNotes(md, resources.getOrDefault(task.id(), List.of()), reviews.getOrDefault(task.id(), List.of()));
                write(zip, folder.resolve(safeName(identifier) + "-" + safeName(task.title()) + ".md"), md.toString());
            }
        }
        String slug = prefix.toLowerCase(Locale.ROOT) + "-export.zip";
        return new Archive(slug, buffer.toByteArray());
    }

    private static String readme(WorkspaceEntity workspace, int nodes, int tasks, PlanningExportQueryApi.Snapshot plan) {
        var md = new StringBuilder("# ").append(inline(workspace.getName()))
                .append("\n\n- Issue prefix: ").append(workspace.getIssuePrefix())
                .append("\n- Exported at (UTC): ").append(Instant.now())
                .append("\n- Nodes: ").append(nodes).append("\n- Tasks: ").append(tasks)
                .append("\n\n## Cycles\n");
        for (var cycle : plan.cycles()) {
            md.append("- ").append(inline(cycle.name())).append(" (").append(cycle.status()).append("): ")
                    .append(cycle.startDate()).append(" → ").append(cycle.endDate()).append('\n');
        }
        md.append("\n## Milestones\n");
        for (var milestone : plan.milestones()) {
            md.append(milestone.completed() ? "- [x] " : "- [ ] ").append(inline(milestone.name()));
            if (milestone.targetDate() != null) md.append(" · ").append(milestone.targetDate());
            md.append('\n');
        }
        return md.toString();
    }

    private static void assignFolders(Node node, Path parent, Map<UUID, Path> folders,
                                      Map<UUID, List<Node>> children, Set<String> used) {
        String name = safeName(node.name());
        Path folder = parent.resolve(name);
        for (int suffix = 2; !used.add(archivePath(folder).toLowerCase(Locale.ROOT)); suffix++) {
            folder = parent.resolve(name + "-" + suffix);
        }
        folders.put(node.id(), folder);
        for (Node child : children.getOrDefault(node.id(), List.of())) {
            assignFolders(child, folder, folders, children, used);
        }
    }

    private static String safeName(String title) {
        String cleaned = Normalizer.normalize(title, Normalizer.Form.NFC)
                .replaceAll("[^\\p{L}\\p{M}\\p{N} _-]+", "-")
                .replaceAll("^[ -]+|[ -]+$", "");
        if (cleaned.isEmpty()) return "untitled";
        if (cleaned.matches("(?i)CON|PRN|AUX|NUL|COM[1-9¹²³]|LPT[1-9¹²³]")) cleaned = "_" + cleaned;
        int count = Math.min(48, cleaned.codePointCount(0, cleaned.length()));
        return cleaned.substring(0, cleaned.offsetByCodePoints(0, count)).stripTrailing();
    }

    private static String identifier(String prefix, Task task) {
        return prefix + "-" + task.number();
    }

    private static void field(StringBuilder md, String key, Object value) {
        md.append(key).append(": ");
        if (value == null) md.append("null");
        else md.append('"').append(JsonStringEncoder.getInstance().quoteAsString(value.toString())).append('"');
        md.append('\n');
    }

    private static String inline(String value) {
        return value.replaceAll("\\R", " ").replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]");
    }

    private static void body(StringBuilder md, String title, String markdown) {
        md.append("---\n\n# ").append(inline(title)).append("\n\n");
        if (markdown != null) md.append(markdown).append('\n');
    }

    private static void appendLinks(StringBuilder md, String heading, List<UUID> ids, Path from,
                                    Map<UUID, Node> nodes, Map<UUID, Path> folders) {
        md.append("\n## ").append(heading).append('\n');
        for (UUID id : ids) {
            if (!folders.containsKey(id)) continue;
            Path relative = from.relativize(folders.get(id).resolve("_index.md"));
            md.append("- [").append(inline(nodes.get(id).name())).append("](<")
                    .append(archivePath(relative)).append(">)\n");
        }
    }

    private static void appendNotes(StringBuilder md, List<Resource> resources, List<Review> reviews) {
        md.append("\n## External Resources\n");
        for (Resource resource : resources) {
            md.append("- ").append(inline(resource.title())).append(" — <")
                    .append(resource.url().replace("<", "%3C").replace(">", "%3E")).append(">\n");
        }
        md.append("\n## Feynman Reviews\n");
        for (Review review : reviews) {
            md.append("\n### ").append(review.reviewedAt()).append(" · ").append(review.outcome()).append("\n\n");
            if (review.note() != null) md.append(review.note()).append('\n');
        }
    }

    private static String archivePath(Path path) {
        return path.toString().replace(java.io.File.separatorChar, '/');
    }

    private static void write(ZipOutputStream zip, Path path, String value) throws IOException {
        zip.putNextEntry(new ZipEntry(archivePath(path)));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    public record Archive(String filename, byte[] content) {}
}
