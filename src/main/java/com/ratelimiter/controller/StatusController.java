package com.ratelimiter.controller;

import com.ratelimiter.algorithm.InMemoryRateLimiter;
import com.ratelimiter.dto.RateLimitDTOs.*;
import com.ratelimiter.service.RateLimiterService;
import com.ratelimiter.service.RuleManagementService;
import com.ratelimiter.config.RateLimiterConfig.RateLimiterProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * System status and admin endpoints.
 */
@RestController
@RequestMapping("/v1/status")
@RequiredArgsConstructor
public class StatusController {

    private final RateLimiterService rateLimiterService;
    private final RuleManagementService ruleService;
    private final InMemoryRateLimiter inMemoryFallback;
    private final RateLimiterProperties properties;

    @GetMapping
    public ResponseEntity<ApiResponse<SystemStatus>> getStatus() {
        SystemStatus status = SystemStatus.builder()
                .redisAvailable(rateLimiterService.isRedisAvailable())
                .circuitBreakerState(rateLimiterService.getCircuitBreakerState())
                .totalRulesConfigured(ruleService.countActiveRules())
                .activeAlgorithm(properties.getDefaultAlgorithm())
                .fallbackActive(!rateLimiterService.isRedisAvailable() && properties.getFallback().isEnabled())
                .build();

        return ResponseEntity.ok(ApiResponse.ok(status));
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, Object>>> healthCheck() {
        boolean redisOk = rateLimiterService.isRedisAvailable();
        String cbState = rateLimiterService.getCircuitBreakerState();
        long fallbackCounters = inMemoryFallback.getActiveCounters();

        Map<String, Object> health = Map.of(
                "redis", redisOk ? "UP" : "DOWN",
                "circuitBreaker", cbState,
                "inMemoryFallbackCounters", fallbackCounters,
                "fallbackEnabled", properties.getFallback().isEnabled()
        );

        return ResponseEntity.ok(ApiResponse.ok(health));
    }

    @PostMapping("/cache/refresh")
    public ResponseEntity<ApiResponse<String>> refreshCache() {
        rateLimiterService.refreshRuleCache();
        return ResponseEntity.ok(ApiResponse.ok("Rule cache refreshed successfully"));
    }

    @PostMapping("/fallback/reset")
    public ResponseEntity<ApiResponse<String>> resetFallback() {
        inMemoryFallback.reset();
        return ResponseEntity.ok(ApiResponse.ok("In-memory fallback counters reset"));
    }
}
