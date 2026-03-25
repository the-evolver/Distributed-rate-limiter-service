package com.ratelimiter.service;

import com.ratelimiter.algorithm.InMemoryRateLimiter;
import com.ratelimiter.algorithm.RateLimitAlgorithm;
import com.ratelimiter.config.RateLimiterConfig.RateLimiterProperties;
import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;
import com.ratelimiter.repository.RateLimitRuleRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Core rate limiting service.
 * 
 * Orchestrates:
 * 1. Rule lookup (MySQL + in-memory cache)
 * 2. Algorithm selection (Strategy Pattern)
 * 3. Redis-based distributed limiting
 * 4. Circuit breaker for Redis failures
 * 5. In-memory fallback when Redis is down
 */
@Slf4j
@Service
public class RateLimiterService {

    private final Map<RateLimitRule.Algorithm, RateLimitAlgorithm> algorithmMap;
    private final InMemoryRateLimiter inMemoryFallback;
    private final RateLimitRuleRepository ruleRepository;
    private final RateLimiterProperties properties;
    private final CircuitBreaker circuitBreaker;
    private final RedisTemplate<String, String> redisTemplate;

    // Local cache for DB rules to avoid hitting MySQL on every request
    private final ConcurrentHashMap<String, CachedRule> ruleCache = new ConcurrentHashMap<>();

    public RateLimiterService(
            Map<RateLimitRule.Algorithm, RateLimitAlgorithm> algorithmMap,
            InMemoryRateLimiter inMemoryFallback,
            RateLimitRuleRepository ruleRepository,
            RateLimiterProperties properties,
            CircuitBreakerRegistry circuitBreakerRegistry,
            RedisTemplate<String, String> redisTemplate) {
        this.algorithmMap = algorithmMap;
        this.inMemoryFallback = inMemoryFallback;
        this.ruleRepository = ruleRepository;
        this.properties = properties;
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker("redisCircuitBreaker");
        this.redisTemplate = redisTemplate;
    }

    @PostConstruct
    public void init() {
        log.info("RateLimiterService initialized with algorithms: {}", algorithmMap.keySet());
        log.info("Default algorithm: {}", properties.getDefaultAlgorithm());
        log.info("Fallback enabled: {}", properties.getFallback().isEnabled());

        // Log circuit breaker state changes
        circuitBreaker.getEventPublisher()
                .onStateTransition(event -> {
                    log.warn("Circuit breaker state change: {} → {}",
                            event.getStateTransition().getFromState(),
                            event.getStateTransition().getToState());
                    if (event.getStateTransition().getToState() == CircuitBreaker.State.CLOSED) {
                        inMemoryFallback.reset();
                        log.info("Redis recovered — in-memory fallback counters cleared");
                    }
                });
    }

    /**
     * Main entry point: check if a request should be allowed.
     */
    public RateLimitResult checkRateLimit(String key, RateLimitRule ruleOverride) {
        // 1. Resolve the rule (annotation override → DB lookup → default config)
        RateLimitRule rule = resolveRule(key, ruleOverride);

        if (!rule.getEnabled()) {
            return RateLimitResult.builder()
                    .allowed(true)
                    .remaining(-1)
                    .retryAfterMs(0)
                    .algorithm("DISABLED")
                    .fallbackUsed(false)
                    .key(key)
                    .build();
        }

        // 2. Select algorithm
        RateLimitAlgorithm algorithm = algorithmMap.get(rule.getAlgorithm());
        if (algorithm == null) {
            log.error("No algorithm implementation for: {}. Using default.", rule.getAlgorithm());
            algorithm = algorithmMap.get(properties.getDefaultAlgorithmEnum());
        }

        // 3. Execute with circuit breaker + fallback
        return executeWithCircuitBreaker(key, rule, algorithm);
    }

    /**
     * Simplified check using just a key (looks up rule from DB or uses defaults).
     */
    public RateLimitResult checkRateLimit(String key) {
        return checkRateLimit(key, null);
    }

