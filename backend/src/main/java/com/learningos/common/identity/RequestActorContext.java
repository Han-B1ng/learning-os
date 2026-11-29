package com.learningos.common.identity;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Thread-local holder for the active {@link RequestActor}.
 * Always cleared in a {@code finally} block to prevent leaking identity across pooled servlet threads.
 */
public final class RequestActorContext {

    private static final ThreadLocal<RequestActor> CURRENT = new ThreadLocal<>();

    private RequestActorContext() {
    }

    public static Optional<RequestActor> get() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static void set(RequestActor actor) {
        CURRENT.set(actor);
    }

    public static void clear() {
        CURRENT.remove();
    }

    public static <T> T runAs(RequestActor actor, Supplier<T> action) {
        RequestActor previous = CURRENT.get();
        CURRENT.set(actor);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
