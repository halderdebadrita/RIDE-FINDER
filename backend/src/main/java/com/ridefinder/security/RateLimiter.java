package com.ridefinder.security;

/** Fixed-window request limiter. Implementations: in-memory (single node) and Redis (shared). */
public interface RateLimiter {
    /** @return true if the call identified by {@code key} is allowed within the current one-minute window. */
    boolean tryAcquire(String key, int limitPerMinute);
}
