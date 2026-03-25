package com.ratelimiter.dto;

import com.ratelimiter.entity.RateLimitRule;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

public class RateLimitDTOs {

    // ─── Rate Limit Check Result ───
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RateLimitResult {
        private boolean allowed;
        private int remaining;
        private long retryAfterMs;
        private String algorithm;
        private boolean fallbackUsed;
        private String key;
    }

    // ─── Rule Creation Request ───
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateRuleRequest {
        @NotBlank(message = "Rule key is required")
        private String ruleKey;

        @NotNull(message = "Rule type is required")
        private RateLimitRule.RuleType ruleType;

        @NotNull(message = "Algorithm is required")
        private RateLimitRule.Algorithm algorithm;

        @NotNull(message = "Max requests is required")
        @Min(value = 1, message = "Max requests must be at least 1")
        private Integer maxRequests;

        @NotNull(message = "Window seconds is required")
        @Min(value = 1, message = "Window must be at least 1 second")
        private Integer windowSeconds;

        private Integer burstCapacity;
        private Double refillRate;
        private String description;
    }

    // ─── Rule Response ───
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RuleResponse {
        private Long id;
        private String ruleKey;
        private String ruleType;
        private String algorithm;
        private Integer maxRequests;
        private Integer windowSeconds;
        private Integer burstCapacity;
        private Double refillRate;
        private Boolean enabled;
        private String description;
        private String createdAt;
        private String updatedAt;

        public static RuleResponse from(RateLimitRule rule) {
            return RuleResponse.builder()
                    .id(rule.getId())
                    .ruleKey(rule.getRuleKey())
                    .ruleType(rule.getRuleType().name())
                    .algorithm(rule.getAlgorithm().name())
                    .maxRequests(rule.getMaxRequests())
                    .windowSeconds(rule.getWindowSeconds())
                    .burstCapacity(rule.getBurstCapacity())
                    .refillRate(rule.getRefillRate())
                    .enabled(rule.getEnabled())
                    .description(rule.getDescription())
                    .createdAt(rule.getCreatedAt() != null ? rule.getCreatedAt().toString() : null)
                    .updatedAt(rule.getUpdatedAt() != null ? rule.getUpdatedAt().toString() : null)
                    .build();
        }
    }

    // ─── API Response Wrapper ───
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ApiResponse<T> {
        private boolean success;
        private String message;
        private T data;
        private long timestamp;

        public static <T> ApiResponse<T> ok(T data) {
            return ApiResponse.<T>builder()
                    .success(true)
                    .message("Success")
                    .data(data)
                    .timestamp(System.currentTimeMillis())
                    .build();
        }

        public static <T> ApiResponse<T> error(String message) {
            return ApiResponse.<T>builder()
                    .success(false)
                    .message(message)
                    .timestamp(System.currentTimeMillis())
                    .build();
        }
    }

    // ─── Health/Status ───
    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SystemStatus {
        private boolean redisAvailable;
        private String circuitBreakerState;
        private long totalRulesConfigured;
        private String activeAlgorithm;
        private boolean fallbackActive;
    }
}
