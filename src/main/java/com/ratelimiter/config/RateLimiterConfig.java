package com.ratelimiter.config;

import com.ratelimiter.algorithm.RateLimitAlgorithm;
import com.ratelimiter.entity.RateLimitRule;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Configuration
public class RateLimiterConfig {

    /**
     * Builds a strategy map: Algorithm enum → Algorithm implementation.
     * Spring auto-discovers all RateLimitAlgorithm beans and maps them.
     */
    @Bean
    public Map<RateLimitRule.Algorithm, RateLimitAlgorithm> algorithmMap(List<RateLimitAlgorithm> algorithms) {
        Map<RateLimitRule.Algorithm, RateLimitAlgorithm> map = new EnumMap<>(RateLimitRule.Algorithm.class);
        for (RateLimitAlgorithm algorithm : algorithms) {
            map.put(algorithm.getAlgorithmType(), algorithm);
            log.info("Registered rate limit algorithm: {}", algorithm.getAlgorithmType());
        }

        if (map.isEmpty()) {
            throw new IllegalStateException("No rate limit algorithms registered!");
        }

        return map;
    }

    /**
     * Configuration properties bound from application.yml
     */
    @Getter
    @Setter
    @Component
    @ConfigurationProperties(prefix = "ratelimiter")
    public static class RateLimiterProperties {
        private String defaultAlgorithm = "TOKEN_BUCKET";
        private int defaultMaxRequests = 100;
        private int defaultWindowSeconds = 60;
        private int defaultBurstCapacity = 120;
        private double defaultRefillRate = 1.67;
        private int ruleCacheTtlSeconds = 300;
        private boolean eventLoggingEnabled = true;
        private FallbackProperties fallback = new FallbackProperties();

        public RateLimitRule.Algorithm getDefaultAlgorithmEnum() {
            try {
                return RateLimitRule.Algorithm.valueOf(defaultAlgorithm);
            } catch (IllegalArgumentException e) {
                return RateLimitRule.Algorithm.TOKEN_BUCKET;
            }
        }

        /**
         * Build a default rule from config properties (used when no DB rule exists)
         */
        public RateLimitRule buildDefaultRule(String key) {
            return RateLimitRule.builder()
                    .ruleKey(key)
                    .ruleType(RateLimitRule.RuleType.ENDPOINT_BASED)
                    .algorithm(getDefaultAlgorithmEnum())
                    .maxRequests(defaultMaxRequests)
                    .windowSeconds(defaultWindowSeconds)
                    .burstCapacity(defaultBurstCapacity)
                    .refillRate(defaultRefillRate)
                    .enabled(true)
                    .description("Default rule from configuration")
                    .build();
        }

        @Getter
        @Setter
        public static class FallbackProperties {
            private boolean enabled = true;
            private int maxSize = 10000;
            private int expireAfterSeconds = 120;
        }
    }
}
