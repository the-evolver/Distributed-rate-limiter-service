package com.ratelimiter.algorithm;

import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the in-memory fallback rate limiter.
 * Tests algorithm correctness without Redis dependency.
 */
class InMemoryRateLimiterTest {

    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter();

    private RateLimitRule buildRule(int maxRequests, int windowSeconds, RateLimitRule.Algorithm algorithm) {
        return RateLimitRule.builder()
                .ruleKey("test")
                .algorithm(algorithm)
                .maxRequests(maxRequests)
                .windowSeconds(windowSeconds)
                .burstCapacity(maxRequests)
                .refillRate((double) maxRequests / windowSeconds)
                .enabled(true)
                .build();
    }

    @Test
    @DisplayName("Should allow requests under the limit")
    void shouldAllowRequestsUnderLimit() {
        limiter.init();
        RateLimitRule rule = buildRule(5, 60, RateLimitRule.Algorithm.TOKEN_BUCKET);

        for (int i = 0; i < 5; i++) {
            RateLimitResult result = limiter.tryAcquire("test-allow", rule);
            assertThat(result.isAllowed()).isTrue();
            assertThat(result.isFallbackUsed()).isTrue();
        }
    }

    @Test
    @DisplayName("Should deny requests over the limit")
    void shouldDenyRequestsOverLimit() {
        limiter.init();
        RateLimitRule rule = buildRule(3, 60, RateLimitRule.Algorithm.TOKEN_BUCKET);

        // Exhaust the limit
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("test-deny", rule);
        }

        // Next request should be denied
        RateLimitResult result = limiter.tryAcquire("test-deny", rule);
        assertThat(result.isAllowed()).isFalse();
        assertThat(result.getRemaining()).isEqualTo(0);
        assertThat(result.getRetryAfterMs()).isGreaterThan(0);
    }

    @Test
    @DisplayName("Should track remaining correctly")
    void shouldTrackRemainingCorrectly() {
        limiter.init();
        RateLimitRule rule = buildRule(5, 60, RateLimitRule.Algorithm.SLIDING_WINDOW);

        RateLimitResult r1 = limiter.tryAcquire("test-remaining", rule);
        assertThat(r1.getRemaining()).isEqualTo(4);

        RateLimitResult r2 = limiter.tryAcquire("test-remaining", rule);
        assertThat(r2.getRemaining()).isEqualTo(3);
    }

    @Test
    @DisplayName("Should isolate different keys")
    void shouldIsolateDifferentKeys() {
        limiter.init();
        RateLimitRule rule = buildRule(2, 60, RateLimitRule.Algorithm.TOKEN_BUCKET);

        // Exhaust key A
        limiter.tryAcquire("key-a", rule);
        limiter.tryAcquire("key-a", rule);
        RateLimitResult rA = limiter.tryAcquire("key-a", rule);
        assertThat(rA.isAllowed()).isFalse();

        // Key B should still work
        RateLimitResult rB = limiter.tryAcquire("key-b", rule);
        assertThat(rB.isAllowed()).isTrue();
    }

    @Test
    @DisplayName("Should mark results as fallback")
    void shouldMarkAsFallback() {
        limiter.init();
        RateLimitRule rule = buildRule(10, 60, RateLimitRule.Algorithm.TOKEN_BUCKET);

        RateLimitResult result = limiter.tryAcquire("test-fallback", rule);
        assertThat(result.isFallbackUsed()).isTrue();
        assertThat(result.getAlgorithm()).contains("FALLBACK");
    }

    @Test
    @DisplayName("Reset should clear all counters")
    void resetShouldClearCounters() {
        limiter.init();
        RateLimitRule rule = buildRule(2, 60, RateLimitRule.Algorithm.TOKEN_BUCKET);

        // Exhaust
        limiter.tryAcquire("test-reset", rule);
        limiter.tryAcquire("test-reset", rule);
        assertThat(limiter.tryAcquire("test-reset", rule).isAllowed()).isFalse();

        // Reset
        limiter.reset();

        // Should work again
        assertThat(limiter.tryAcquire("test-reset", rule).isAllowed()).isTrue();
    }
}
