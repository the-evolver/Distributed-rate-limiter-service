package com.ratelimiter.algorithm;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory rate limiter used as a fallback when Redis is unavailable.
 * Uses a simple sliding window counter with Caffeine cache for auto-expiry.
 * 
 * IMPORTANT: This provides per-instance limiting only (not distributed).
 * Eventual consistency is maintained when Redis comes back online.
 */
@Slf4j
@Component
public class InMemoryRateLimiter {

    @Value("${ratelimiter.fallback.max-size:10000}")
    private int maxSize;

    @Value("${ratelimiter.fallback.expire-after-seconds:120}")
    private int expireAfterSeconds;

    private Cache<String, WindowCounter> counterCache;

    @PostConstruct
    public void init() {
        counterCache = Caffeine.newBuilder()
                .maximumSize(maxSize)
                .expireAfterWrite(expireAfterSeconds, TimeUnit.SECONDS)
                .recordStats()
                .build();
        log.info("In-memory fallback limiter initialized: maxSize={}, expiry={}s", maxSize, expireAfterSeconds);
    }

    public RateLimitResult tryAcquire(String key, RateLimitRule rule) {
        WindowCounter counter = counterCache.get(key, k -> new WindowCounter(rule.getWindowSeconds()));

        boolean allowed = counter.tryIncrement(rule.getMaxRequests());
        int remaining = Math.max(0, rule.getMaxRequests() - counter.getCount());

        long retryAfterMs = 0;
        if (!allowed) {
            retryAfterMs = counter.getRetryAfterMs();
        }

        String algorithm = rule.getAlgorithm() != null ? rule.getAlgorithm().name() : "IN_MEMORY";

        log.debug("InMemory [{}]: allowed={}, remaining={}, retryAfter={}ms",
                key, allowed, remaining, retryAfterMs);

        return RateLimitResult.builder()
                .allowed(allowed)
                .remaining(remaining)
                .retryAfterMs(retryAfterMs)
                .algorithm(algorithm + "_FALLBACK")
                .fallbackUsed(true)
                .key(key)
                .build();
    }

    /**
     * Clear all counters (useful when Redis comes back online)
     */
    public void reset() {
        counterCache.invalidateAll();
        log.info("In-memory fallback counters cleared");
    }

    public long getActiveCounters() {
        return counterCache.estimatedSize();
    }

    /**
     * Thread-safe sliding window counter for a single key.
     */
    private static class WindowCounter {
        private final AtomicInteger count = new AtomicInteger(0);
        private final AtomicLong windowStart = new AtomicLong(System.currentTimeMillis());
        private final long windowMs;

        WindowCounter(int windowSeconds) {
            this.windowMs = windowSeconds * 1000L;
        }

        synchronized boolean tryIncrement(int maxRequests) {
            long now = System.currentTimeMillis();
            long start = windowStart.get();

            // Reset window if expired
            if (now - start >= windowMs) {
                count.set(0);
                windowStart.set(now);
            }

            if (count.get() < maxRequests) {
                count.incrementAndGet();
                return true;
            }
            return false;
        }

        int getCount() {
            long now = System.currentTimeMillis();
            if (now - windowStart.get() >= windowMs) {
                return 0; // Window expired
            }
            return count.get();
        }

        long getRetryAfterMs() {
            long elapsed = System.currentTimeMillis() - windowStart.get();
            return Math.max(0, windowMs - elapsed);
        }
    }
}
