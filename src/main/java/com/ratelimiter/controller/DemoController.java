package com.ratelimiter.controller;

import com.ratelimiter.annotation.RateLimit;
import com.ratelimiter.dto.RateLimitDTOs.ApiResponse;
import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;
import com.ratelimiter.service.RateLimiterService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

/**
 * Demo controller showing how @RateLimit annotation works in practice.
 * Each endpoint demonstrates a different rate limiting strategy.
 */
@RestController
@RequestMapping("/v1/demo")
@RequiredArgsConstructor
public class DemoController {

    private final RateLimiterService rateLimiterService;

    // ─── Token Bucket: 10 req/min per IP (good for general API endpoints) ───
    @GetMapping("/public")
    @RateLimit(
            key = "demo-public",
            limit = 10,
            windowSeconds = 60,
            algorithm = RateLimitRule.Algorithm.TOKEN_BUCKET,
            keyType = RateLimit.KeyType.IP,
            burstCapacity = 15,
            message = "Public API rate limit exceeded. Please wait before retrying."
    )
    public ResponseEntity<ApiResponse<Map<String, Object>>> publicEndpoint() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "message", "Public endpoint - Token Bucket, 10 req/min per IP",
                "timestamp", Instant.now().toString(),
                "algorithm", "TOKEN_BUCKET"
        )));
    }

    // ─── Sliding Window: 5 req/5min per IP (good for login/auth endpoints) ───
    @PostMapping("/login")
    @RateLimit(
            key = "demo-login",
            limit = 5,
            windowSeconds = 300,
            algorithm = RateLimitRule.Algorithm.SLIDING_WINDOW,
            keyType = RateLimit.KeyType.IP,
            message = "Too many login attempts. Please try again in 5 minutes."
    )
    public ResponseEntity<ApiResponse<Map<String, Object>>> loginEndpoint(
            @RequestBody(required = false) Map<String, String> credentials) {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "message", "Login endpoint - Sliding Window, 5 req/5min per IP",
                "timestamp", Instant.now().toString(),
                "algorithm", "SLIDING_WINDOW"
        )));
    }

    // ─── API Key based: 100 req/min per API key ───
    @GetMapping("/premium")
    @RateLimit(
            key = "demo-premium",
            limit = 100,
            windowSeconds = 60,
            algorithm = RateLimitRule.Algorithm.TOKEN_BUCKET,
            keyType = RateLimit.KeyType.API_KEY,
            burstCapacity = 150,
            message = "Premium API rate limit exceeded."
    )
    public ResponseEntity<ApiResponse<Map<String, Object>>> premiumEndpoint() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "message", "Premium endpoint - Token Bucket, 100 req/min per API key",
                "timestamp", Instant.now().toString(),
                "algorithm", "TOKEN_BUCKET"
        )));
    }

    // ─── Combined key: per-user per-endpoint limiting ───
    @GetMapping("/user-data")
    @RateLimit(
            key = "demo-user-data",
            limit = 20,
            windowSeconds = 60,
            algorithm = RateLimitRule.Algorithm.SLIDING_WINDOW,
            keyType = RateLimit.KeyType.COMBINED,
            message = "Per-user rate limit exceeded for this endpoint."
    )
    public ResponseEntity<ApiResponse<Map<String, Object>>> userDataEndpoint() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "message", "User data endpoint - Sliding Window, 20 req/min per user+endpoint",
                "timestamp", Instant.now().toString(),
                "algorithm", "SLIDING_WINDOW"
        )));
    }

    // ─── DB rule-driven: uses rule from MySQL (key = "api-public") ───
    @GetMapping("/db-rule")
    @RateLimit(
            key = "api-public",
            limit = 50,
            windowSeconds = 60,
            algorithm = RateLimitRule.Algorithm.SLIDING_WINDOW,
            keyType = RateLimit.KeyType.IP,
            useDbRule = true
    )
    public ResponseEntity<ApiResponse<Map<String, Object>>> dbRuleEndpoint() {
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "message", "DB-rule driven endpoint - rule loaded from MySQL",
                "timestamp", Instant.now().toString(),
                "note", "Rule 'api-public' is loaded from the database and overrides annotation values"
        )));
    }

    // ─── Programmatic check (no annotation) ───
    @GetMapping("/programmatic")
    public ResponseEntity<ApiResponse<RateLimitResult>> programmaticEndpoint(
            @RequestParam(defaultValue = "test-key") String key) {
        RateLimitResult result = rateLimiterService.checkRateLimit(key);
        if (!result.isAllowed()) {
            return ResponseEntity.status(429)
                    .body(ApiResponse.<RateLimitResult>builder()
                            .success(false)
                            .message("Rate limited programmatically")
                            .data(result)
                            .timestamp(System.currentTimeMillis())
                            .build());
        }
        return ResponseEntity.ok(ApiResponse.ok(result));
    }
}
