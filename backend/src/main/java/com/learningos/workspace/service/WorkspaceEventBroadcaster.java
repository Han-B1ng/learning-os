package com.learningos.workspace.service;

import com.learningos.common.event.AuthSessionInvalidatedEvent;
import com.learningos.common.event.WorkspaceChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Manages per-workspace SSE connections and broadcasts committed {@link WorkspaceChangedEvent}s.
 * Enforces a per-(workspaceId, userId) cap and cleans up emitters on completion, timeout, or error.
 */
@Service
public class WorkspaceEventBroadcaster {

    public static final int MAX_CONNECTIONS_PER_USER_WORKSPACE = 8;
    private static final Logger log = LoggerFactory.getLogger(WorkspaceEventBroadcaster.class);

    private record UserWorkspaceKey(UUID workspaceId, UUID userId) {
    }

    private record Subscription(UUID workspaceId, UUID userId, UUID sessionId, SseEmitter emitter, BooleanSupplier canRead) {
    }

    private final ConcurrentHashMap<UUID, Deque<Subscription>> workspaceSubscriptions = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UserWorkspaceKey, Deque<Subscription>> userWorkspaceSubscriptions = new ConcurrentHashMap<>();
    private final Supplier<SseEmitter> emitterFactory;

    public WorkspaceEventBroadcaster() {
        this(() -> new SseEmitter(0L));
    }

    WorkspaceEventBroadcaster(Supplier<SseEmitter> emitterFactory) {
        this.emitterFactory = emitterFactory;
    }

    public SseEmitter subscribe(UUID workspaceId, UUID userId) {
        return subscribe(workspaceId, userId, null);
    }

    public SseEmitter subscribe(UUID workspaceId, UUID userId, UUID sessionId) {
        return subscribe(workspaceId, userId, sessionId, () -> true);
    }

