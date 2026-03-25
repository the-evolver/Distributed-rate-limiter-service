package com.ratelimiter.algorithm;

import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;

/**
 * Strategy interface for rate limiting algorithms.
 * 
 * Implementations must be thread-safe and support atomic operations
 * via Redis Lua scripts for distributed consistency.
 */
public interface RateLimitAlgorithm {

    /**
     * Check if a request should be allowed under the rate limit.
     *
     * @param key  The unique identifier for this rate limit (e.g., "user:123:GET:/api/data")
     * @param rule The rate limit rule configuration
     * @return RateLimitResult with allowed status, remaining count, and retry-after
     */
    RateLimitResult tryAcquire(String key, RateLimitRule rule);

    /**
     * Get the algorithm type this implementation handles.
     */
    RateLimitRule.Algorithm getAlgorithmType();

    /**
     * Get a human-readable name for this algorithm.
     */
    default String getName() {
        return getAlgorithmType().name();
    }
}
