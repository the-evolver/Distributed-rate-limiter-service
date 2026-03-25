package com.ratelimiter.algorithm;

import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.Collections;
import java.util.List;

@Slf4j
@Component
public class TokenBucketAlgorithm implements RateLimitAlgorithm {

    private final RedisTemplate<String, String> redisTemplate;
    private DefaultRedisScript<List> luaScript;

    private static final String KEY_PREFIX = "rl:token:";

    public TokenBucketAlgorithm(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @PostConstruct
    public void init() {
        luaScript = new DefaultRedisScript<>();
        luaScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("scripts/token_bucket.lua")));
        luaScript.setResultType(List.class);
        log.info("Token Bucket Lua script loaded successfully");
    }

    @Override
    @SuppressWarnings("unchecked")
    public RateLimitResult tryAcquire(String key, RateLimitRule rule) {
        String redisKey = KEY_PREFIX + key;
        long nowMillis = System.currentTimeMillis();

        int capacity = rule.getEffectiveBurstCapacity();
        double refillRate = rule.getEffectiveRefillRate();
        int ttl = rule.getWindowSeconds() * 2; // TTL = 2x window as safety margin

        try {
            List<Long> result = redisTemplate.execute(
                    luaScript,
                    Collections.singletonList(redisKey),
                    String.valueOf(capacity),
                    String.valueOf(refillRate),
                    String.valueOf(nowMillis),
                    "1", // requested tokens
                    String.valueOf(ttl)
            );

            if (result == null || result.size() < 3) {
                log.error("Unexpected Lua script result for key: {}", key);
                return buildFailsafe(key);
            }

            boolean allowed = result.get(0) == 1L;
            int remaining = result.get(1).intValue();
            long retryAfterMs = result.get(2);

            log.debug("TokenBucket [{}]: allowed={}, remaining={}, retryAfter={}ms",
                    key, allowed, remaining, retryAfterMs);

            return RateLimitResult.builder()
                    .allowed(allowed)
                    .remaining(remaining)
                    .retryAfterMs(retryAfterMs)
                    .algorithm("TOKEN_BUCKET")
                    .fallbackUsed(false)
                    .key(key)
                    .build();

        } catch (Exception e) {
            log.error("Redis error in TokenBucket for key [{}]: {}", key, e.getMessage());
            throw e; // Let circuit breaker handle this
        }
    }

    @Override
    public RateLimitRule.Algorithm getAlgorithmType() {
        return RateLimitRule.Algorithm.TOKEN_BUCKET;
    }

    private RateLimitResult buildFailsafe(String key) {
        return RateLimitResult.builder()
                .allowed(true)
                .remaining(-1)
                .retryAfterMs(0)
                .algorithm("TOKEN_BUCKET")
                .fallbackUsed(false)
                .key(key)
                .build();
    }
}
