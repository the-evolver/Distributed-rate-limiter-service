package com.ratelimiter.annotation;

import com.ratelimiter.entity.RateLimitRule;

import java.lang.annotation.*;

/**
 * Declarative rate limiting annotation.
 * 
 * Apply to any Spring-managed method to enforce rate limits.
 * The AOP aspect intercepts calls and checks Redis before execution.
 * 
 * Usage examples:
 * 
 *   @RateLimit(key = "api-public", limit = 50, windowSeconds = 60)
 *   public ResponseEntity<?> getPublicData() { ... }
 * 
 *   @RateLimit(key = "login", limit = 5, windowSeconds = 300, keyType = KeyType.IP)
 *   public ResponseEntity<?> login() { ... }
 * 
 *   @RateLimit(key = "premium-api", limit = 1000, windowSeconds = 60,
 *              algorithm = Algorithm.TOKEN_BUCKET, burstCapacity = 1500)
 *   public ResponseEntity<?> premiumEndpoint() { ... }
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {

    /**
     * The rate limit key identifier.
     * Can be a static string or a SpEL expression starting with '#'.
     */
    String key();

    /**
     * Maximum number of requests allowed in the window.
     */
    int limit() default 100;

    /**
     * Time window in seconds.
     */
    int windowSeconds() default 60;

    /**
     * Algorithm to use. Defaults to config-level default.
     */
    RateLimitRule.Algorithm algorithm() default RateLimitRule.Algorithm.TOKEN_BUCKET;

    /**
     * How to resolve the rate limit key.
     */
    KeyType keyType() default KeyType.COMBINED;

    /**
     * Burst capacity for token bucket (0 = same as limit).
     */
    int burstCapacity() default 0;

    /**
     * Custom message when rate limit is exceeded.
     */
    String message() default "Rate limit exceeded. Please try again later.";

    /**
     * Whether to look up the rule from database first (overrides annotation values).
     */
    boolean useDbRule() default true;

    enum KeyType {
        /** Use the annotation key as-is */
        STATIC,
        /** Resolve from client IP address */
        IP,
        /** Resolve from authenticated user */
        USER,
        /** Resolve from API key header */
        API_KEY,
        /** Combine key + IP/user for per-client limiting */
        COMBINED
    }
}
