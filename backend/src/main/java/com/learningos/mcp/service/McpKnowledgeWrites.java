package com.learningos.mcp.service;

import com.learningos.knowledge.dto.CreateKnowledgeLinkRequest;
import com.learningos.knowledge.service.KnowledgeLinkService;
import com.learningos.task.dto.AddTaskDependencyRequest;
import com.learningos.task.dto.CreateExternalResourceRequest;
import com.learningos.task.dto.CreateTaskRequest;
import com.learningos.task.dto.LinkTaskNodeRequest;
import com.learningos.task.service.ExternalResourceService;
import com.learningos.task.service.TaskService;
import com.learningos.task.vo.TaskResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class McpKnowledgeWrites {

    private final TaskService tasks;
    private final ExternalResourceService resources;
    private final KnowledgeLinkService nodeLinks;

    public McpKnowledgeWrites(TaskService tasks, ExternalResourceService resources, KnowledgeLinkService nodeLinks) {
        this.tasks = tasks;
        this.resources = resources;
        this.nodeLinks = nodeLinks;
    }

    @Transactional
    public Map<String, Object> quickRecord(UUID workspaceId, CreateTaskRequest request, List<String> urls) {
        TaskResponse task = tasks.createTask(workspaceId, request);
        for (String url : urls) {
            int titleLength = Math.min(200, url.codePointCount(0, url.length()));
            String title = url.substring(0, url.offsetByCodePoints(0, titleLength));
            resources.createResource(workspaceId, new CreateExternalResourceRequest(null, task.id(), title, url, null, null));
        }
        return McpKnowledgeContext.fields("id", task.id(), "identifier", task.identifier(),
                "nodeId", task.nodeId(), "inbox", task.nodeId() == null, "statusId", task.statusId(),
                "version", task.version(), "resourceCount", urls.size());
    }

    @Transactional
    public Map<String, Object> linkKnowledge(UUID workspaceId, List<Association> associations) {
        List<Map<String, Object>> details = new ArrayList<>();
        int created = 0;
        List<Association> ordered = associations.stream()
                .sorted(Comparator.comparing(Association::type).thenComparing(Association::source)
                        .thenComparing(Association::target))
                .toList();
        for (Association link : ordered) {
            boolean added = switch (link.type()) {
                case NODE_LINK -> nodeLinks.createLinkIfAbsent(workspaceId,
                        new CreateKnowledgeLinkRequest(link.source(), link.target())) != null;
                case TASK_NODE -> tasks.addLinkedNodeIfAbsent(workspaceId, link.source(),
                        new LinkTaskNodeRequest(link.target()));
                case TASK_DEPENDENCY -> tasks.addDependencyIfAbsent(workspaceId, link.source(),
                        new AddTaskDependencyRequest(link.target()));
            };
            if (added) {
                created++;
            }
            details.add(Map.of("type", link.type().wireName, "sourceId", link.source(),
                    "targetId", link.target(), "status", added ? "created" : "skipped"));
        }
        return Map.of("createdCount", created, "skippedCount", details.size() - created, "details", details);
    }

    record Association(AssociationType type, UUID source, UUID target) {
    }

    enum AssociationType {
        NODE_LINK("nodeLink"), TASK_NODE("taskNode"), TASK_DEPENDENCY("taskDependency");

        private final String wireName;

        AssociationType(String wireName) {
            this.wireName = wireName;
        }
    }
}