    /**
     * Execute rate limit check through circuit breaker.
     * Falls back to in-memory limiter if Redis is down.
     */
    private RateLimitResult executeWithCircuitBreaker(String key, RateLimitRule rule, RateLimitAlgorithm algorithm) {
        Supplier<RateLimitResult> redisCall = () -> algorithm.tryAcquire(key, rule);

        try {
            // Decorate with circuit breaker
            Supplier<RateLimitResult> decoratedCall = CircuitBreaker.decorateSupplier(circuitBreaker, redisCall);
            return decoratedCall.get();

        } catch (Exception e) {
            log.warn("Redis unavailable (circuit breaker: {}). Falling back to in-memory limiter. Error: {}",
                    circuitBreaker.getState(), e.getMessage());

            if (properties.getFallback().isEnabled()) {
                return inMemoryFallback.tryAcquire(key, rule);
            }

            // If fallback disabled, fail open (allow request)
            log.warn("Fallback disabled — failing open for key: {}", key);
            return RateLimitResult.builder()
                    .allowed(true)
                    .remaining(-1)
                    .retryAfterMs(0)
                    .algorithm("FAIL_OPEN")
                    .fallbackUsed(false)
                    .key(key)
                    .build();
        }
    }

    /**
     * Resolve the effective rule for a given key.
     * Priority: ruleOverride (from annotation) → DB rule → default config
     */
    private RateLimitRule resolveRule(String key, RateLimitRule ruleOverride) {
        // If annotation provides a complete rule, use it
        if (ruleOverride != null && ruleOverride.getMaxRequests() != null) {
            // Still check DB for override if useDbRule would be true
            Optional<RateLimitRule> dbRule = lookupCachedRule(key);
            if (dbRule.isPresent()) {
                log.debug("DB rule found for key [{}], overriding annotation", key);
                return dbRule.get();
            }
            return ruleOverride;
        }

        // Look up from DB (with cache)
        Optional<RateLimitRule> dbRule = lookupCachedRule(key);
        if (dbRule.isPresent()) {
            return dbRule.get();
        }

        // Use defaults from config
        log.debug("No rule found for key [{}], using defaults", key);
        return properties.buildDefaultRule(key);
    }

    /**
     * Look up rule from local cache, falling back to MySQL.
     */
    private Optional<RateLimitRule> lookupCachedRule(String key) {
        CachedRule cached = ruleCache.get(key);
        long now = System.currentTimeMillis();

        if (cached != null && !cached.isExpired(now, properties.getRuleCacheTtlSeconds())) {
            return cached.rule;
        }

        try {
            // Query MySQL
            List<RateLimitRule> rules = ruleRepository.findActiveRulesByKey(key);
            Optional<RateLimitRule> result = rules.isEmpty() ? Optional.empty() : Optional.of(rules.get(0));

            // Cache the result (even empty results to avoid repeated DB hits)
            ruleCache.put(key, new CachedRule(result, now));
            return result;

        } catch (Exception e) {
            log.error("Error looking up rule from DB for key [{}]: {}", key, e.getMessage());
            // If DB is also down, return empty (will use defaults)
            return Optional.empty();
        }
    }

    /**
     * Force refresh of cached rules (called from management endpoint).
     */
    public void refreshRuleCache() {
        ruleCache.clear();
        log.info("Rate limit rule cache cleared — {} entries removed", ruleCache.size());
    }

    /**
     * Get current circuit breaker state.
     */
    public String getCircuitBreakerState() {
        return circuitBreaker.getState().name();
    }

    /**
     * Check if Redis is currently reachable.
     */
    public boolean isRedisAvailable() {
        try {
            redisTemplate.getConnectionFactory().getConnection().ping();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ─── Inner class for rule caching ───
    private record CachedRule(Optional<RateLimitRule> rule, long cachedAt) {
        boolean isExpired(long now, int ttlSeconds) {
                return (now - cachedAt) > (ttlSeconds * 1000L);
            }
    }
}
