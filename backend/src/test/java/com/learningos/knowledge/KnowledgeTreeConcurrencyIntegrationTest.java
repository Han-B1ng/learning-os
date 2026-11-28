package com.learningos.knowledge;

import com.learningos.AbstractPostgresIntegrationTest;
import com.learningos.common.web.ConflictException;
import com.learningos.knowledge.dto.CreateKnowledgeNodeRequest;
import com.learningos.knowledge.dto.MoveKnowledgeNodeRequest;
import com.learningos.knowledge.service.KnowledgeNodeService;
import com.learningos.knowledge.vo.KnowledgeNodeResponse;
import com.learningos.workspace.dto.CreateWorkspaceRequest;
import com.learningos.workspace.service.WorkspaceService;
import com.learningos.workspace.vo.WorkspaceResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class KnowledgeTreeConcurrencyIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private WorkspaceService workspaceService;

    @Autowired
    private KnowledgeNodeService knowledgeNodeService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void rejectsMovingNodeIntoItselfOrItsDescendant() {
        WorkspaceResponse ws = workspaceService.createWorkspace(new CreateWorkspaceRequest("Cycle Check WS", null));
        KnowledgeNodeResponse nodeA = knowledgeNodeService.createNode(
                ws.id(), new CreateKnowledgeNodeRequest(null, "Node A", null, null, 0));
        KnowledgeNodeResponse nodeB = knowledgeNodeService.createNode(
                ws.id(), new CreateKnowledgeNodeRequest(nodeA.id(), "Node B", null, null, 0));
        KnowledgeNodeResponse nodeC = knowledgeNodeService.createNode(
                ws.id(), new CreateKnowledgeNodeRequest(nodeB.id(), "Node C", null, null, 0));

        // Self-move A -> A rejected with 409 ConflictException
        assertThatThrownBy(() -> knowledgeNodeService.moveNode(
                ws.id(), nodeA.id(), new MoveKnowledgeNodeRequest(nodeA.id(), null, nodeA.version())))
                .isInstanceOf(ConflictException.class);

        // Descendant move A -> C rejected with 409 ConflictException
        assertThatThrownBy(() -> knowledgeNodeService.moveNode(
                ws.id(), nodeA.id(), new MoveKnowledgeNodeRequest(nodeC.id(), null, nodeA.version())))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void concurrentMutualMoveNeverProducesCycleUnderAdvisoryLock() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            // Run multiple rounds to maximize concurrent interleaving
            for (int round = 0; round < 5; round++) {
                WorkspaceResponse ws = workspaceService.createWorkspace(
                        new CreateWorkspaceRequest("Concurrent Move WS " + round, null));
                KnowledgeNodeResponse nodeA = knowledgeNodeService.createNode(
                        ws.id(), new CreateKnowledgeNodeRequest(null, "A", null, null, 0));
                KnowledgeNodeResponse nodeB = knowledgeNodeService.createNode(
                        ws.id(), new CreateKnowledgeNodeRequest(null, "B", null, null, 1));

                CyclicBarrier barrier = new CyclicBarrier(2);
                AtomicInteger successes = new AtomicInteger(0);
                AtomicInteger conflicts = new AtomicInteger(0);

                Callable<Void> moveAUnderB = () -> {
                    barrier.await();
                    try {
                        knowledgeNodeService.moveNode(
                                ws.id(), nodeA.id(), new MoveKnowledgeNodeRequest(nodeB.id(), null, nodeA.version()));
                        successes.incrementAndGet();
                    } catch (ConflictException ex) {
                        conflicts.incrementAndGet();
                    }
                    return null;
                };

                Callable<Void> moveBUnderA = () -> {
                    barrier.await();
                    try {
                        knowledgeNodeService.moveNode(
                                ws.id(), nodeB.id(), new MoveKnowledgeNodeRequest(nodeA.id(), null, nodeB.version()));
                        successes.incrementAndGet();
                    } catch (ConflictException ex) {
                        conflicts.incrementAndGet();
                    }
                    return null;
                };

                Future<Void> f1 = executor.submit(moveAUnderB);
                Future<Void> f2 = executor.submit(moveBUnderA);
                f1.get();
                f2.get();

                // Exactly one move succeeds; the second must be rejected by CTE cycle detection after lock release
                assertThat(successes.get()).isEqualTo(1);
                assertThat(conflicts.get()).isEqualTo(1);

                // Verify via PostgreSQL recursive CTE that NO cycle exists in the workspace
                Boolean hasCycle = jdbcTemplate.queryForObject(
                        """
                        WITH RECURSIVE walk AS (
                            SELECT id, parent_id, ARRAY[id] AS path, FALSE AS is_cycle
                            FROM knowledge_nodes
                            WHERE workspace_id = ? AND deleted_at IS NULL
                            UNION ALL
                            SELECT n.id, n.parent_id, w.path || n.id, n.id = ANY(w.path)
                            FROM knowledge_nodes n
                            INNER JOIN walk w ON n.id = w.parent_id
                            WHERE n.workspace_id = ? AND n.deleted_at IS NULL AND NOT w.is_cycle
                        )
                        SELECT EXISTS (SELECT 1 FROM walk WHERE is_cycle)
                        """,
                        Boolean.class,
                        ws.id(), ws.id()
                );
                assertThat(hasCycle).isFalse();
            }
        } finally {
            executor.shutdownNow();
        }
    }
}
