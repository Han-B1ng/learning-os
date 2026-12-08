package com.learningos.workspace.service;

import com.learningos.common.event.WorkspaceChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class WorkspaceEventBroadcasterTest {

    static class RecordingEmitter extends SseEmitter {
        final List<String> sentPayloadSummaries = new ArrayList<>();
        final AtomicBoolean completed = new AtomicBoolean(false);
        final AtomicBoolean failNextSend = new AtomicBoolean(false);
        Runnable completionCallback;

        RecordingEmitter() {
            super(0L);
        }

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (failNextSend.get()) {
                throw new IOException("Simulated broken pipe");
            }
            String summary = builder.build().stream()
                    .map(item -> String.valueOf(item.getData()))
                    .reduce("", (a, b) -> a + b);
            sentPayloadSummaries.add(summary);
        }

        @Override
        public synchronized void complete() {
            completed.set(true);
            super.complete();
            if (completionCallback != null) {
                completionCallback.run();
            }
        }

        @Override
        public synchronized void onCompletion(Runnable callback) {
            this.completionCallback = callback;
            super.onCompletion(callback);
        }
    }

    @Test
    void subscribeSendsConnectedAndBroadcastsOnlyToMatchingWorkspace() {
        List<RecordingEmitter> created = new ArrayList<>();
        WorkspaceEventBroadcaster broadcaster = new WorkspaceEventBroadcaster(() -> {
            RecordingEmitter emitter = new RecordingEmitter();
            created.add(emitter);
            return emitter;
        });

        UUID ws1 = UUID.randomUUID();
        UUID ws2 = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        broadcaster.subscribe(ws1, userId);
        broadcaster.subscribe(ws2, userId);

        assertThat(created).hasSize(2);
        assertThat(created.get(0).sentPayloadSummaries).hasSize(1);
        assertThat(created.get(0).sentPayloadSummaries.get(0)).contains("connected");
        assertThat(broadcaster.activeSubscriptionCount(ws1)).isEqualTo(1);
        assertThat(broadcaster.activeSubscriptionCount(ws2)).isEqualTo(1);

        WorkspaceChangedEvent event = new WorkspaceChangedEvent(
                ws1, "task", UUID.randomUUID(), "task.created", "mcp", Instant.now());
        broadcaster.onWorkspaceChanged(event);

        assertThat(created.get(0).sentPayloadSummaries).hasSize(2);
        assertThat(created.get(0).sentPayloadSummaries.get(1))
                .contains("workspace_changed")
                .contains("task.created")
                .contains("mcp");
        assertThat(created.get(1).sentPayloadSummaries).hasSize(1);
    }

    @Test
    void evictsOldestConnectionWhenUserWorkspaceExceedsCapOfEight() {
        List<RecordingEmitter> created = new ArrayList<>();
        WorkspaceEventBroadcaster broadcaster = new WorkspaceEventBroadcaster(() -> {
            RecordingEmitter emitter = new RecordingEmitter();
            created.add(emitter);
            return emitter;
        });

        UUID ws = UUID.randomUUID();
        UUID user = UUID.randomUUID();

        for (int i = 0; i < 10; i++) {
            broadcaster.subscribe(ws, user);
        }

        assertThat(broadcaster.activeSubscriptionCount(ws)).isEqualTo(WorkspaceEventBroadcaster.MAX_CONNECTIONS_PER_USER_WORKSPACE);
        assertThat(broadcaster.activeUserSubscriptionCount(ws, user)).isEqualTo(WorkspaceEventBroadcaster.MAX_CONNECTIONS_PER_USER_WORKSPACE);
        assertThat(created.get(0).completed.get()).isTrue();
        assertThat(created.get(1).completed.get()).isTrue();
        assertThat(created.get(2).completed.get()).isFalse();
        assertThat(created.get(9).completed.get()).isFalse();
    }

    @Test
    void removesBrokenEmitterOnBroadcastOrHeartbeatFailure() {
        List<RecordingEmitter> created = new ArrayList<>();
        WorkspaceEventBroadcaster broadcaster = new WorkspaceEventBroadcaster(() -> {
            RecordingEmitter emitter = new RecordingEmitter();
            created.add(emitter);
            return emitter;
        });

        UUID ws = UUID.randomUUID();
        UUID user = UUID.randomUUID();

        broadcaster.subscribe(ws, user);
        broadcaster.subscribe(ws, user);
        assertThat(broadcaster.activeSubscriptionCount(ws)).isEqualTo(2);

        created.get(0).failNextSend.set(true);
        broadcaster.onWorkspaceChanged(new WorkspaceChangedEvent(
                ws, "knowledge_node", UUID.randomUUID(), "knowledge_node.archived", "rest", Instant.now()));

        assertThat(created.get(0).completed.get()).isTrue();
        assertThat(broadcaster.activeSubscriptionCount(ws)).isEqualTo(1);
        assertThat(created.get(1).sentPayloadSummaries).hasSize(2);

        created.get(1).failNextSend.set(true);
        broadcaster.sendHeartbeat();

        assertThat(created.get(1).completed.get()).isTrue();
        assertThat(broadcaster.activeSubscriptionCount(ws)).isEqualTo(0);
    }

    @Test
    void removesSubscriptionWhenCompletedExternally() {
        AtomicInteger counter = new AtomicInteger();
        List<RecordingEmitter> created = new ArrayList<>();
        WorkspaceEventBroadcaster broadcaster = new WorkspaceEventBroadcaster(() -> {
            counter.incrementAndGet();
            RecordingEmitter emitter = new RecordingEmitter();
            created.add(emitter);
            return emitter;
        });

        UUID ws = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        broadcaster.subscribe(ws, user);

        assertThat(counter.get()).isEqualTo(1);
        assertThat(broadcaster.activeSubscriptionCount(ws)).isEqualTo(1);

        created.get(0).complete();
        assertThat(broadcaster.activeSubscriptionCount(ws)).isEqualTo(0);
    }
}
