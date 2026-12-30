package com.turfballers.security;

import com.turfballers.exception.ApiException;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory sliding window per client address. Enough for one server instance. */
@Component
public class RateLimiter {
    private static final long WINDOW_MS = 10 * 60 * 1000;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public void check(String bucket, String client, int limit) {
        long now = System.currentTimeMillis();
        if (hits.size() > 10_000) {
            hits.values().removeIf(q -> {
                synchronized (q) {
                    return q.isEmpty() || now - q.peekLast() > WINDOW_MS;
                }
            });
        }
        Deque<Long> queue = hits.computeIfAbsent(bucket + '|' + client, k -> new ArrayDeque<>());
        synchronized (queue) {
            while (!queue.isEmpty() && now - queue.peekFirst() > WINDOW_MS) queue.pollFirst();
            if (queue.size() >= limit) {
                throw ApiException.tooMany("Too many attempts. Please wait a few minutes and try again.");
            }
            queue.addLast(now);
        }
    }
}