    SseEmitter subscribe(UUID workspaceId, UUID userId, UUID sessionId, BooleanSupplier canRead) {
        SseEmitter emitter = emitterFactory.get();
        Subscription subscription = new Subscription(workspaceId, userId, sessionId, emitter, canRead);
        UserWorkspaceKey userKey = new UserWorkspaceKey(workspaceId, userId);

        List<Subscription> evicted = new ArrayList<>();
        synchronized (this) {
            Deque<Subscription> userDeque = userWorkspaceSubscriptions.computeIfAbsent(
                    userKey, k -> new ConcurrentLinkedDeque<>());
            Deque<Subscription> wsDeque = workspaceSubscriptions.computeIfAbsent(
                    workspaceId, k -> new ConcurrentLinkedDeque<>());

            while (userDeque.size() >= MAX_CONNECTIONS_PER_USER_WORKSPACE) {
                Subscription oldest = userDeque.pollFirst();
                if (oldest == null) {
                    break;
                }
                wsDeque.remove(oldest);
                evicted.add(oldest);
            }

            userDeque.addLast(subscription);
            wsDeque.addLast(subscription);
        }

        for (Subscription old : evicted) {
            completeQuietly(old.emitter());
        }

        emitter.onCompletion(() -> removeSubscription(subscription));
        emitter.onTimeout(() -> {
            removeSubscription(subscription);
            completeQuietly(emitter);
        });
        emitter.onError(ex -> {
            removeSubscription(subscription);
            completeQuietly(emitter);
        });

        try {
            Map<String, Object> connectedPayload = new LinkedHashMap<>();
            connectedPayload.put("workspaceId", workspaceId.toString());
            connectedPayload.put("connectedAt", Instant.now().toString());
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(connectedPayload, MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ex) {
            removeSubscription(subscription);
            completeQuietly(emitter);
        }

        return emitter;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onWorkspaceChanged(WorkspaceChangedEvent event) {
        if (event == null || event.workspaceId() == null) {
            return;
        }
        Deque<Subscription> subscribers = workspaceSubscriptions.get(event.workspaceId());
        if (subscribers == null || subscribers.isEmpty()) {
            return;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("workspaceId", event.workspaceId().toString());
        payload.put("entityType", event.entityType());
        payload.put("entityId", event.entityId() != null ? event.entityId().toString() : null);
        payload.put("action", event.action());
        payload.put("source", event.source());
        payload.put("occurredAt", event.occurredAt() != null ? event.occurredAt().toString() : Instant.now().toString());

        for (Subscription sub : List.copyOf(subscribers)) {
            if (!stillAuthorized(sub)) {
                continue;
            }
            try {
                sub.emitter().send(SseEmitter.event()
                        .name("workspace_changed")
                        .data(payload, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException ex) {
                log.debug("Removing failed SSE subscriber for workspace {}: {}", event.workspaceId(), ex.getMessage());
                removeSubscription(sub);
                completeQuietly(sub.emitter());
            }
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAuthSessionInvalidated(AuthSessionInvalidatedEvent event) {
        if (event == null || (event.userId() == null && event.revokedSessionId() == null)) {
            return;
        }
        List<Subscription> toClose = new ArrayList<>();
        for (Deque<Subscription> subscribers : workspaceSubscriptions.values()) {
            for (Subscription sub : List.copyOf(subscribers)) {
                if (matchesInvalidation(sub, event)) {
                    toClose.add(sub);
                }
            }
        }
        for (Subscription sub : toClose) {
            removeSubscription(sub);
            completeQuietly(sub.emitter());
        }
    }

    private static boolean matchesInvalidation(Subscription sub, AuthSessionInvalidatedEvent event) {
        if (event.revokedSessionId() != null) {
            boolean sessionMatches = event.revokedSessionId().equals(sub.sessionId());
            boolean userMatches = event.userId() == null || event.userId().equals(sub.userId());
            return sessionMatches && userMatches;
        }
        if (event.userId() == null || !event.userId().equals(sub.userId())) {
            return false;
        }
        if (event.keepSessionId() != null) {
            return !event.keepSessionId().equals(sub.sessionId());
        }
        return true;
    }

    @Scheduled(fixedDelay = 25_000L, initialDelay = 25_000L)
    public void sendHeartbeat() {
        for (Deque<Subscription> subscribers : workspaceSubscriptions.values()) {
            for (Subscription sub : List.copyOf(subscribers)) {
                if (!stillAuthorized(sub)) {
                    continue;
                }
                try {
                    sub.emitter().send(SseEmitter.event().comment("heartbeat"));
                } catch (IOException | IllegalStateException ex) {
                    removeSubscription(sub);
                    completeQuietly(sub.emitter());
                }
            }
        }
    }

    private boolean stillAuthorized(Subscription sub) {
        if (sub.canRead().getAsBoolean()) {
            return true;
        }
        removeSubscription(sub);
        completeQuietly(sub.emitter());
        return false;
    }

    public int activeSubscriptionCount(UUID workspaceId) {
        Deque<Subscription> subscribers = workspaceSubscriptions.get(workspaceId);
        return subscribers == null ? 0 : subscribers.size();
    }

    int activeUserSubscriptionCount(UUID workspaceId, UUID userId) {
        Deque<Subscription> subscribers = userWorkspaceSubscriptions.get(new UserWorkspaceKey(workspaceId, userId));
        return subscribers == null ? 0 : subscribers.size();
    }

    private synchronized void removeSubscription(Subscription subscription) {
        Deque<Subscription> wsDeque = workspaceSubscriptions.get(subscription.workspaceId());
        if (wsDeque != null) {
            wsDeque.remove(subscription);
            if (wsDeque.isEmpty()) {
                workspaceSubscriptions.remove(subscription.workspaceId(), wsDeque);
            }
        }
        UserWorkspaceKey userKey = new UserWorkspaceKey(subscription.workspaceId(), subscription.userId());
        Deque<Subscription> userDeque = userWorkspaceSubscriptions.get(userKey);
        if (userDeque != null) {
            userDeque.remove(subscription);
            if (userDeque.isEmpty()) {
                userWorkspaceSubscriptions.remove(userKey, userDeque);
            }
        }
    }

    private static void completeQuietly(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (Exception ignored) {
            // Emitter may already be completed or disconnected.
        }
    }
}
